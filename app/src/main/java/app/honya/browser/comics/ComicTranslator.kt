package app.honya.browser.comics

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.Base64
import android.util.Log
import android.util.LruCache
import app.honya.browser.BuildConfig
import app.honya.browser.translate.Detection
import app.honya.browser.translate.Language
import app.honya.browser.translate.LanguageDetector
import app.honya.browser.translate.PageTranslator
import app.honya.browser.translate.TranslatorChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.roundToInt

/** Part of a picture on a page, from [top] to [bottom] as shares of its height. */
data class PicturePart(val url: String, val top: Double, val bottom: Double, val above: String?, val below: String?)

/** A finished patch. The position is a share of the picture's size, so it fits at any zoom. */
data class PlacedPatch(val x: Double, val y: Double, val width: Double, val height: Double, val png: String)

class ComicTranslator(
    private val pictures: PictureStore,
    private val reader: PictureReader,
    private val translator: PageTranslator,
    private val detector: LanguageDetector,
) {
    private data class Key(val origin: String, val part: PicturePart, val from: Language, val to: Language, val choice: ReaderChoice, val engine: TranslatorChoice)

    private val done = LruCache<Key, List<PlacedPatch>>(60)
    private val oneAtATime = Mutex()

    suspend fun warmUp(language: Language, choice: ReaderChoice) =
        withContext(Dispatchers.Default) { reader.warmUp(language, choice) }

    /** Looks at the picture itself: a page in one language often shows comics in another. */
    suspend fun detectLanguage(part: PicturePart, origin: String, choice: ReaderChoice): Detection = withContext(Dispatchers.Default) {
        oneAtATime.withLock {
            val column = compose(part, origin)
            // One reader is enough here, and its Japanese mode also knows Latin letters and Chinese characters.
            val single = if (choice == ReaderChoice.Paddle) ReaderChoice.Paddle else ReaderChoice.MlKit
            val text = reader.read(column.bitmap, Language.Japanese, single).joinToString("\n") { it.text }
            val kana = text.count { it in '\u3041'..'\u30fa' }
            val ideographs = text.count { Character.isIdeographic(it.code) }
            val latin = text.count { it.isLetter() && it.code < 0x250 }
            when {
                kana + ideographs > latin && kana >= 4 -> Detection.Found(Language.Japanese)
                kana + ideographs > latin && ideographs >= 6 -> Detection.Found(Language.Chinese)
                latin >= 15 -> detector.detect(text.lowercase(Locale.ROOT), "")
                else -> Detection.Unknown
            }
        }
    }

    /**
     * Calls [onStep] after every balloon with the share of the part that is finished, and with the
     * new patch if there is one. A slow engine can so show each balloon as soon as it is ready.
     * While this part is translated, [next] is already read, so it does not have to wait for that.
     */
    suspend fun translate(
        part: PicturePart, next: PicturePart?, origin: String, from: Language, to: Language, choice: ReaderChoice,
        onStep: suspend (Double, PlacedPatch?) -> Unit,
    ) {
        val engine = translator.engine
        val key = Key(origin, part, from, to, choice, engine)
        done.get(key)?.let { patches ->
            patches.forEach { onStep(1.0, it) }
            return
        }
        val started = System.nanoTime()
        val early = takeReading(ReadKey(origin, part, from, choice))
        val patches = translator.ahead {
            val page = try {
                early?.await() ?: read(part, origin, from, choice)
            } finally {
                early?.cancel()
            }
            val waited = (System.nanoTime() - started) / 1_000_000
            if (next != null && done.get(key.copy(part = next)) == null) readEarly(ReadKey(origin, next, from, choice))
            withContext(Dispatchers.Default) { letter(page, from, to, onStep) }.also {
                if (BuildConfig.DEBUG) {
                    val all = (System.nanoTime() - started) / 1_000_000
                    Log.d("Honya", "$choice, $engine: read in ${page.readIn} ms${if (early != null) " ahead" else ""}, waited $waited ms, done in $all ms, ${it.size} balloons")
                }
            }
        }
        // A part that another engine had to finish is worth translating again next time.
        if (translator.engine == engine) done.put(key, patches)
    }

    /** Drops what was read ahead for a page the reader has left. */
    fun forget() {
        reading?.second?.cancel()
        reading = null
    }

    private data class ReadKey(val origin: String, val part: PicturePart, val from: Language, val choice: ReaderChoice)

    /** A balloon whose text is known and only has to be translated. */
    private class ReadBalloon(val balloon: Balloon, val surface: Surface, val text: String, val wasCapitals: Boolean)

    private class ReadPage(val column: Column, val painter: BalloonPainter, val all: List<Balloon>, val toTranslate: List<ReadBalloon>, val readIn: Long)

    // One part at most, because its picture takes a lot of memory.
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var reading: Pair<ReadKey, Deferred<ReadPage>>? = null

    private fun readEarly(key: ReadKey) {
        if (reading?.first == key) return
        forget()
        reading = key to background.async { read(key.part, key.origin, key.from, key.choice) }
    }

    /** The page can ask for another part than expected, for example after a jump. */
    private fun takeReading(key: ReadKey): Deferred<ReadPage>? {
        val (known, page) = reading ?: return null
        reading = null
        if (known == key) return page
        page.cancel()
        return null
    }

    private suspend fun read(part: PicturePart, origin: String, from: Language, choice: ReaderChoice): ReadPage = withContext(Dispatchers.Default) {
        oneAtATime.withLock {
            val started = System.nanoTime()
            val column = compose(part, origin)
            val painter = BalloonPainter(column.bitmap)
            val balloons = groupIntoBalloons(reader.read(column.bitmap, from, choice), from, painter::isDivided)
            val usualSize = balloons.map { it.lineSize }.sorted().getOrElse(balloons.size / 2) { 0 }
            val toTranslate = balloons.mapNotNull { balloon ->
                ensureActive()
                // Text on a cut belongs to the part holding its middle; the other part leaves it out.
                if (balloon.box.centerY !in column.ownTop until column.ownBottom) return@mapNotNull null
                if (!isWorthTranslating(readBalloon(balloon, from).text, from)) return@mapNotNull null
                val surface = painter.examine(balloon)
                val (text, wasCapitals) = readBalloon(if (surface.isPlain || balloon.confidence > SURE) balloon else readAgain(balloon, painter.simplify(balloon, surface), from, choice), from)
                if (!isWorthTranslating(text, from) || isArtwork(text, balloon, surface, usualSize, from)) return@mapNotNull null
                ReadBalloon(balloon, surface, text, wasCapitals)
            }
            ReadPage(column, painter, balloons, toTranslate, (System.nanoTime() - started) / 1_000_000)
        }
    }

    private suspend fun letter(page: ReadPage, from: Language, to: Language, onStep: suspend (Double, PlacedPatch?) -> Unit): List<PlacedPatch> {
        suspend fun patchFor(read: ReadBalloon): PlacedPatch? {
            val result = translator.translate(read.text, from, to)?.trim() ?: return null
            if (result.isEmpty() || result.equals(read.text, ignoreCase = true)) return null
            val lettering = if (read.wasCapitals) result.uppercase(Locale.forLanguageTag(to.code)) else result
            val others = page.all.filter { it !== read.balloon }.flatMap { it.lines }.map { it.box }
            return page.painter.paint(read.balloon, read.surface, lettering, to, others)?.let { page.column.place(it) }
        }
        return page.toTranslate.mapIndexedNotNull { i, read ->
            patchFor(read).also { onStep((i + 1.0) / page.toTranslate.size, it) }
        }
    }

    /** Text over a drawing is often misread, so it gets a second look without the drawing. */
    private suspend fun readAgain(balloon: Balloon, simplified: Bitmap, from: Language, choice: ReaderChoice): Balloon {
        // One reader is enough for a small cutout, and running both would double the wait.
        val single = if (choice == ReaderChoice.Both) ReaderChoice.MlKit else choice
        val again = groupIntoBalloons(reader.read(simplified, from, single), from).maxByOrNull { group -> group.lines.sumOf { it.text.length } }
            ?: return balloon
        val before = balloon.lines.sumOf { it.text.length }
        val after = again.lines.sumOf { it.text.length }
        return if (after >= before * 0.7 && again.confidence > balloon.confidence) again else balloon
    }

    /** Words on clothes and signs, and big sound effects, are part of the drawing. */
    private fun isArtwork(text: String, balloon: Balloon, surface: Surface, usualSize: Int, from: Language): Boolean {
        val isShort = if (from.joinsWithoutSpaces) text.length <= 4 else !text.contains(' ')
        return isShort && ((surface.isDark && balloon.lines.size == 1) || (!surface.isPlain && balloon.lineSize > usualSize * 1.8))
    }

    private class Column(val bitmap: Bitmap, val ownTop: Int, val ownBottom: Int, private val pictureTop: Double, private val pictureHeight: Double) {
        fun place(patch: Patch): PlacedPatch {
            val png = ByteArrayOutputStream().also { patch.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return PlacedPatch(
                x = patch.box.left.toDouble() / bitmap.width,
                y = (patch.box.top - pictureTop) / pictureHeight,
                width = patch.box.width.toDouble() / bitmap.width,
                height = patch.box.height / pictureHeight,
                png = Base64.encodeToString(png.toByteArray(), Base64.NO_WRAP),
            )
        }
    }

    /**
     * Webtoons are cut into slices without regard for balloons. The part is therefore read together
     * with a strip from above and below it, taken from the same picture or from the one touching it.
     */
    private fun compose(part: PicturePart, origin: String): Column {
        val picture = pictures.get(part.url, origin)
        val scale = picture.width.coerceIn(MIN_WIDTH, MAX_WIDTH).toDouble() / picture.width
        val extra = (picture.width * 0.4).roundToInt()
        val top = (part.top * picture.height).roundToInt().coerceIn(0, picture.height - 1)
        val bottom = (part.bottom * picture.height).roundToInt().coerceIn(top + 1, picture.height)
        val from = maxOf(0, top - extra)
        val to = minOf(picture.height, bottom + extra)

        fun neighbour(url: String?) = url?.let { address ->
            runCatching { pictures.get(address, origin) }.getOrNull()?.takeIf { it.width == picture.width }
        }
        val slices = buildList {
            if (from == 0) neighbour(part.above)?.let { add(it to Rect(0, maxOf(0, it.height - (extra - top).coerceAtLeast(1)), it.width, it.height)) }
            add(picture to Rect(0, from, picture.width, to))
            if (to == picture.height) neighbour(part.below)?.let { add(it to Rect(0, 0, it.width, minOf(it.height, (extra - (picture.height - bottom)).coerceAtLeast(1)))) }
        }

        val width = (picture.width * scale).roundToInt()
        val height = (slices.sumOf { it.second.height() } * scale).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { drawColor(0xFFFFFFFF.toInt()) }
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        var y = 0
        var pictureTop = 0.0
        for ((source, area) in slices) {
            if (source === picture) pictureTop = (y - from) * scale
            val piece = source.open(area)
            canvas.drawBitmap(piece, null, Rect(0, (y * scale).roundToInt(), width, ((y + area.height()) * scale).roundToInt()), paint)
            piece.recycle()
            y += area.height()
        }
        return Column(
            bitmap,
            ownTop = (pictureTop + top * scale).roundToInt(),
            ownBottom = (pictureTop + bottom * scale).roundToInt(),
            pictureTop = pictureTop,
            pictureHeight = picture.height * scale,
        )
    }

    private companion object {
        const val SURE = 0.85
        const val MIN_WIDTH = 1000
        const val MAX_WIDTH = 1600
    }
}
