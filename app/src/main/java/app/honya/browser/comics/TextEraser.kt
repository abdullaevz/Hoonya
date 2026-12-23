package app.honya.browser.comics

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A line of lettering as a rectangle that can be slanted. [angle] is in degrees, clockwise. */
class LetterLine(val centerX: Float, val centerY: Float, val width: Float, val height: Float, val angle: Float) {
    private val c = cos(Math.toRadians(angle.toDouble())).toFloat()
    private val s = sin(Math.toRadians(angle.toDouble())).toFloat()

    fun contains(x: Int, y: Int, extra: Float): Boolean {
        val dx = x - centerX
        val dy = y - centerY
        return abs(dx * c + dy * s) <= width / 2 + extra && abs(-dx * s + dy * c) <= height / 2 + extra
    }

    fun bounds(extra: Float): Box {
        val halfWidth = (abs(c) * width + abs(s) * height) / 2 + extra
        val halfHeight = (abs(s) * width + abs(c) * height) / 2 + extra
        return Box((centerX - halfWidth).toInt(), (centerY - halfHeight).toInt(), (centerX + halfWidth).toInt() + 1, (centerY + halfHeight).toInt() + 1)
    }
}

/** The page without the lettering: 0 in [pixels] where nothing changes. [outline] is null for letters without one. */
class Erased(val pixels: IntArray, val ink: Int, val outline: Int?)

/**
 * Takes lettering off a drawing. Only the letters and their outline are removed, and the gaps are
 * filled with pieces of the drawing around them, so lines and patterns go on underneath.
 */
class TextEraser(private val pixels: IntArray, private val width: Int, private val height: Int) {
    private val shade = IntArray(pixels.size) { luminance(pixels[it]) }

    private class Letters(val mask: BooleanArray, val area: Int, val isDark: Boolean)

    /** Null when the letters cannot be told from what is behind them. */
    fun inkOf(lines: List<LetterLine>, size: Int): Int? {
        val (_, found) = find(lines, size)
        return if (found.area < areaOf(lines) * 0.08) null else averageOf(found.mask)
    }

    private fun areaOf(lines: List<LetterLine>) = lines.sumOf { (it.width * it.height).toDouble() }

    private fun find(lines: List<LetterLine>, size: Int): Pair<BooleanArray, Letters> {
        val inLine = BooleanArray(pixels.size)
        val zone = BooleanArray(pixels.size)
        for (line in lines) {
            val area = line.bounds(size * 0.6f).clip(Box(0, 0, width, height))
            for (y in area.top until area.bottom) for (x in area.left until area.right) {
                if (line.contains(x, y, size * 0.6f)) zone[y * width + x] = true
                if (line.contains(x, y, size * 0.12f)) inLine[y * width + x] = true
            }
        }
        val dark = lettersIn(zone, inLine, size, isDark = true)
        val light = lettersIn(zone, inLine, size, isDark = false)
        zoneOfLast = zone
        return inLine to if (dark.area >= light.area) dark else light
    }

    private var zoneOfLast = BooleanArray(0)

    fun erase(lines: List<LetterLine>, size: Int): Erased {
        val (inLine, found) = find(lines, size)
        val zone = zoneOfLast
        val hole: BooleanArray
        var outline: Int? = null
        // Letters cover a good part of their line. Less than that means they could not be told from the drawing.
        if (found.area < areaOf(lines) * 0.08) {
            hole = BooleanArray(pixels.size) { inLine[it] }
        } else {
            val around = outlineOf(found, zone, size)
            outline = around.second
            hole = around.first
        }
        val ink = if (found.area == 0) (if (outline == BLACK) WHITE else BLACK) else averageOf(found.mask)
        val filled = Inpainter(pixels, hole, width, height).fill()
        return Erased(IntArray(pixels.size) { if (hole[it]) filled[it] or BLACK else 0 }, ink, outline)
    }

