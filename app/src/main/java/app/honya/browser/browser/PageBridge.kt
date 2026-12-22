package app.honya.browser.browser

import android.util.Base64
import android.util.Log
import androidx.webkit.JavaScriptReplyProxy
import app.honya.browser.comics.ComicTranslator
import app.honya.browser.comics.PicturePart
import app.honya.browser.comics.PictureStore
import app.honya.browser.data.Settings
import app.honya.browser.translate.Detection
import app.honya.browser.translate.Language
import app.honya.browser.translate.LanguageDetector
import app.honya.browser.translate.PackState
import app.honya.browser.translate.PageTranslator
import app.honya.browser.translate.isUsable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

sealed interface PageStatus {
    data object Idle : PageStatus
    data class Translating(val from: Language, val to: Language) : PageStatus
    data class NeedsPacks(val languages: List<Language>) : PageStatus
    data class SameLanguage(val language: Language) : PageStatus
    data object Unsupported : PageStatus
}

/**
 * Talks to honya.js. Pages can reach this object too, so it only ever accepts text and pictures and
 * returns their translation. All calls arrive on the main thread.
 */
class PageBridge(
    private val scope: CoroutineScope,
    private val translator: PageTranslator,
    private val detector: LanguageDetector,
    private val comics: ComicTranslator,
    private val pictures: PictureStore,
) {
    private class Frame(val proxy: JavaScriptReplyProxy, val isMain: Boolean, val origin: String) {
        var detection: Detection? = null
        var comics: Detection? = null
    }

    private val jobs = SupervisorJob(scope.coroutineContext[Job])
    private val frames = mutableListOf<Frame>()
    private var settings = Settings()
    private var packs: Map<Language, PackState> = emptyMap()

    private val _status = MutableStateFlow<PageStatus>(PageStatus.Idle)
    val status = _status.asStateFlow()

    fun update(settings: Settings, packs: Map<Language, PackState>) {
        this.settings = settings
        this.packs = packs
        frames.forEach(::configure)
    }

    /** Call when the main frame leaves its page. */
    fun reset() {
        jobs.cancelChildren()
        frames.clear()
        _status.value = PageStatus.Idle
    }

    fun onMessage(data: String?, origin: String, isMainFrame: Boolean, proxy: JavaScriptReplyProxy) {
        val message = runCatching { JSONObject(data.orEmpty()) }.getOrNull() ?: return
        if (message.optString("k") == "hello") {
            // Frames inside the page can report first, so only an older main frame is dropped.
            if (isMainFrame) frames.removeAll { it.isMain }
            if (frames.size < MAX_FRAMES) Frame(proxy, isMainFrame, origin).also(frames::add).let(::configure)
            return
        }
        val frame = frames.firstOrNull { it.proxy == proxy } ?: return
        when (message.optString("k")) {
            "detect" -> detect(frame, message.optString("text").take(2000), message.optString("lang"))
            "tr" -> translate(frame, message)
            "img" -> translatePicture(frame, message)
            "px" -> keepPixels(frame, message)
        }
    }

    private fun detect(frame: Frame, sample: String, tag: String) {
        scope.launch(jobs) {
            frame.detection = detector.detect(sample, tag)
            configure(frame)
        }
    }

    private fun translate(frame: Frame, message: JSONObject) {
        val texts = message.optJSONArray("texts") ?: return
        val links = message.optJSONArray("links")
        val from = sourceFor(frame) ?: return
        val to = settings.direction.target
        // A request made just before the languages changed; the page has already dropped it.
        if (message.optString("key") != keyOf(from, to)) return
        scope.launch(jobs) {
            // Each paragraph goes back as soon as it is ready, so the first lines do not wait for the last.
            for (i in 0 until minOf(texts.length(), MAX_BATCH)) {
                val result = translator.translate(texts.optString(i).take(MAX_TEXT), from, to)
                // Link texts are translated once more alone, so the page can find them in the sentence.
                val linkResults = JSONArray()
                val linkTexts = links?.optJSONArray(i)
                for (l in 0 until minOf(linkTexts?.length() ?: 0, MAX_LINKS)) {
                    linkResults.put(translator.translate(linkTexts!!.optString(l).take(MAX_TEXT), from, to).orEmpty())
                }
                frame.send(
                    JSONObject().put("k", "tr").put("id", message.optInt("id")).put("i", i)
                        .put("out", result ?: JSONObject.NULL).put("links", linkResults),
                )
            }
        }
    }

    private fun translatePicture(frame: Frame, message: JSONObject) {
        if (message.optString("key") != comicKey(frame)) return
        val part = PicturePart(
            url = message.optString("url").take(MAX_ADDRESS),
            top = message.optDouble("top", 0.0),
            bottom = message.optDouble("bottom", 1.0),
            above = message.optString("above").takeUnless { message.isNull("above") },
            below = message.optString("below").takeUnless { message.isNull("below") },
        )
        val to = settings.direction.target
        val reply = JSONObject().put("k", "img").put("id", message.optInt("id"))
        scope.launch(jobs) {
            try {
                val from = comicSource(frame, part)
                val ready = from != null && from != to && listOf(from, to).all { packs[it].isUsable }
                val patches = if (ready) comics.translate(part, frame.origin, from!!, to, settings.readerChoice) else emptyList()
                reply.put(
                    "patches",
                    JSONArray(
                        patches.map {
                            JSONObject().put("x", it.x).put("y", it.y).put("w", it.width).put("h", it.height).put("png", it.png)
                        },
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Honya", "picture not translated", e)
                reply.put("failed", true)
            } catch (_: OutOfMemoryError) {
                reply.put("patches", JSONArray())
            }
            frame.send(reply)
        }
    }

    /** Asks each picture in turn until one has enough text to tell the language. */
    private suspend fun comicSource(frame: Frame, part: PicturePart): Language? {
        settings.direction.source?.let { return it }
        if (frame.comics == null || frame.comics == Detection.Unknown) {
            frame.comics = comics.detectLanguage(part, frame.origin, settings.readerChoice)
            configure(frame)
        }
        return (frame.comics as? Detection.Found)?.language
    }

    private fun keepPixels(frame: Frame, message: JSONObject) {
        val data = message.optString("data")
        if (data.length > MAX_PIXELS) return
        runCatching { pictures.put(message.optString("url").take(MAX_ADDRESS), frame.origin, Base64.decode(data, Base64.DEFAULT)) }
    }

    private fun comicKey(frame: Frame): String {
        val from = settings.direction.source ?: (frame.comics as? Detection.Found)?.language
        // The key changes when a missing pack arrives or another reader is chosen, so the page asks again.
        val missing = listOfNotNull(from, settings.direction.target).count { !packs[it].isUsable }
        return "${settings.direction.source?.code}>${settings.direction.target.code}#$missing#${settings.readerChoice}"
    }

    private fun sourceFor(frame: Frame) =
        settings.direction.source ?: (frame.detection as? Detection.Found)?.language

    private fun configure(frame: Frame) {
        val from = sourceFor(frame)
        val to = settings.direction.target
        val missing = listOfNotNull(from, to).filterNot { packs[it].isUsable }
        val on = settings.autoTranslate && from != null && from != to && missing.isEmpty()
        val showComics = settings.autoTranslate && settings.translateComics
        val mustDetect = settings.autoTranslate && settings.direction.source == null &&
            (frame.detection == null || frame.detection == Detection.Unknown)

        frame.send(
            JSONObject()
                .put("k", "cfg")
                .put("on", on)
                .put("key", if (from != null && from != to) keyOf(from, to) else "")
                .put("src", if (from != null && from != to) from.code else JSONObject.NULL)
                .put("detect", mustDetect)
                .put("img", showComics)
                .put("imgKey", comicKey(frame)),
        )
        if (!frame.isMain) return
        val comic = (frame.comics as? Detection.Found)?.language?.takeIf { showComics && it != to }
        val missingForComic = listOfNotNull(comic, to).filterNot { packs[it].isUsable }
        _status.value = when {
            !settings.autoTranslate -> PageStatus.Idle
            comic != null && missingForComic.isNotEmpty() -> PageStatus.NeedsPacks(missingForComic)
            comic != null && !on -> PageStatus.Translating(comic, to)
            settings.direction.source == null && frame.detection == Detection.Unsupported -> PageStatus.Unsupported
            from == null -> PageStatus.Idle
            from == to -> PageStatus.SameLanguage(to)
            missing.isNotEmpty() -> PageStatus.NeedsPacks(missing)
            else -> PageStatus.Translating(from, to)
        }
    }

    private fun keyOf(from: Language, to: Language) = "${from.code}>${to.code}"

    private fun Frame.send(message: JSONObject) {
        // The frame may be gone by the time a translation is ready.
        runCatching { proxy.postMessage(message.toString()) }
    }

    private companion object {
        const val MAX_FRAMES = 40
        const val MAX_BATCH = 32
        const val MAX_LINKS = 60
        const val MAX_ADDRESS = 8000
        const val MAX_PIXELS = 40_000_000
        const val MAX_TEXT = 5000
    }
}
