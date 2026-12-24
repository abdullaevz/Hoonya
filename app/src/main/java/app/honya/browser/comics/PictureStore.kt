package app.honya.browser.comics

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.util.LruCache
import android.webkit.CookieManager
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** A downloaded picture that can be opened one part at a time, since webtoon strips are very tall. */
class Picture(private val bytes: ByteArray) {
    val width: Int
    val height: Int
    val size get() = bytes.size

    init {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("not a picture")
        width = bounds.outWidth
        height = bounds.outHeight
    }

    fun open(area: Rect): Bitmap {
        val decoder = runCatching {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
        }.getOrNull()
        if (decoder != null) {
            try {
                decoder.decodeRegion(area, null)?.let { return it }
            } finally {
                decoder.recycle()
            }
        }
        // Formats that cannot be opened in parts.
        if (width.toLong() * height > MAX_WHOLE_PIXELS) throw IOException("picture too large")
        val whole = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("cannot decode")
        return Bitmap.createBitmap(whole, area.left, area.top, area.width(), area.height())
    }

    private companion object {
        const val MAX_WHOLE_PIXELS = 24_000_000L
    }
}

/**
 * Downloads the pictures of a page. A page can ask for any address, so cookies are only sent to the
 * page's own origin, and addresses inside the reader's network are refused.
 */
class PictureStore(private val userAgent: () -> String) {
    private val cache = object : LruCache<String, Picture>(40_000_000) {
        override fun sizeOf(key: String, value: Picture) = value.size
    }

    private val downloads = ConcurrentHashMap<String, Any>()

    /** Sites that asked for fewer requests, and until when they are left alone. */
    private val resting = ConcurrentHashMap<String, Long>()

    fun get(url: String, origin: String): Picture {
        val key = "$origin|$url"
        // Two parts of one picture must not download it twice.
        return synchronized(downloads.getOrPut(key) { Any() }) {
            cache.get(key) ?: Picture(download(url, origin)).also { cache.put(key, it) }
        }.also { downloads.remove(key) }
    }

    /** For pictures the page made itself, which have no address the app could load. */
    fun put(url: String, origin: String, bytes: ByteArray) {
        cache.put("$origin|$url", Picture(bytes))
    }

    private fun download(address: String, origin: String): ByteArray {
        var url = URL(address)
        repeat(MAX_REDIRECTS) {
            if (url.protocol != "http" && url.protocol != "https") throw IOException("unsupported address")
            val sameOrigin = originOf(url) == origin
            if (!sameOrigin && InetAddress.getAllByName(url.host).any { it.isLoopbackAddress || it.isSiteLocalAddress || it.isLinkLocalAddress }) {
                throw IOException("local address")
            }
            if (System.nanoTime() - (resting[url.host] ?: Long.MIN_VALUE.shr(1)) < 0) throw IOException("the site asked to wait")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 10_000
                connection.readTimeout = 20_000
                connection.setRequestProperty("User-Agent", userAgent())
                connection.setRequestProperty("Accept", "image/webp,image/png,image/jpeg,image/*;q=0.8")
                if (origin.startsWith("http")) connection.setRequestProperty("Referer", "$origin/")
                if (sameOrigin) {
                    CookieManager.getInstance().getCookie(address)?.let { connection.setRequestProperty("Cookie", it) }
                }
                val code = connection.responseCode
                if (code in 300..399) {
                    url = URL(url, connection.getHeaderField("Location") ?: throw IOException("bad redirect"))
                    return@repeat
                }
                if (code == 429 || code == 503) {
                    val wait = connection.getHeaderField("Retry-After")?.trim()?.toLongOrNull() ?: 20
                    resting[url.host] = System.nanoTime() + wait.coerceIn(5, 120) * 1_000_000_000
                }
                if (code != 200) throw IOException("status $code")
                return connection.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        if (out.size() > MAX_BYTES) throw IOException("picture too large")
                    }
                    out.toByteArray()
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("too many redirects")
    }

    private fun originOf(url: URL): String {
        val port = if (url.port == -1 || url.port == url.defaultPort) "" else ":${url.port}"
        return "${url.protocol}://${url.host}$port"
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        const val MAX_BYTES = 30_000_000
    }
}