    /** The marks that look like letters: about as tall as the line, inside it, and not part of something larger. */
    private fun lettersIn(zone: BooleanArray, inLine: BooleanArray, size: Int, isDark: Boolean): Letters {
        val mask = BooleanArray(pixels.size)
        val seen = BooleanArray(pixels.size)
        val stack = IntArray(pixels.size)
        fun isMark(i: Int) = zone[i] && if (isDark) shade[i] < DARK else shade[i] > LIGHT
        var area = 0
        for (first in pixels.indices) {
            if (seen[first] || !inLine[first] || !isMark(first)) continue
            var count = 1
            var next = 0
            var inside = 0
            var leaves = false
            var left = width; var right = 0; var top = height; var bottom = 0
            stack[0] = first
            seen[first] = true
            while (next < count) {
                val i = stack[next++]
                val x = i % width
                val y = i / width
                if (inLine[i]) inside++
                left = min(left, x); right = max(right, x); top = min(top, y); bottom = max(bottom, y)
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx
                    val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= width || ny >= height) { leaves = true; continue }
                    val n = ny * width + nx
                    if (!zone[n]) leaves = true
                    else if (!seen[n] && isMark(n)) { seen[n] = true; stack[count++] = n }
                }
            }
            val tall = bottom - top + 1
            val wide = right - left + 1
            // Letters touch each other in hand lettering, so a mark can be several letters wide.
            // Dots, commas and broken off strokes.
            val isSpeck = !leaves && inside == count && tall <= size * 1.2 && wide <= size * 1.2 && count >= 3
            val isLetter = isSpeck || !leaves && inside >= count * 0.7 && tall <= size * 1.7 && wide <= size * 7 && count >= max(3, size * size / 200) &&
                count < wide * tall * 0.9 + size
            if (!isLetter) continue
            for (k in 0 until count) mask[stack[k]] = true
            if (tall >= size * 0.35) area += count
        }
        return Letters(mask, area, isDark)
    }

    /** Grows the letters over their outline and soft edges. Also gives the color of the outline. */
    private fun outlineOf(letters: Letters, zone: BooleanArray, size: Int): Pair<BooleanArray, Int?> {
        val most = max(2, (size * 0.32f).roundToInt())
        val distance = IntArray(pixels.size) { if (letters.mask[it]) 0 else Int.MAX_VALUE }
        var front = pixels.indices.filter { letters.mask[it] }
        val rings = ArrayList<List<Int>>()
        for (step in 1..most + 2) {
            val ring = ArrayList<Int>()
            for (i in front) {
                val x = i % width
                val y = i / width
                // Alternating between 4 and 8 neighbours keeps the growth round.
                for (dy in -1..1) for (dx in -1..1) {
                    if ((dx == 0 && dy == 0) || (step % 2 == 0 && dx != 0 && dy != 0)) continue
                    val nx = x + dx
                    val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue
                    val n = ny * width + nx
                    if (distance[n] == Int.MAX_VALUE) { distance[n] = step; ring.add(n) }
                }
            }
            rings.add(ring)
            front = ring
        }
        fun opposite(i: Int) = if (letters.isDark) shade[i] > 200 else shade[i] < 70
        val shares = rings.map { ring -> if (ring.isEmpty()) 0.0 else ring.count(::opposite).toDouble() / ring.size }
        // The first ring is the soft edge of the letters, the outline shows from the second or third on.
        val hasOutline = shares.drop(1).take(2).any { it > 0.72 }
        var reach = 2
        if (hasOutline) {
            reach = shares.indexOfLast { it > 0.45 } + 1
            for (step in 2 until shares.size) if (shares[step] < 0.45) { reach = step; break }
            // The outline has a soft edge of its own.
            reach = min(reach + 2, most + 2)
        }
        val hole = BooleanArray(pixels.size) { distance[it] <= reach }
        // Specks shut in between the letters would look like dirt.
        for (step in 1..2) for (i in hole.indices) if (!hole[i] && zone[i] && neighbours(i).count { hole[it] } >= 3) hole[i] = true
        return hole to if (hasOutline) (if (letters.isDark) WHITE else BLACK) else null
    }

    private fun neighbours(i: Int) = buildList(4) {
        val x = i % width
        if (x > 0) add(i - 1)
        if (x < width - 1) add(i + 1)
        if (i >= width) add(i - width)
        if (i < pixels.size - width) add(i + width)
    }

    /** The color of the letters without their soft edges. */
    private fun averageOf(mask: BooleanArray): Int {
        val core = mask.indices.filter { i -> mask[i] && neighbours(i).all { mask[it] } }.ifEmpty { mask.indices.filter { mask[it] } }
        val red = core.sumOf { pixels[it] shr 16 and 255 } / core.size
        val green = core.sumOf { pixels[it] shr 8 and 255 } / core.size
        val blue = core.sumOf { pixels[it] and 255 } / core.size
        return BLACK or (red shl 16) or (green shl 8) or blue
    }

    private companion object {
        const val DARK = 105
        const val LIGHT = 178
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        fun luminance(c: Int) = ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000
    }
}

