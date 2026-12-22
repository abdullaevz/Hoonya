package app.honya.browser.comics

import kotlin.math.max
import kotlin.math.min

/**
 * Merges what the two readers found. Text seen by only one of them is kept. Where both read the
 * same place, PP-OCRv6 is right more often, so ML Kit is preferred only when PP-OCRv6 is unsure and
 * ML Kit is not. The limits come from a comparison on 30 comic pages.
 */
fun combineReadings(mlKit: List<TextLine>, paddle: List<TextLine>): List<TextLine> {
    val lines = mlKit + paddle
    val parent = IntArray(lines.size) { it }
    fun root(i: Int): Int = if (parent[i] == i) i else root(parent[i]).also { parent[i] = it }
    for (i in mlKit.indices) for (j in mlKit.size until lines.size) {
        if (sharesPlace(lines[i].box, lines[j].box)) parent[root(j)] = root(i)
    }
    return lines.indices.groupBy(::root).values.flatMap { members ->
        val (first, second) = members.partition { it < mlKit.size }.let { (a, b) -> a.map(lines::get) to b.map(lines::get) }
        when {
            second.isEmpty() -> first
            first.isEmpty() -> second.filter { it.confidence >= LONE_LIMIT }
            certainty(second) < PADDLE_UNSURE && certainty(first) > ML_KIT_SURE -> first
            else -> second
        }
    }
}

private fun sharesPlace(a: Box, b: Box): Boolean {
    val shared = a.clip(b)
    if (shared.width <= 0 || shared.height <= 0) return false
    return shared.width * shared.height > min(a.width * a.height, b.width * b.height) * 0.5
}

private fun certainty(lines: List<TextLine>): Double {
    val letters = max(1, lines.sumOf { it.text.length })
    return lines.sumOf { it.confidence.toDouble() * it.text.length } / letters
}

private const val PADDLE_UNSURE = 0.9
private const val ML_KIT_SURE = 0.6
private const val LONE_LIMIT = 0.6f
