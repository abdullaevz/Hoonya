package app.honya.browser.comics

import kotlin.math.max
import kotlin.math.min

/** How the panels of a comic follow each other. */
enum class ReadingDirection { Auto, RightToLeft, LeftToRight }

/** Manga pages run right to left, also when translated. Strips made for scrolling run left to right. */
fun ReadingDirection.isRightToLeft(isStrip: Boolean) = when (this) {
    ReadingDirection.Auto -> !isStrip
    ReadingDirection.RightToLeft -> true
    ReadingDirection.LeftToRight -> false
}

/** The bright pixels of a page. White gutters between the panels show where one ends. */
class Brightness(val width: Int, val height: Int, private val isBright: BooleanArray) {
    private fun darkInRow(area: Box, y: Int, limit: Int): Boolean {
        var dark = 0
        for (x in area.left until area.right) if (!isBright[y * width + x] && ++dark > limit) return true
        return false
    }

    private fun darkInColumn(area: Box, x: Int, limit: Int): Boolean {
        var dark = 0
        for (y in area.top until area.bottom) if (!isBright[y * width + x] && ++dark > limit) return true
        return false
    }

    /** Splits [area] at its gutters and drops the empty margins. */
    fun split(area: Box, intoRows: Boolean): List<Box> {
        val start = if (intoRows) area.top else area.left
        val end = if (intoRows) area.bottom else area.right
        // Panel borders are at least a few pixels, so a line crossing two of them is no gutter.
        val limit = (if (intoRows) area.width else area.height) / 500
        val gutter = max(3, width / 250)
        val pieces = mutableListOf<IntRange>()
        var from = -1
        var last = -1
        for (i in start until end) {
            if (!(if (intoRows) darkInRow(area, i, limit) else darkInColumn(area, i, limit))) continue
            if (from >= 0 && i - last > gutter) { pieces += from..last; from = i }
            if (from < 0) from = i
            last = i
        }
        if (from >= 0) pieces += from..last
        return pieces.map {
            if (intoRows) Box(area.left, it.first, area.right, it.last + 1) else Box(it.first, area.top, it.last + 1, area.bottom)
        }
    }
}

/** Finds the panels of [area] in reading order. Slanted or overlapping panels stay together as one. */
fun panelsOf(page: Brightness, area: Box, rightToLeft: Boolean, depth: Int = 0): List<Box> {
    if (depth > 8 || area.width < page.width / 12 || area.height < page.width / 12) return listOf(area)
    val rows = page.split(area, intoRows = true)
    if (rows.size > 1) return rows.flatMap { panelsOf(page, it, rightToLeft, depth + 1) }
    val inner = rows.firstOrNull() ?: return emptyList()
    val columns = page.split(inner, intoRows = false)
    if (columns.size > 1) return (if (rightToLeft) columns.reversed() else columns).flatMap { panelsOf(page, it, rightToLeft, depth + 1) }
    return listOf(columns.firstOrNull() ?: inner)
}

/** The positions of [balloons] in reading order: panel by panel, and by their place inside each panel. */
fun readingOrder(balloons: List<Box>, panels: List<Box>, rightToLeft: Boolean): List<Int> {
    fun shared(a: Box, b: Box) = max(0, min(a.right, b.right) - max(a.left, b.left)).toLong() * max(0, min(a.bottom, b.bottom) - max(a.top, b.top))
    fun panelOf(balloon: Box): Int {
        val best = panels.indices.maxByOrNull { shared(balloon, panels[it]) } ?: return 0
        if (shared(balloon, panels[best]) > 0) return best
        // Text in a gutter goes with the nearest panel.
        return panels.indices.minBy { i ->
            val p = panels[i]
            val dx = max(0, max(p.left - balloon.right, balloon.left - p.right)).toLong()
            val dy = max(0, max(p.top - balloon.bottom, balloon.top - p.bottom)).toLong()
            dx * dx + dy * dy
        }
    }
    return balloons.indices.groupBy { panelOf(balloons[it]) }.toSortedMap().values.flatMap { orderInPanel(it, balloons, rightToLeft) }
}

private fun orderInPanel(group: List<Int>, boxes: List<Box>, rightToLeft: Boolean): List<Int> {
    if (group.size < 2) return group
    fun cut(start: (Box) -> Int, end: (Box) -> Int): List<List<Int>> {
        val parts = mutableListOf<MutableList<Int>>()
        var reach = Int.MIN_VALUE
        for (i in group.sortedBy { start(boxes[it]) }) {
            if (parts.isEmpty() || start(boxes[i]) >= reach) parts += mutableListOf(i) else parts.last() += i
            reach = max(reach, end(boxes[i]))
        }
        return parts
    }
    val rows = cut(Box::top, Box::bottom)
    if (rows.size > 1) return rows.flatMap { orderInPanel(it, boxes, rightToLeft) }
    val columns = cut(Box::left, Box::right)
    if (columns.size > 1) return (if (rightToLeft) columns.reversed() else columns).flatMap { orderInPanel(it, boxes, rightToLeft) }
    return group.sortedWith(compareBy({ boxes[it].top }, { if (rightToLeft) -boxes[it].right else boxes[it].left }))
}