/**
 * Fills a hole from its edge inwards with small squares copied from around it. Squares where a line of
 * the drawing runs into the hole come first, so the line continues instead of ending in a smear.
 */
class Inpainter(source: IntArray, private val hole: BooleanArray, private val width: Int, private val height: Int) {
    private val result = source.copyOf()
    private val known = BooleanArray(source.size) { !hole[it] }
    private val stride = if (hole.count { it } > 12_000) 3 else 2
    private val trust = FloatArray(source.size) { if (hole[it]) 0f else 1f }

    private fun red(c: Int) = c shr 16 and 255
    private fun green(c: Int) = c shr 8 and 255
    private fun blue(c: Int) = c and 255
    private fun shade(i: Int) = (red(result[i]) * 3 + green(result[i]) * 6 + blue(result[i])) / 10

    fun fill(): IntArray {
        var edge = result.indices.filter { !known[it] && touchesKnown(it) }.toMutableSet()
        while (edge.isNotEmpty()) {
            val center = edge.maxBy(::priorityOf)
            val x = center % width
            val y = center / width
            val best = bestMatch(x, y)
            val confidence = confidenceAt(x, y)
            for (dy in -RADIUS..RADIUS) for (dx in -RADIUS..RADIUS) {
                val nx = x + dx
                val ny = y + dy
                if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue
                val n = ny * width + nx
                if (known[n]) continue
                result[n] = if (best >= 0) result[best + dy * width + dx] else nearestKnown(n)
                trust[n] = confidence
                known[n] = true
                edge.remove(n)
            }
            for (dy in -RADIUS - 1..RADIUS + 1) for (dx in -RADIUS - 1..RADIUS + 1) {
                val nx = x + dx
                val ny = y + dy
                if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue
                val n = ny * width + nx
                if (!known[n] && touchesKnown(n)) edge.add(n)
            }
        }
        return result
    }

    private fun touchesKnown(i: Int): Boolean {
        val x = i % width
        return (x > 0 && known[i - 1]) || (x < width - 1 && known[i + 1]) || (i >= width && known[i - width]) || (i < known.size - width && known[i + width])
    }

    private fun confidenceAt(x: Int, y: Int): Float {
        var sum = 0f
        for (dy in -RADIUS..RADIUS) for (dx in -RADIUS..RADIUS) {
            val nx = x + dx
            val ny = y + dy
            if (nx in 0 until width && ny in 0 until height) sum += trust[ny * width + nx]
        }
        return sum / ((RADIUS * 2 + 1) * (RADIUS * 2 + 1))
    }

