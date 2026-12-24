package app.honya.browser.history

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.core.graphics.scale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder

/** The small pictures of the sites in the reading history, one file for each site. */
class SiteIcons(private val folder: File, private val scope: CoroutineScope) {
    private val _all = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val all = _all.asStateFlow()
    private val files = Mutex()

    /** Reads the stored icons and drops those of sites that are no longer in the list. */
    fun load(sites: Set<String>) = work {
        val found = folder.listFiles().orEmpty().mapNotNull { file ->
            val site = URLDecoder.decode(file.name, "UTF-8")
            val icon = if (site in sites) BitmapFactory.decodeFile(file.path) else null
            if (icon == null) file.delete()
            icon?.let { site to it }
        }
        _all.update { found.toMap() + it }
    }

    /** A site can offer several sizes one after the other, and the sharpest is kept. */
    fun keep(site: String, icon: Bitmap) {
        val known = _all.value[site]
        if (icon.width < 1 || icon.height < 1 || known != null && known.width >= minOf(icon.width, LARGEST)) return
        val fitting = if (maxOf(icon.width, icon.height) > LARGEST) icon.scale(LARGEST, LARGEST) else icon
        _all.update { it + (site to fitting) }
        work {
            folder.mkdirs()
            File(folder, URLEncoder.encode(site, "UTF-8")).outputStream().use { fitting.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    fun clear() {
        _all.value = emptyMap()
        work { folder.deleteRecursively() }
    }

    private fun work(job: () -> Unit) {
        scope.launch(Dispatchers.IO) {
            files.withLock {
                try {
                    job()
                } catch (e: IOException) {
                    Log.w("Honya", "site icon not saved", e)
                }
            }
        }
    }

    private companion object {
        const val LARGEST = 144
    }
}
