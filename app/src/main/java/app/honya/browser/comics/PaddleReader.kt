package app.honya.browser.comics

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxValue
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import app.honya.browser.translate.Language
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Reads text with PP-OCRv6 small from PaddleOCR. One network marks where text is, a second one
 * reads each marked line. It copes better than ML Kit with hand lettering and shouted words.
 */
class PaddleReader(private val assets: AssetManager) {
    private val environment by lazy { OrtEnvironment.getEnvironment().apply { setTelemetry(false) } }
    private class Networks(val finder: OrtSession, val decoder: OrtSession)

    private var loaded: Networks? = null

    private fun networks() = loaded ?: Networks(open("ppocr/det.onnx"), open("ppocr/rec.onnx")).also { loaded = it }

    /** Frees the models. They load again by themselves when needed. */
    @Synchronized
    fun release() {
        loaded?.run {
            finder.close()
            decoder.close()
        }
        loaded = null
    }

    /** Index 0 is the "no letter" mark, and a space follows the last character. */
    private val characters by lazy {
        listOf("") + assets.open("ppocr/characters.txt").bufferedReader().use { it.readText().split('\n') } + " "
    }

    private fun open(name: String): OrtSession {
        val options = OrtSession.SessionOptions().apply {
            // Pages and lines differ in size, and the default allocator would keep memory for every size it saw.
            setCPUArenaAllocator(false)
            setMemoryPatternOptimization(false)
            setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
        }
        return environment.createSession(assets.open(name).use { it.readBytes() }, options)
    }

    @Synchronized
    fun read(picture: Bitmap, language: Language): List<TextLine> = find(picture).mapNotNull { quad ->
        val tall = quad.height >= quad.width * 1.5f
        // Only Chinese and Japanese are set in columns. A tall Latin shape is a letter like "I" or "!".
        val isColumn = tall && language.joinsWithoutSpaces
        if (!isColumn && (abs(quad.angle) > MAX_SLANT || quad.height > quad.width * 3)) return@mapNotNull null
        val (text, confidence) = decode(picture, quad, isColumn)
        if (text.isBlank() || confidence < MIN_CONFIDENCE) null else TextLine(text.trim(), quad.box, confidence)
    }

    /** A line of text at any angle. Corners run clockwise from the top left. */
    private class Quad(val corners: List<PointF>, val box: Box) {
        val width = max(gap(0, 1), gap(3, 2))
        val height = max(gap(0, 3), gap(1, 2))
        val angle = Math.toDegrees(atan2(corners[1].y - corners[0].y, corners[1].x - corners[0].x).toDouble())
        private fun gap(a: Int, b: Int) = hypot(corners[a].x - corners[b].x, corners[a].y - corners[b].y)
    }