    private fun priorityOf(i: Int): Float {
        val x = i % width
        val y = i / width
        // The strongest edge among the known pixels nearby.
        var strongest = 0
        for (dy in -2..2) for (dx in -2..2) {
            val nx = x + dx
            val ny = y + dy
            if (nx < 0 || ny < 0 || nx >= width - 1 || ny >= height - 1) continue
            val n = ny * width + nx
            if (!known[n] || !known[n + 1] || !known[n + width]) continue
            strongest = max(strongest, abs(shade(n) - shade(n + 1)) + abs(shade(n) - shade(n + width)))
        }
        return confidenceAt(x, y) * (0.15f + strongest / 255f)
    }

    /** The middle of the square that fits what is already known around ([x], [y]), or -1. */
    private fun bestMatch(x: Int, y: Int): Int {
        val spots = IntArray((RADIUS * 2 + 1) * (RADIUS * 2 + 1))
        val colors = IntArray(spots.size)
        val gaps = IntArray(spots.size)
        var count = 0
        var missing = 0
        for (dy in -RADIUS..RADIUS) for (dx in -RADIUS..RADIUS) {
            val nx = x + dx
            val ny = y + dy
            if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue
            val n = ny * width + nx
            if (known[n]) { spots[count] = dy * width + dx; colors[count++] = result[n] } else gaps[missing++] = dy * width + dx
        }
        if (count == 0) return -1
        var best = -1
        var least = Float.MAX_VALUE
        for (reach in intArrayOf(NEAR, FAR)) {
            for (sy in max(RADIUS, y - reach)..min(height - 1 - RADIUS, y + reach)) {
                var sx = max(RADIUS, x - reach) + (sy and 1)
                val last = min(width - 1 - RADIUS, x + reach)
                while (sx <= last) {
                    val s = sy * width + sx
                    sx += stride
                    var usable = true
                    // Only pixels of the real drawing are copied, never filled ones.
                    for (k in 0 until missing) if (hole[s + gaps[k]]) { usable = false; break }
                    if (!usable) continue
                    // Of equal fits the nearer one is better.
                    val far = sqrt(((sx - x) * (sx - x) + (sy - y) * (sy - y)).toFloat())
                    var sum = far * count * 1.5f
                    for (k in 0 until count) {
                        val i = s + spots[k]
                        if (hole[i]) { sum += 3000f; continue }
                        val a = colors[k]
                        val b = result[i]
                        val r = red(a) - red(b)
                        val g = green(a) - green(b)
                        val bl = blue(a) - blue(b)
                        sum += r * r + g * g + bl * bl
                        if (sum >= least) break
                    }
                    if (sum < least) sum += surprise(s, gaps, missing, spots, count)
                    if (sum < least) { least = sum; best = s }
                }
            }
            if (best >= 0) return best
        }
        return best
    }

    /** Marks that nothing around the hole announces look like dirt, so calmer squares are preferred. */
    private fun surprise(s: Int, gaps: IntArray, missing: Int, spots: IntArray, count: Int): Float {
        var darkest = 255
        var brightest = 0
        for (k in 0 until count) { val v = shade(s + spots[k]); darkest = min(darkest, v); brightest = max(brightest, v) }
        var sum = 0f
        for (k in 0 until missing) {
            val v = shade(s + gaps[k])
            val off = max(max(darkest - v, v - brightest), 0)
            sum += off * off
        }
        return sum * 2
    }

    private fun nearestKnown(i: Int): Int {
        val x = i % width
        val y = i / width
        for (reach in 1 until max(width, height)) {
            for (dy in -reach..reach) for (dx in -reach..reach) {
                if (max(abs(dx), abs(dy)) != reach) continue
                val nx = x + dx
                val ny = y + dy
                if (nx in 0 until width && ny in 0 until height && known[ny * width + nx]) return result[ny * width + nx]
            }
        }
        return result[i]
    }

    private companion object {
        const val RADIUS = 4
        const val NEAR = 44
        const val FAR = 140
    }
}
