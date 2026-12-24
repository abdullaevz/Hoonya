package app.honya.browser.browser

import android.util.Base64
import android.util.Log
import androidx.webkit.JavaScriptReplyProxy
import app.honya.browser.comics.ComicLanguage
import app.honya.browser.comics.ComicTranslator
import app.honya.browser.comics.PicturePart
import app.honya.browser.comics.PictureStore
import app.honya.browser.comics.ReadingStyle
import app.honya.browser.data.Settings
import app.honya.browser.history.PictureWatcher
import app.honya.browser.translate.Detection
import app.honya.browser.translate.Language
import app.honya.browser.translate.LanguageDetector
import app.honya.browser.translate.PackState
import app.honya.browser.translate.PageTranslator
import app.honya.browser.translate.TranslatorChoice
import app.honya.browser.translate.isUsable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface PageStatus {
    data object Idle : PageStatus
    /** [lacksForMlKit] are the packs without which ML Kit cannot stand in for the chosen engine. */
    data class Translating(val from: Language, val to: Language, val lacksForMlKit: List<Language> = emptyList()) : PageStatus
    data class NeedsPacks(val languages: List<Language>) : PageStatus
    data class SameLanguage(val language: Language) : PageStatus
    data object Unsupported : PageStatus
}

/** Why no picture of a comic could be translated. */
enum class ComicTrouble { NotLoaded, NoLanguage }

/**
 * The finished share of a page's translation, or null when there is nothing to translate. The page
 * counts its own texts and pictures, so this works the same for every engine.
 */
