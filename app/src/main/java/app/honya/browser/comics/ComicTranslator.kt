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
import app.honya.browser.translate.ScenePage
import app.honya.browser.translate.SceneTranslator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.roundToInt

/** Part of a picture on a page, from [top] to [bottom] as shares of its height. */
data class PicturePart(val url: String, val top: Double, val bottom: Double, val above: String?, val below: String?)

/** A finished patch. The position is a share of the picture's size, so it fits at any zoom. */
data class PlacedPatch(val x: Double, val y: Double, val width: Double, val height: Double, val png: String)

/** How comics are read: with which text reader, and in which order. */
data class ReadingStyle(val reader: ReaderChoice, val direction: ReadingDirection)

class ComicTranslator(
    private val pictures: PictureStore,
    private val reader: PictureReader,
    private val translator: PageTranslator,
    private val detector: LanguageDetector,
    private val pickForScenes: () -> SceneTranslator? = { null },
) {
    private data class Key(val origin: String, val part: PicturePart, val from: Language, val to: Language, val style: ReadingStyle, val engine: String)

    private val done = LruCache<Key, List<PlacedPatch>>(60)
    private val oneAtATime = TurnQueue()

    suspend fun warmUp(language: Language, choice: ReaderChoice) =
        withContext(Dispatchers.Default) { reader.warmUp(language, choice) }

    /** Looks at the picture itself: a page in one language often shows comics in another. */
    suspend fun detectLanguage(part: PicturePart, origin: String, choice: ReaderChoice, position: Position, scraps: String): LanguageSample = withContext(Dispatchers.Default) {
        load(part, origin)
        oneAtATime.take(position::rank) {
            val column = compose(part, origin)
            // One reader is enough here, and its Japanese mode also knows Latin letters and Chinese characters.
            val single = if (choice == ReaderChoice.Paddle) ReaderChoice.Paddle else ReaderChoice.MlKit
            val text = reader.read(column.bitmap, Language.Japanese, single).joinToString("\n") { it.text }
            val kana = text.count { it in '\u3041'..'\u30fa' }
            val ideographs = text.count { Character.isIdeographic(it.code) }
            val latin = text.count { it.isLetter() && it.code < 0x250 }
            val detection = when {
                kana + ideographs > latin && kana >= 4 -> Detection.Found(Language.Japanese)
                kana + ideographs > latin && ideographs >= 6 -> Detection.Found(Language.Chinese)
                latin >= 15 -> detector.detect(text.lowercase(Locale.ROOT), "")
                // A few words on each of several pictures can tell together.
                latin > 0 && latin + scraps.count(Char::isLetter) >= 15 ->
                    detector.detect("$scraps\n$text".lowercase(Locale.ROOT), "").takeIf { it is Detection.Found } ?: Detection.Unknown
                else -> Detection.Unknown
            }
            LanguageSample(detection, kana + ideographs + latin, text)
        }
    }

    /**
     * Where a part lies on the web page. [place] counts the parts from the top, and [distance] tells
     * how far it is from the screen, 0 for on it. That changes while the reader scrolls.
     */
    class Position(val place: Int, @Volatile var distance: Int) {
        /** What the reader is looking at comes first, and of that the topmost. */
        fun rank() = distance * 1_000_000L + place
    }

    /** Downloads can overlap, only reading has to happen one at a time. */
    private suspend fun load(part: PicturePart, origin: String) {
        withContext(Dispatchers.IO) { runCatching { pictures.get(part.url, origin) } }
    }

    /** How many parts the engine in use wants to work on at the same time. */
    val partsAtOnce get() = pickForScenes()?.pagesAtOnce ?: 1

    /**
     * Calls [onStep] after every balloon with the share of the part that is finished, and with the
     * new patch if there is one. A slow engine can so show each balloon as soon as it is ready.
     * Returns the share of the balloons that somebody could translate.
     * While this part is translated, [next] is already read, so it does not have to wait for that.
     */
    suspend fun translate(
        part: PicturePart, next: PicturePart?, position: Position, origin: String, from: Language, to: Language, style: ReadingStyle,
        onStep: suspend (Double, PlacedPatch?) -> Unit,
    ): Double {
        val scenes = pickForScenes()
        val engine = scenes?.let { "${it.choice} ${it.version}" } ?: translator.engine.name
        val key = Key(origin, part, from, to, style, engine)
        done.get(key)?.let { patches ->
            patches.forEach { onStep(1.0, it) }
            return 1.0
        }
        val started = System.nanoTime()
        val early = takeReading(ReadKey(origin, part, from, style))
        var isComplete = true
        var got = 1.0
        val patches = translator.ahead {
            val page = try {
                early?.await() ?: read(part, origin, from, style, position::rank)
            } finally {
                early?.cancel()
            }
            val waited = (System.nanoTime() - started) / 1_000_000
            if (next != null && done.get(key.copy(part = next)) == null) readEarly(ReadKey(origin, next, from, style))
            withContext(Dispatchers.Default) {
                val erasing = page.toTranslate.map { read ->
                    if (read.surface.isPlain) null else async { page.painter.erase(read.balloon, read.surface) }
                }
                val lettering = Lettering(page, erasing, from, to, onStep)
                if (scenes != null) isComplete = translateTogether(scenes, page, position, to, lettering)
                // Balloon by balloon, all of them or those the engine for whole pages left out.
                var lost = 0
                page.toTranslate.indices.forEach { i ->
                    if (i !in lettering.finished) {
                        val translation = translator.translate(page.toTranslate[i].text, from, to)
                        if (translation == null) lost++
                        lettering.add(i, translation)
                    }
                }
                if (lost > 0) got = 1 - lost.toDouble() / page.toTranslate.size
                erasing.forEach { it?.cancel() }
                lettering.patches
            }.also {
                if (BuildConfig.DEBUG) {
                    val all = (System.nanoTime() - started) / 1_000_000
                    Log.d("Honya", "${style.reader}, $engine: read in ${page.readIn} ms${if (early != null) " ahead" else ""}, waited $waited ms, done in $all ms, ${it.size} balloons")
                }
            }
        }
        // A part that another engine had to finish is worth translating again next time.
        if (got == 1.0 && if (scenes != null) isComplete else translator.engine.name == engine) done.put(key, patches)
        return got
    }

    /** False when the engine could not translate every balloon. */
    private suspend fun translateTogether(engine: SceneTranslator, page: ReadPage, position: Position, to: Language, lettering: Lettering): Boolean {
        if (page.toTranslate.isEmpty()) return true
        try {
            val scene = ScenePage(page.toTranslate.map { it.text }, position.place, to, { position.distance == 0 }, page.readIn)
            engine.translate(scene) { i, text -> if (i in page.toTranslate.indices && i !in lettering.finished) lettering.add(i, text) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Honya", "page not translated together: ${e.message}")
        }
        return lettering.finished.size == page.toTranslate.size
    }

    /** Writes the translations of one page into its balloons, in whatever order they come. */
    private inner class Lettering(
        private val page: ReadPage, private val erasing: List<Deferred<Erased>?>, private val from: Language, private val to: Language,
        private val onStep: suspend (Double, PlacedPatch?) -> Unit,
    ) {
        val finished = mutableSetOf<Int>()
        val patches = mutableListOf<PlacedPatch>()

        suspend fun add(i: Int, translation: String?) {
            finished += i
            val patch = translation?.trim()?.let { patchFor(page.toTranslate[i], erasing[i]?.await(), it) }
            if (patch != null) patches += patch
            onStep(finished.size.toDouble() / page.toTranslate.size, patch)
        }

        private fun patchFor(read: ReadBalloon, erased: Erased?, result: String): PlacedPatch? {
            if (result.isEmpty() || result.equals(read.text, ignoreCase = true)) return null
            val lettering = if (read.wasCapitals) result.uppercase(Locale.forLanguageTag(to.code)) else result
            val others = page.all.filter { it !== read.balloon }.flatMap { it.lines }.map { it.box }
            return page.painter.paint(read.balloon, read.surface, erased, lettering, to, others)?.let { page.column.place(it) }
        }
    }

    /** Drops what was read ahead for a page the reader has left. */
    fun forget() {
        dropReading()
        pickForScenes()?.forget()
    }

    private fun dropReading() {
        reading?.second?.cancel()
        reading = null
    }

    private data class ReadKey(val origin: String, val part: PicturePart, val from: Language, val style: ReadingStyle)

    /** A balloon whose text is known and only has to be translated. */
    private class ReadBalloon(val balloon: Balloon, val surface: Surface, val text: String, val wasCapitals: Boolean)

    private class ReadPage(val column: Column, val painter: BalloonPainter, val all: List<Balloon>, val toTranslate: List<ReadBalloon>, val readIn: Long)

    // One part at most, because its picture takes a lot of memory.
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var reading: Pair<ReadKey, Deferred<ReadPage>>? = null

    private fun readEarly(key: ReadKey) {
        if (reading?.first == key) return
        dropReading()
        reading = key to background.async { read(key.part, key.origin, key.from, key.style) { Long.MAX_VALUE } }
    }

    /** The page can ask for another part than expected, for example after a jump. */
    private fun takeReading(key: ReadKey): Deferred<ReadPage>? {
        val (known, page) = reading ?: return null
        reading = null
        if (known == key) return page
        page.cancel()
        return null
    }

    private suspend fun read(part: PicturePart, origin: String, from: Language, style: ReadingStyle, rank: () -> Long): ReadPage = withContext(Dispatchers.Default) {
        load(part, origin)
        oneAtATime.take(rank) {
            val started = System.nanoTime()
            val choice = style.reader
            val column = compose(part, origin)
            val painter = BalloonPainter(column.bitmap)
            val balloons = groupIntoBalloons(reader.read(column.bitmap, from, choice), from, painter::isDivided)
            val usualSize = balloons.map { it.lineSize }.sorted().getOrElse(balloons.size / 2) { 0 }
            val toTranslate = balloons.mapNotNull { balloon ->
                this@withContext.ensureActive()
                // Text on a cut belongs to the part holding its middle; the other part leaves it out.
                if (balloon.box.centerY !in column.ownTop until column.ownBottom) return@mapNotNull null
                if (!isWorthTranslating(readBalloon(balloon, from).text, from)) return@mapNotNull null
                val surface = painter.examine(balloon)
                val (text, wasCapitals) = readBalloon(if (surface.isPlain || balloon.confidence > SURE) balloon else readAgain(balloon, painter.simplify(balloon, surface), from, choice), from)
                if (!isWorthTranslating(text, from) || isArtwork(text, balloon, surface, usualSize, from)) return@mapNotNull null
                ReadBalloon(balloon, surface, text, wasCapitals)
            }
            val rightToLeft = style.direction.isRightToLeft(isStrip = part.top > 0 || part.bottom < 1 || column.isJoined)
            val ordered = readingOrder(toTranslate.map { it.balloon.box }, panelsOf(column.bitmap, rightToLeft), rightToLeft).map(toTranslate::get)
            // From here on only its size is needed, and several pages can be waiting for a translation.
            column.bitmap.recycle()
            ReadPage(column, painter, balloons, ordered, (System.nanoTime() - started) / 1_000_000)
        }
    }

    private fun panelsOf(bitmap: Bitmap, rightToLeft: Boolean): List<Box> {
        val row = IntArray(bitmap.width)
        val bright = BooleanArray(bitmap.width * bitmap.height)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (x in row.indices) bright[y * bitmap.width + x] = (row[x] shr 8 and 255) > 215
        }
        return panelsOf(Brightness(bitmap.width, bitmap.height, bright), Box(0, 0, bitmap.width, bitmap.height), rightToLeft)
    }

    /** Text over a drawing is often misread, so it gets a second look without the drawing. */
    private suspend fun readAgain(balloon: Balloon, simplified: Bitmap, from: Language, choice: ReaderChoice): Balloon {
        // One reader is enough for a small cutout, and running both would double the wait.
        val single = if (choice == ReaderChoice.Both) ReaderChoice.MlKit else choice
        val again = groupIntoBalloons(reader.read(simplified, from, single), from).maxByOrNull { group -> group.lines.sumOf { it.text.length } }
            ?: return balloon
        return if (isBetterReading(again.lines, balloon.lines)) again else balloon
    }

    /** Words on clothes and signs, and big sound effects, are part of the drawing. */
    private fun isArtwork(text: String, balloon: Balloon, surface: Surface, usualSize: Int, from: Language): Boolean {
        val isShort = if (from.joinsWithoutSpaces) text.length <= 4 else !text.contains(' ')
        return isShort && ((surface.isDark && balloon.lines.size == 1) || (!surface.isPlain && balloon.lineSize > usualSize * 1.8))
    }

    /** [isJoined] is true when a balloon may continue in the picture above or below. */
    private class Column(val isJoined: Boolean, val bitmap: Bitmap, val ownTop: Int, val ownBottom: Int, private val pictureTop: Double, private val pictureHeight: Double) {
        private val width = bitmap.width.toDouble()

        fun place(patch: Patch): PlacedPatch {
            val png = ByteArrayOutputStream().also { patch.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return PlacedPatch(
                x = patch.box.left / width,
                y = (patch.box.top - pictureTop) / pictureHeight,
                width = patch.box.width / width,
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
        // A page that ends in an even margin has no balloon crossing over to the next one.
        fun isEven(edge: Int): Boolean {
            val height = (picture.height / 80).coerceIn(1, 24)
            val strip = picture.open(Rect(0, if (edge == 0) 0 else picture.height - height, picture.width, if (edge == 0) height else picture.height))
            val pixels = IntArray(strip.width * strip.height)
            strip.getPixels(pixels, 0, strip.width, 0, 0, strip.width, strip.height)
            strip.recycle()
            val shades = pixels.map { it shr 8 and 255 }.sorted()
            return shades[shades.size * 98 / 100] - shades[shades.size * 2 / 100] < 24
        }
        val slices = buildList {
            if (from == 0 && part.above != null && !isEven(0)) neighbour(part.above)?.let { add(it to Rect(0, maxOf(0, it.height - (extra - top).coerceAtLeast(1)), it.width, it.height)) }
            add(picture to Rect(0, from, picture.width, to))
            if (to == picture.height && part.below != null && !isEven(1)) neighbour(part.below)?.let { add(it to Rect(0, 0, it.width, minOf(it.height, (extra - (picture.height - bottom)).coerceAtLeast(1)))) }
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
            slices.size > 1,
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
