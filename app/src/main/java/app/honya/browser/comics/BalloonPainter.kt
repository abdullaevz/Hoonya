package app.honya.browser.comics

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.honya.browser.translate.Language
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A transparent picture to lay over the page at [box]. Only the pixels that change are painted. */
class Patch(val box: Box, val bitmap: Bitmap)

/** What the picture looks like around one balloon's text, worked out before translating it. */
class Surface(val crop: Box, val pixels: IntArray, val background: Int, val isPlain: Boolean) {
    val isDark get() = luminance(background) < 110
}

private fun red(c: Int) = c shr 16 and 255
private fun green(c: Int) = c shr 8 and 255
private fun blue(c: Int) = c and 255
private fun luminance(c: Int) = (red(c) * 299 + green(c) * 587 + blue(c) * 114) / 1000
private fun distance(a: Int, b: Int) =
    max(abs(red(a) - red(b)), max(abs(green(a) - green(b)), abs(blue(a) - blue(b))))

private inline fun around(i: Int, width: Int, height: Int, action: (Int) -> Unit) {
    val x = i % width
    val y = i / width
    if (x > 0) action(i - 1)
    if (x < width - 1) action(i + 1)
    if (y > 0) action(i - width)
    if (y < height - 1) action(i + width)
}

class BalloonPainter(private val page: Bitmap) {
    private val bounds = Box(0, 0, page.width, page.height)
    private val typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

    /** True when most of the gap between two lines is crossed by something, such as an outline. */
    fun isDivided(a: Box, b: Box): Boolean {
        val left = max(a.left, b.left)
        val right = min(a.right, b.right)
        val top = max(a.top, b.top)
        val bottom = min(a.bottom, b.bottom)
        val stacked = right - left > bottom - top
        val gap = if (stacked) Box(left, min(a.bottom, b.bottom), right, max(a.top, b.top))
        else Box(min(a.right, b.right), top, max(a.left, b.left), bottom)
        val area = gap.clip(bounds)
        if (area.width < 3 || area.height < 3) return false
        val pixels = IntArray(area.width * area.height)
        page.getPixels(pixels, 0, area.width, area.left, area.top, area.width, area.height)
        val background = mostCommon(pixels.asList())
        val across = if (stacked) area.width else area.height
        val along = if (stacked) area.height else area.width
        val crossed = (0 until across).count { i ->
            (0 until along).any { j ->
                distance(pixels[if (stacked) j * area.width + i else i * area.width + j], background) > 90
            }
        }
        return crossed > across * 0.8
    }

    fun examine(balloon: Balloon): Surface {
        val size = balloon.lineSize
        val room = if (balloon.isVertical) max(size * 3, balloon.box.height * 3 / 5) else max(size * 2, balloon.box.width * 3 / 5)
        val crop = balloon.box.grow(room, max(size * 2, 8)).clip(bounds)
        val pixels = IntArray(crop.width * crop.height)
        page.getPixels(pixels, 0, crop.width, crop.left, crop.top, crop.width, crop.height)

        val inner = boxesOf(balloon, 0, crop)
        val outer = boxesOf(balloon, max(3, size * 2 / 5), crop)
        val ring = ArrayList<Int>()
        for (box in outer) for (y in box.top until box.bottom step 2) for (x in box.left until box.right step 2) {
            if (inner.none { it.contains(x, y) }) ring.add(pixels[y * crop.width + x])
        }
        val background = mostCommon(ring)
        val plain = ring.isNotEmpty() && ring.count { distance(it, background) < 48 } >= ring.size * 0.72
        return Surface(crop, pixels, background, plain)
    }