fun shareOf(done: Double, total: Double): Float? {
    if (!done.isFinite() || !total.isFinite() || total <= 0) return null
    val share = (done / total).coerceIn(0.0, 1.0).toFloat()
    // Rounding must not make an unfinished page look finished.
    return if (done < total) share.coerceAtMost(0.98f) else 1f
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
    private val watcher: PictureWatcher? = null,
) {
    private inner class Frame(val proxy: JavaScriptReplyProxy, val isMain: Boolean, val origin: String) {
        var detection: Detection? = null
        val language = ComicLanguage()

        /** A picture with words was found, so this is a comic whatever the page around it is. */
        var hasComic = false

        /** The languages and engine its texts are being translated with. */
        var work = ""
        val texts = SupervisorJob(jobs)

        /** The pictures being translated by the number of their request, and the settings they were asked with. */
        val pictures = mutableMapOf<Int, Job>()
        val positions = mutableMapOf<Int, ComicTranslator.Position>()
        var pictureWork = ""
        val detecting = Mutex()
    }

    private val jobs = SupervisorJob(scope.coroutineContext[Job])
    private val frames = mutableListOf<Frame>()
    private var settings = Settings()
    private var packs: Map<Language, PackState> = emptyMap()

    private val _status = MutableStateFlow<PageStatus>(PageStatus.Idle)
    val status = _status.asStateFlow()

    private val _progress = MutableStateFlow<Float?>(null)

    /** See [shareOf]. Only the page itself counts, not the ads and other frames inside it. */
    val progress = _progress.asStateFlow()

    private val _trouble = MutableStateFlow<ComicTrouble?>(null)

    /** Only set when the page is through with all pictures and none has a translation. */
    val trouble = _trouble.asStateFlow()

    fun update(settings: Settings, packs: Map<Language, PackState>) {
        val hasNewPack = packs.any { (language, state) -> state.isUsable && !this.packs[language].isUsable }
        this.settings = settings
        this.packs = packs
        frames.forEach(::configure)
        // What nobody could translate without the pack is tried once more. The rest of the page stays.
        if (hasNewPack) frames.forEach { it.send(JSONObject().put("k", "again")) }
    }

    /** Call when the main frame leaves its page. */
    fun reset() {
        jobs.cancelChildren()
        comics.forget()
        frames.clear()
        _status.value = PageStatus.Idle
        _progress.value = null
        _trouble.value = null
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
            "img" -> {
                if (frame.isMain) listOfNotNull(message, message.optJSONObject("next")).forEach(::tellWatcher)
                translatePicture(frame, message)
            }
            "stop" -> frame.pictures.remove(message.optInt("id"))?.cancel()
            "view" -> message.optJSONObject("ids")?.let { ids ->
                frame.positions.forEach { (id, position) -> position.distance = ids.optInt("$id", position.distance).coerceIn(0, FAR) }
            }
            "px" -> keepPixels(frame, message)
            "prog" -> if (frame.isMain) {
                _progress.value = shareOf(message.optDouble("done"), message.optDouble("total"))
                watcher?.onPicturesLeft(message.optInt("pics"))
                _trouble.value = when (message.optString("trouble")) {
                    "load" -> ComicTrouble.NotLoaded
                    "lang" -> ComicTrouble.NoLanguage
                    else -> null
                }
            }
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
        scope.launch(frame.texts) {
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

    /** Only looks on. What happens to the picture does not depend on it. */
    private fun tellWatcher(picture: JSONObject) {
        val touches = !picture.isNull("above") || !picture.isNull("below")
        watcher?.onPicture(picture.optString("url").take(MAX_ADDRESS), picture.optDouble("ratio"), touches)
    }

    private fun translatePicture(frame: Frame, message: JSONObject) {
        if (message.optString("key") != comicKey(frame)) return
        val part = partOf(message)
        val next = message.optJSONObject("next")?.let(::partOf)
        val to = settings.direction.target
        val id = message.optInt("id")
        if (frame.pictures.size >= MAX_PICTURES && id !in frame.pictures) return
        val position = ComicTranslator.Position(message.optInt("place"), message.optInt("far").coerceIn(0, FAR))
        frame.positions.keys.retainAll(frame.pictures.keys)
        frame.positions[id] = position
        val reply = JSONObject().put("k", "img").put("id", id)
        // The page repeats a request after sending the picture itself.
        frame.pictures.remove(id)?.cancel()
        val job = scope.launch(jobs) {
            var shown = 0
            try {
                val from = comicSource(frame, part, position)
                val ready = from != null && from != to && listOf(from, to).all(::isReady)
                if (ready) {
                    val got = comics.translate(part, next, position, frame.origin, from!!, to, ReadingStyle(settings.readerChoice, settings.readingDirection)) { share, patch ->
                        if (!frame.hasComic) withContext(Dispatchers.Main) { frame.hasComic = true; showStatus(frame) }
                        val step = JSONObject().put("k", "img").put("id", id).put("more", true).put("share", share)
                        if (patch != null) {
                            shown++
                            step.put(
                                "patches",
                                JSONArray().put(
                                    JSONObject().put("x", patch.x).put("y", patch.y).put("w", patch.width).put("h", patch.height)
                                        .put("png", patch.png),
                                ),
                            )
                        }
                        withContext(Dispatchers.Main) { frame.send(step) }
                    }
                    if (got < 1) reply.put("got", got)
                } else if (from == null && frame.language.sampleOf(nameOf(part))?.isWordless != true) {
                    // The page asks again when the language is known, because the key changes then.
                    reply.put("unknown", true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Honya", "picture not translated", e)
                // The page tries once more after a failure, which would double the balloons already there.
                if (shown == 0) reply.put("failed", true)
            } catch (_: OutOfMemoryError) {
                // The balloons that are ready stay.
                if (shown == 0) reply.put("failed", true)
            }
            frame.pictures.remove(id)
            frame.send(reply)
            showStatus(frame)
        }
        if (job.isActive) {
            frame.pictures[id] = job
            showStatus(frame)
        }
    }

    private fun partOf(message: JSONObject) = PicturePart(
        url = message.optString("url").take(MAX_ADDRESS),
        top = message.optDouble("top", 0.0),
        bottom = message.optDouble("bottom", 1.0),
        above = message.optString("above").takeUnless { message.isNull("above") },
        below = message.optString("below").takeUnless { message.isNull("below") },
    )

    private fun nameOf(part: PicturePart) = "${part.url}#${part.top}"

    /** Looks at one picture after another until the language is certain, see [ComicLanguage]. */
    private suspend fun comicSource(frame: Frame, part: PicturePart, position: ComicTranslator.Position): Language? {
        settings.direction.source?.let { return it }
        val language = frame.language
        // Several pictures can arrive together. Once the language is certain, the others need no look.
        frame.detecting.withLock {
            if (language.needsLook(nameOf(part))) {
                val sample = comics.detectLanguage(part, frame.origin, settings.readerChoice, position, language.scraps)
                if (language.add(nameOf(part), sample)) configure(frame)
            }
        }
        return language.current
    }

    private fun keepPixels(frame: Frame, message: JSONObject) {
        val data = message.optString("data")
        if (data.length > MAX_PIXELS) return
        runCatching { pictures.put(message.optString("url").take(MAX_ADDRESS), frame.origin, Base64.decode(data, Base64.DEFAULT)) }
    }

    private fun comicKey(frame: Frame): String {
        val from = settings.direction.source ?: frame.language.current
        // The key changes when a missing pack arrives, another reader is chosen or the language turns out to be another one, so the page asks again.
        val missing = listOfNotNull(from, settings.direction.target).count { !isReady(it) }
        return "${settings.direction.source?.code}>${settings.direction.target.code}#$missing#${frame.language.round}#${settings.readerChoice}#${settings.readingDirection}#${settings.translator}#${settings.geminiModel}"
    }

    /** Language packs belong to ML Kit. Other engines know all languages by themselves. */
    private fun isReady(language: Language) = !settings.translator.needsPacks || packs[language].isUsable

    private fun isReadyForPages(language: Language) = !settings.translator.pagesNeedPacks || packs[language].isUsable

    private fun sourceFor(frame: Frame) =
        settings.direction.source ?: (frame.detection as? Detection.Found)?.language

    private fun configure(frame: Frame) {
        val from = sourceFor(frame)
        val to = settings.direction.target
        val missing = listOfNotNull(from, to).filterNot(::isReadyForPages)
        val on = settings.autoTranslate && from != null && from != to && missing.isEmpty()
        val showComics = settings.autoTranslate && settings.translateComics
        val mustDetect = settings.autoTranslate && settings.direction.source == null &&
            (frame.detection == null || frame.detection == Detection.Unknown)

        val key = if (from != null && from != to) keyOf(from, to) else ""
        val work = "$key ${settings.translator}"
        if (work != frame.work) {
            // The page drops these too. Without this a slow engine would finish them first.
            frame.texts.cancelChildren()
            frame.work = work
        }
        val pictureWork = comicKey(frame)
        if (pictureWork != frame.pictureWork) {
            frame.pictures.values.toList().forEach { it.cancel() }
            frame.pictures.clear()
            frame.pictureWork = pictureWork
        }
        frame.send(
            JSONObject()
                .put("k", "cfg")
                .put("on", on)
                .put("key", key)
                .put("engine", settings.translator.name)
                .put("src", if (from != null && from != to) from.code else JSONObject.NULL)
                .put("detect", mustDetect)
                .put("img", showComics)
                .put("imgKey", pictureWork)
                .put("flight", comics.partsAtOnce),
        )
        showStatus(frame)
    }

    private fun showStatus(frame: Frame) {
        if (!frame.isMain) return
        val from = sourceFor(frame)
        val to = settings.direction.target
        val missing = listOfNotNull(from, to).filterNot(::isReadyForPages)
        val on = settings.autoTranslate && from != null && from != to && missing.isEmpty()
        val showComics = settings.autoTranslate && settings.translateComics
        val comic = (frame.language.current ?: settings.direction.source?.takeIf { frame.hasComic })?.takeIf { showComics && it != to }
        fun translating(from: Language) =
            PageStatus.Translating(from, to, if (settings.translator == TranslatorChoice.MlKit) emptyList() else listOf(from, to).filterNot { packs[it].isUsable })
        val missingForComic = listOfNotNull(comic, to).filterNot(::isReady)
        _status.value = when {
            !settings.autoTranslate -> PageStatus.Idle
            comic != null && missingForComic.isNotEmpty() -> PageStatus.NeedsPacks(missingForComic)
            comic != null && !on -> translating(comic)
            settings.direction.source == null && frame.detection == Detection.Unsupported -> PageStatus.Unsupported
            from == null -> PageStatus.Idle
            from == to -> PageStatus.SameLanguage(to)
            // Gemini may just be finding out that this is a comic, and for that it needs no pack.
            missing.isNotEmpty() && showComics && !settings.translator.needsPacks && frame.pictures.isNotEmpty() -> translating(from)
            missing.isNotEmpty() -> PageStatus.NeedsPacks(missing)
            else -> translating(comic ?: from)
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
        const val MAX_PICTURES = 8
        const val FAR = 1_000_000
        const val MAX_LINKS = 60
        const val MAX_ADDRESS = 8000
        const val MAX_PIXELS = 40_000_000
        const val MAX_TEXT = 5000
    }
}
