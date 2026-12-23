package app.honya.browser.gemini

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Reply(val status: Int, val body: String)

/** Talks to Google's own Gemini address and to no other. */
class GeminiClient {
    /** A running request. [stop] can be called from any thread and makes [run] return early. */
    class Request(private val path: String, private val key: String, private val body: String?, private val onPiece: ((String) -> Unit)? = null) {
        @Volatile private var connection: HttpURLConnection? = null
        @Volatile private var stopped = false

        fun run(): Reply {
            val open = URL("$ADDRESS/$path").openConnection() as HttpURLConnection
            connection = open
            try {
                if (stopped) throw IOException("stopped")
                open.connectTimeout = 6_000
                open.readTimeout = 12_000
                open.instanceFollowRedirects = false
                // In a header, because addresses end up in logs.
                open.setRequestProperty("x-goog-api-key", key)
                if (body != null) {
                    open.requestMethod = "POST"
                    open.doOutput = true
                    open.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    open.outputStream.use { it.write(body.toByteArray()) }
                }
                val status = open.responseCode
                if (status == 200 && onPiece != null) {
                    // Each line that begins with "data:" is a piece of the answer.
                    open.inputStream.bufferedReader().useLines { lines ->
                        lines.filter { it.startsWith("data:") }.forEach { onPiece(it.removePrefix("data:")) }
                    }
                    return Reply(status, "")
                }
                val stream = if (status < 400) open.inputStream else open.errorStream
                return Reply(status, stream?.use { it.readBytes().decodeToString() }.orEmpty())
            } finally {
                open.disconnect()
            }
        }

        fun stop() {
            stopped = true
            connection?.disconnect()
        }
    }

    /** [onPiece] gets the answer piece by piece while it is written, on the thread that calls run(). */
    fun translation(model: String, key: String, body: String, onPiece: (String) -> Unit) =
        Request("models/$model:streamGenerateContent?alt=sse", key, body, onPiece)

    /** Costs none of the free requests. */
    fun modelList(key: String) = Request("models?pageSize=1", key, null)

    private companion object {
        const val ADDRESS = "https://generativelanguage.googleapis.com/v1beta"
    }
}