    /** The same text in plain black on white and twice as large, which is easier to read off busy art. */
    fun simplify(balloon: Balloon, surface: Surface): Bitmap {
        val area = balloon.box.moveInto(surface.crop).grow(balloon.lineSize / 2).clip(Box(0, 0, surface.crop.width, surface.crop.height))
        val pixels = IntArray(area.width * area.height)
        var dark = 0
        var light = 0
        for (y in 0 until area.height) for (x in 0 until area.width) {
            val shade = luminance(surface.pixels[(area.top + y) * surface.crop.width + area.left + x])
            if (shade < 70) dark++ else if (shade > 225) light++
            pixels[y * area.width + x] = shade
        }
        val lightInk = light > dark * 3
        for (i in pixels.indices) {
            val isInk = if (lightInk) pixels[i] > 200 else pixels[i] < 100
            pixels[i] = if (isInk) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        dropLargeShapes(pixels, area.width, area.height, balloon.lineSize * 2)
        val plain = Bitmap.createBitmap(pixels, area.width, area.height, Bitmap.Config.ARGB_8888)
        return Bitmap.createScaledBitmap(plain, area.width * 2, area.height * 2, true)
    }

    /** Whitens black shapes that are bigger than a letter: shelves, hair and other pieces of the drawing. */
    private fun dropLargeShapes(pixels: IntArray, width: Int, height: Int, limit: Int) {
        val black = 0xFF000000.toInt()
        val seen = BooleanArray(pixels.size)
        val shape = IntArray(pixels.size)
        for (first in pixels.indices) {
            if (pixels[first] != black || seen[first]) continue
            var count = 1
            var next = 0
            var extent = Box(first % width, first / width, first % width + 1, first / width + 1)
            shape[0] = first
            seen[first] = true
            while (next < count) {
                val i = shape[next++]
                extent = extent.union(Box(i % width, i / width, i % width + 1, i / width + 1))
                around(i, width, height) { if (pixels[it] == black && !seen[it]) { seen[it] = true; shape[count++] = it } }
            }
            if (extent.width > limit || extent.height > limit) for (k in 0 until count) pixels[shape[k]] = 0xFFFFFFFF.toInt()
        }
    }

    /** [others] are the lines of the other balloons, which must stay untouched. */
    fun paint(balloon: Balloon, surface: Surface, text: String, language: Language, others: List<Box> = emptyList()): Patch? {
        val crop = surface.crop
        val width = crop.width
        val height = crop.height
        val size = balloon.lineSize
        val cleaned = IntArray(width * height) // transparent where the page stays as it is
        val ink = if (surface.isPlain) wipe(balloon, surface, cleaned, others) else smooth(balloon, surface, cleaned)

        val start = balloon.box.moveInto(crop)
        val area = if (surface.isPlain) spread(start, balloon, surface, cleaned) else start.grow(size / 3).clip(Box(0, 0, width, height))
        if (area.width < 8 || area.height < 8) return null

        val layer = Bitmap.createBitmap(cleaned, width, height, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)
        val written = write(Canvas(layer), text, area, size, ink, language, outlined = !surface.isPlain)

        var used = written
        // Letters found beside the lines were cleaned too, see wipe().
        used = used.union(balloon.box.grow(size, size * 3 / 2).moveInto(crop))
        used = used.grow(2).clip(Box(0, 0, width, height))
        val trimmed = Bitmap.createBitmap(layer, used.left, used.top, used.width, used.height)
        return Patch(Box(crop.left + used.left, crop.top + used.top, crop.left + used.right, crop.top + used.bottom), trimmed)
    }

    /** Removes letters from a plain balloon and leaves its outline and the art alone. Returns the ink color. */
    private fun wipe(balloon: Balloon, surface: Surface, out: IntArray, others: List<Box>): Int {
        val width = surface.crop.width
        val height = surface.crop.height
        val boxes = boxesOf(balloon, max(3, balloon.lineSize * 2 / 5), surface.crop)
        val inside = BooleanArray(width * height)
        for (box in boxes) for (y in box.top until box.bottom) for (x in box.left until box.right) inside[y * width + x] = true
        // The reader can miss a letter or a "?!" beside the lines it found. Those are looked for close by.
        val size = balloon.lineSize
        val near = balloon.box.grow(size, size * 3 / 2).moveInto(surface.crop).clip(Box(0, 0, width, height))
        val foreign = others.map { it.moveInto(surface.crop) }
        val marked = BooleanArray(width * height) { distance(surface.pixels[it], surface.background) > 22 }

        // Each connected mark is a letter or part of the drawing. Letters lie mostly inside the text
        // area, while an outline only passes through it.
        val keep = BooleanArray(width * height)
        val seen = BooleanArray(width * height)
        val mark = IntArray(width * height)
        for (first in marked.indices) {
            val x0 = first % width
            val y0 = first / width
            if (!marked[first] || seen[first] || !near.contains(x0, y0)) continue
            var count = 1
            var next = 0
            var within = 0
            var extent = Box(x0, y0, x0 + 1, y0 + 1)
            mark[0] = first
            seen[first] = true
            while (next < count) {
                val i = mark[next++]
                if (inside[i]) within++
                extent = extent.union(Box(i % width, i / width, i % width + 1, i / width + 1))
                around(i, width, height) { if (marked[it] && !seen[it]) { seen[it] = true; mark[count++] = it } }
            }
            val isLoneLetter = extent.width < size * 3 / 2 && extent.height < size * 3 / 2 && count > size / 2 &&
                extent == extent.clip(near) && foreign.none { it.contains(extent.left, extent.top) || it.contains(extent.right, extent.bottom) }
            if (within < count * 0.6 && !isLoneLetter) for (k in 0 until count) keep[mark[k]] = true
            else for (k in 0 until count) inside[mark[k]] = true
        }
        // A letter that touches the outline is cut free along the edge of its line.
        for (box in boxesOf(balloon, 0, surface.crop)) for (y in box.top until box.bottom) for (x in box.left until box.right) {
            keep[y * width + x] = false
        }

        var strongest = 0
        for (i in marked.indices) if (marked[i] && inside[i] && !keep[i]) strongest = max(strongest, distance(surface.pixels[i], surface.background))
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (i in marked.indices) if (marked[i] && inside[i] && !keep[i]) {
            val color = surface.pixels[i]
            if (distance(color, surface.background) >= strongest * 0.75) { r += red(color); g += green(color); b += blue(color); n++ }
            out[i] = opaque(surface.background)
            around(i, width, height) { if (inside[it] && !keep[it]) out[it] = opaque(surface.background) }
        }
        val fallback = if (surface.isDark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        if (n == 0 || strongest < 80) return fallback
        return opaque(((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt())
    }

    /** Text drawn straight on the art: fills its place with the colors around it. Returns the ink color. */
    private fun smooth(balloon: Balloon, surface: Surface, out: IntArray): Int {
        val width = surface.crop.width
        val height = surface.crop.height
        val hole = BooleanArray(width * height)
        var dark = 0
        var light = 0
        for (box in boxesOf(balloon, max(2, balloon.lineSize / 5), surface.crop)) {
            for (y in box.top until box.bottom) for (x in box.left until box.right) {
                val i = y * width + x
                hole[i] = true
                val shade = luminance(surface.pixels[i])
                if (shade < 70) dark++ else if (shade > 200) light++
            }
        }
        val filled = fillHoles(surface.pixels, hole, width, height)
        for (i in hole.indices) if (hole[i]) out[i] = opaque(filled[i])
        return if (light > dark * 3) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    }

    /** Averages known pixels into ever smaller pictures, then fills the holes back from those. */
    private fun fillHoles(pixels: IntArray, hole: BooleanArray, width: Int, height: Int): IntArray {
        if (hole.none { it }) return pixels
        if (width <= 1 && height <= 1) return pixels
        val halfWidth = (width + 1) / 2
        val halfHeight = (height + 1) / 2
        val small = IntArray(halfWidth * halfHeight)
        val smallHole = BooleanArray(halfWidth * halfHeight)
        for (y in 0 until halfHeight) for (x in 0 until halfWidth) {
            var r = 0; var g = 0; var b = 0; var n = 0
            for (dy in 0..1) for (dx in 0..1) {
                val px = x * 2 + dx
                val py = y * 2 + dy
                if (px < width && py < height && !hole[py * width + px]) {
                    val c = pixels[py * width + px]
                    r += red(c); g += green(c); b += blue(c); n++
                }
            }
            if (n == 0) smallHole[y * halfWidth + x] = true
            else small[y * halfWidth + x] = ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
        if (smallHole.all { it }) return pixels
        val filled = fillHoles(small, smallHole, halfWidth, halfHeight)
        val result = pixels.copyOf()
        for (y in 0 until height) for (x in 0 until width) if (hole[y * width + x]) {
            // Blending the four nearest cells keeps the fill free of visible squares.
            val fx = ((x - 0.5f) / 2).coerceIn(0f, (halfWidth - 1).toFloat())
            val fy = ((y - 0.5f) / 2).coerceIn(0f, (halfHeight - 1).toFloat())
            val x0 = fx.toInt(); val y0 = fy.toInt()
            val x1 = min(x0 + 1, halfWidth - 1); val y1 = min(y0 + 1, halfHeight - 1)
            val wx = fx - x0; val wy = fy - y0
            fun mix(channel: (Int) -> Int): Int {
                val upper = channel(filled[y0 * halfWidth + x0]) * (1 - wx) + channel(filled[y0 * halfWidth + x1]) * wx
                val lower = channel(filled[y1 * halfWidth + x0]) * (1 - wx) + channel(filled[y1 * halfWidth + x1]) * wx
                return (upper * (1 - wy) + lower * wy).roundToInt()
            }
            result[y * width + x] = (mix(::red) shl 16) or (mix(::green) shl 8) or mix(::blue)
        }
        return result
    }

    /** Widens the text area while the balloon is still empty there. */
    private fun spread(start: Box, balloon: Balloon, surface: Surface, cleaned: IntArray): Box {
        val width = surface.crop.width
        val height = surface.crop.height
        val size = balloon.lineSize
        fun isFree(x: Int, y: Int): Boolean {
            val i = y * width + x
            return cleaned[i] != 0 || distance(surface.pixels[i], surface.background) < 40
        }
        fun columnFree(x: Int, box: Box) = (box.top until box.bottom).count { isFree(x, it) } >= box.height * 0.97
        fun rowFree(y: Int, box: Box) = (box.left until box.right).count { isFree(it, y) } >= box.width * 0.97

        val sideways = if (balloon.isVertical) start.height * 3 / 5 else max(start.width / 2, size * 2)
        val limit = start.grow(sideways, size * 3 / 2).clip(Box(1, 1, width - 1, height - 1))
        var box = start.clip(Box(0, 0, width, height))
        var growing = true
        while (growing) {
            growing = false
            // Both sides move together so the text stays centered in its balloon.
            if (box.left > limit.left && box.right < limit.right && columnFree(box.left - 1, box) && columnFree(box.right, box)) {
                box = box.copy(left = box.left - 1, right = box.right + 1); growing = true
            }
            if (box.top > limit.top && box.bottom < limit.bottom && rowFree(box.top - 1, box) && rowFree(box.bottom, box)) {
                box = box.copy(top = box.top - 1, bottom = box.bottom + 1); growing = true
            }
        }
        val inset = Box(box.left + size / 4, box.top + size / 6, box.right - size / 4, box.bottom - size / 6)
        return if (inset.width >= start.width && inset.height >= start.height) inset else box
    }

    private fun write(canvas: Canvas, text: String, area: Box, size: Int, ink: Int, language: Language, outlined: Boolean): Box {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = this@BalloonPainter.typeface
            textLocale = Locale.forLanguageTag(language.code)
        }
        // Smaller than this cannot be read when the page fills a phone screen.
        val smallest = max(size * 0.5f, page.width / 58f)
        var textSize = max(size * 1.15f, smallest)
        var layout: StaticLayout
        while (true) {
            paint.textSize = textSize
            layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, area.width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .setLineSpacing(0f, 0.95f)
                .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .build()
            val wordsFit = language.joinsWithoutSpaces || text.split(' ').all { paint.measureText(it) + 2 <= area.width }
            val unbroken = (1 until layout.lineCount).all { text[layout.getLineStart(it) - 1] == ' ' }
            if ((layout.height <= area.height && wordsFit && (unbroken || language.joinsWithoutSpaces)) || textSize <= smallest) break
            textSize = max(textSize * 0.94f, smallest)
        }
        // Better a little over the edge than a word broken in two.
        val longest = text.split(' ').maxOf { paint.measureText(it) }.roundToInt() + 2
        var left = area.left
        if (!language.joinsWithoutSpaces && longest > area.width) {
            val wide = min(longest, canvas.width)
            left = (area.left + (area.width - wide) / 2).coerceIn(0, canvas.width - wide)
            layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, wide)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(0f, 0.95f).build()
        }
        val top = area.top + (area.height - layout.height) / 2
        canvas.save()
        canvas.translate(left.toFloat(), top.toFloat())
        if (outlined) {
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeWidth = textSize * 0.22f
            paint.color = if (luminance(ink) > 128) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            layout.draw(canvas)
            paint.style = Paint.Style.FILL
        }
        paint.color = ink
        layout.draw(canvas)
        canvas.restore()
        return area.union(Box(left, top, left + layout.width, top + layout.height))
    }

    private fun boxesOf(balloon: Balloon, extra: Int, crop: Box) = (balloon.lines + balloon.notes).map {
        it.box.grow(extra).moveInto(crop).clip(Box(0, 0, crop.width, crop.height))
    }

    private fun Box.moveInto(crop: Box) = Box(left - crop.left, top - crop.top, right - crop.left, bottom - crop.top)

    private fun opaque(color: Int) = color or 0xFF000000.toInt()

    private fun mostCommon(pixels: List<Int>): Int {
        if (pixels.isEmpty()) return 0xFFFFFFFF.toInt()
        fun bin(c: Int) = (red(c) shr 4 shl 8) or (green(c) shr 4 shl 4) or (blue(c) shr 4)
        val counts = IntArray(4096)
        for (c in pixels) counts[bin(c)]++
        val top = counts.indices.maxBy { counts[it] }
        var r = 0L; var g = 0L; var b = 0L
        for (c in pixels) if (bin(c) == top) { r += red(c); g += green(c); b += blue(c) }
        val n = counts[top]
        return opaque(((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt())
    }
}