    private fun find(picture: Bitmap): List<Quad> {
        val scale = min(1.0, sqrt(MAX_PIXELS.toDouble() / (picture.width.toLong() * picture.height)))
        val width = max(32, (picture.width * scale / 32).roundToInt() * 32)
        val height = max(32, (picture.height * scale / 32).roundToInt() * 32)
        val resized = Bitmap.createScaledBitmap(picture, width, height, true)
        val input = pixelsOf(resized, width, FIND_MEAN, FIND_DEVIATION)
        val map = run(networks().finder, input, height, width) { floatsOf(it[0]) }

        val stretchX = picture.width.toFloat() / width
        val stretchY = picture.height.toFloat() / height
        val seen = BooleanArray(width * height)
        val queue = IntArray(width * height)
        val quads = mutableListOf<Quad>()
        for (first in map.indices) {
            if (seen[first] || map[first] <= PIXEL_THRESHOLD) continue
            var count = 1
            var next = 0
            var sum = 0f
            queue[0] = first
            seen[first] = true
            val edge = ArrayList<PointF>()
            while (next < count) {
                val i = queue[next++]
                sum += map[i]
                val x = i % width
                val y = i / width
                var onEdge = false
                for (dy in -1..1) for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = x + dx
                    val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= width || ny >= height) { onEdge = true; continue }
                    val n = ny * width + nx
                    if (map[n] <= PIXEL_THRESHOLD) onEdge = true
                    else if (!seen[n]) { seen[n] = true; queue[count++] = n }
                }
                if (onEdge) edge.add(PointF(x.toFloat(), y.toFloat()))
            }
            if (count < 12 || sum / count < BOX_THRESHOLD) continue
            smallestRectangle(edge)?.let { quads.add(toQuad(it, stretchX, stretchY, picture)) }
        }
        return quads
    }

    private class Rectangle(val centerX: Float, val centerY: Float, val width: Float, val height: Float, val angle: Double)

    /** The smallest rectangle at any angle around the points: one of its sides lies on their hull. */
    private fun smallestRectangle(points: List<PointF>): Rectangle? {
        val hull = hullOf(points)
        if (hull.size < 3) return null
        var best: Rectangle? = null
        for (i in hull.indices) {
            val a = hull[i]
            val b = hull[(i + 1) % hull.size]
            val angle = atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())
            val c = cos(angle)
            val s = sin(angle)
            var minU = Double.MAX_VALUE; var maxU = -Double.MAX_VALUE
            var minV = Double.MAX_VALUE; var maxV = -Double.MAX_VALUE
            for (p in hull) {
                val u = p.x * c + p.y * s
                val v = -p.x * s + p.y * c
                minU = min(minU, u); maxU = max(maxU, u); minV = min(minV, v); maxV = max(maxV, v)
            }
            val w = maxU - minU
            val h = maxV - minV
            if (best == null || w * h < best.width.toDouble() * best.height) {
                val u = (minU + maxU) / 2
                val v = (minV + maxV) / 2
                best = Rectangle((u * c - v * s).toFloat(), (u * s + v * c).toFloat(), w.toFloat(), h.toFloat(), angle)
            }
        }
        return best?.takeIf { min(it.width, it.height) >= 3 }
    }

    private fun hullOf(points: List<PointF>): List<PointF> {
        val sorted = points.sortedWith(compareBy({ it.x }, { it.y }))
        if (sorted.size < 3) return sorted
        fun turn(o: PointF, a: PointF, b: PointF) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
        fun half(source: List<PointF>): List<PointF> {
            val chain = ArrayList<PointF>()
            for (p in source) {
                while (chain.size >= 2 && turn(chain[chain.size - 2], chain.last(), p) <= 0) chain.removeAt(chain.size - 1)
                chain.add(p)
            }
            return chain.dropLast(1)
        }
        return half(sorted) + half(sorted.reversed())
    }

    private fun toQuad(shape: Rectangle, stretchX: Float, stretchY: Float, picture: Bitmap): Quad {
        // The network marks only the core of a line, so its rectangle is widened to hold whole letters.
        val margin = shape.width * shape.height * WIDEN / (2 * (shape.width + shape.height))
        fun corners(extra: Float): List<PointF> {
            val w = shape.width / 2 + extra
            val h = shape.height / 2 + extra
            val c = cos(shape.angle)
            val s = sin(shape.angle)
            val all = listOf(-w to -h, w to -h, w to h, -w to h).map { (u, v) ->
                PointF(((shape.centerX + u * c - v * s) * stretchX).toFloat(), ((shape.centerY + u * s + v * c) * stretchY).toFloat())
            }
            return listOf(all.minBy { it.x + it.y }, all.maxBy { it.x - it.y }, all.maxBy { it.x + it.y }, all.minBy { it.x - it.y })
        }
        // Slightly tighter than what is read, to match the line sizes ML Kit reports.
        val tight = corners(margin * 0.55f)
        val box = Box(
            tight.minOf { it.x }.roundToInt(), tight.minOf { it.y }.roundToInt(),
            tight.maxOf { it.x }.roundToInt(), tight.maxOf { it.y }.roundToInt(),
        ).clip(Box(0, 0, picture.width, picture.height))
        return Quad(corners(margin), box)
    }

    private fun decode(picture: Bitmap, quad: Quad, isColumn: Boolean): Pair<String, Float> {
        val length = if (isColumn) quad.height else quad.width
        val thickness = if (isColumn) quad.width else quad.height
        if (length < 4 || thickness < 4) return "" to 0f
        val width = ceil(LINE_HEIGHT * length / thickness).toInt().coerceIn(LINE_HEIGHT, MAX_LINE_WIDTH)
        // A column is laid on its side, top to the left, the way the network learned to read it.
        val order = if (isColumn) listOf(1, 2, 3, 0) else listOf(0, 1, 2, 3)
        val from = FloatArray(8) { i -> quad.corners[order[i / 2]].let { if (i % 2 == 0) it.x else it.y } }
        val to = floatArrayOf(0f, 0f, width.toFloat(), 0f, width.toFloat(), LINE_HEIGHT.toFloat(), 0f, LINE_HEIGHT.toFloat())
        val matrix = Matrix()
        if (!matrix.setPolyToPoly(from, 0, to, 0, 4)) return "" to 0f
        val line = Bitmap.createBitmap(width, LINE_HEIGHT, Bitmap.Config.ARGB_8888)
        Canvas(line).apply {
            drawColor(Color.WHITE)
            drawBitmap(picture, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val padded = max(width, MIN_LINE_WIDTH)
        val input = pixelsOf(line, padded, READ_MEAN, READ_DEVIATION)
        line.recycle()

        // The reading model was extended to pick the best letter of every step, see tools/prepare_ppocr.py.
        return run(networks().decoder, input, LINE_HEIGHT, padded) { result ->
            val best = (result[0] as OnnxTensor).longBuffer
            val scores = floatsOf(result[1])
            val text = StringBuilder()
            var sum = 0f
            var letters = 0
            var previous = 0
            for (step in scores.indices) {
                val letter = best.get(step).toInt()
                if (letter != 0 && letter != previous) {
                    text.append(characters.getOrElse(letter) { "" })
                    sum += scores[step]
                    letters++
                }
                previous = letter
            }
            text.toString() to (if (letters == 0) 0f else sum / letters)
        }
    }

    private fun floatsOf(value: OnnxValue): FloatArray =
        (value as OnnxTensor).floatBuffer.let { buffer -> FloatArray(buffer.remaining()).also(buffer::get) }

    /** Blue, green and red planes, as the networks expect. Space right of the picture stays zero. */
    private fun pixelsOf(bitmap: Bitmap, paddedWidth: Int, mean: FloatArray, deviation: FloatArray): FloatBuffer {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val values = FloatArray(3 * paddedWidth * height)
        for (plane in 0..2) {
            val shift = plane * 8
            val table = FloatArray(256) { (it / 255f - mean[plane]) / deviation[plane] }
            for (y in 0 until height) {
                val row = y * width
                val target = (plane * height + y) * paddedWidth
                for (x in 0 until width) values[target + x] = table[pixels[row + x] shr shift and 255]
            }
        }
        return ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(values)
            rewind()
        }
    }

    private fun <T> run(session: OrtSession, input: FloatBuffer, height: Int, width: Int, use: (OrtSession.Result) -> T): T =
        OnnxTensor.createTensor(environment, input, longArrayOf(1, 3, height.toLong(), width.toLong())).use { tensor ->
            session.run(mapOf(session.inputNames.first() to tensor)).use(use)
        }

    private companion object {
        const val PIXEL_THRESHOLD = 0.2f
        const val BOX_THRESHOLD = 0.45f
        const val WIDEN = 1.4f
        const val MIN_CONFIDENCE = 0.5f
        const val MAX_SLANT = 35.0
        const val MAX_PIXELS = 3_600_000
        const val LINE_HEIGHT = 48
        const val MIN_LINE_WIDTH = 320
        const val MAX_LINE_WIDTH = 3200
        val FIND_MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        val FIND_DEVIATION = floatArrayOf(0.229f, 0.224f, 0.225f)
        val READ_MEAN = floatArrayOf(0.5f, 0.5f, 0.5f)
        val READ_DEVIATION = floatArrayOf(0.5f, 0.5f, 0.5f)
    }
}
