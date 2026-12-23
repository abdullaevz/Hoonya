package app.honya.browser.comics

import app.honya.browser.translate.Language
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val centerY get() = (top + bottom) / 2

    fun union(o: Box) = Box(min(left, o.left), min(top, o.top), max(right, o.right), max(bottom, o.bottom))
    fun grow(x: Int, y: Int = x) = Box(left - x, top - y, right + x, bottom + y)
    fun clip(o: Box) = Box(max(left, o.left), max(top, o.top), min(right, o.right), min(bottom, o.bottom))
    fun contains(x: Int, y: Int) = x in left until right && y in top until bottom
}

/** One line read from the picture. In vertical text a line is a column. */
data class TextLine(val text: String, val box: Box, val confidence: Float = 1f, private val slant: Float = 0f) {
    val isVertical = text.trim().length > 1 && box.height > box.width * 1.6

    /** Degrees, clockwise. Hand lettering is never quite straight, so small angles count as none. */
    val angle = if (isVertical || abs(slant) < 4 || abs(slant) > 36) 0f else slant

    /** The line itself. Around a slanted one [box] is much larger. */
    val shape: LetterLine = run {
        val c = cos(Math.toRadians(abs(angle).toDouble()))
        val s = sin(Math.toRadians(abs(angle).toDouble()))
        val width = max((box.width * c - box.height * s) / (c * c - s * s), 4.0)
        val height = max((box.height * c - box.width * s) / (c * c - s * s), 4.0)
        LetterLine((box.left + box.right) / 2f, (box.top + box.bottom) / 2f, width.toFloat(), height.toFloat(), angle)
    }
    val thickness get() = if (isVertical) box.width else shape.height.roundToInt()
}

/** Lines that belong to one balloon, in reading order. [notes] are readings printed beside kanji. */
data class Balloon(val lines: List<TextLine>, val notes: List<TextLine> = emptyList()) {
    val box = (lines + notes).map { it.box }.reduce(Box::union)
    val isVertical = lines.count { it.isVertical } * 2 > lines.size
    val confidence = lines.map { it.confidence }.average()
    val angle = lines.map { it.angle }.sorted()[lines.size / 2]
    val lineSize = lines.map { it.thickness }.sorted()[lines.size / 2]
}

/**
 * Joins lines into balloons by distance, overlap and letter size. [isDivided] looks at the picture
 * and says whether something, such as a balloon's outline, runs between two neighbouring lines.
 */
fun groupIntoBalloons(
    lines: List<TextLine>,
    language: Language,
    isDivided: (Box, Box) -> Boolean = { _, _ -> false },
): List<Balloon> {
    val hasReadings = language == Language.Japanese
    val readings = if (hasReadings) lines.filter { small -> lines.any { isReadingOf(small, it) } }.toSet() else emptySet()
    val main = lines.filter { it !in readings }

    val parent = IntArray(main.size) { it }
    fun root(i: Int): Int = if (parent[i] == i) i else root(parent[i]).also { parent[i] = it }
    for (i in main.indices) for (j in i + 1 until main.size) {
        if (root(i) != root(j) && belongTogether(main[i], main[j]) && !isDivided(main[i].box, main[j].box)) {
            parent[root(j)] = root(i)
        }
    }
    // Uneven lettering can leave two groups lying over each other. That is one text read in two pieces.
    do {
        val areas = main.indices.groupBy(::root).mapValues { (_, members) -> members.map { main[it].box }.reduce(Box::union) }.toList()
        val pair = areas.indices.firstNotNullOfOrNull { i ->
            (i + 1 until areas.size).firstOrNull { j ->
                val (first, a) = areas[i]
                val (second, b) = areas[j]
                val shared = a.clip(b)
                shared.width > 0 && shared.height > 0 &&
                    shared.width * shared.height > min(a.width * a.height, b.width * b.height) * 0.2 &&
                    main[first].isVertical == main[second].isVertical &&
                    max(main[first].thickness, main[second].thickness) < min(main[first].thickness, main[second].thickness) * 2
            }?.let { areas[i].first to areas[it].first }
        }
        if (pair != null) parent[root(pair.second)] = root(pair.first)
    } while (pair != null)

    return main.indices.groupBy(::root).values.map { members ->
        val group = members.map(main::get)
        val vertical = group.count { it.isVertical } * 2 > group.size
        val ordered = if (vertical) group.sortedByDescending { it.box.right } else inRows(group)
        Balloon(ordered, readings.filter { note -> group.any { isReadingOf(note, it) } })
    }
}

private fun isReadingOf(small: TextLine, big: TextLine): Boolean {
    if (small === big || small.thickness > big.thickness * 0.6) return false
    val reach = big.thickness / 2
    val near = big.box.grow(reach)
    return if (big.isVertical) {
        small.box.left >= big.box.right - reach && small.box.left <= near.right &&
            small.box.top >= near.top && small.box.bottom <= near.bottom
    } else {
        small.box.bottom <= big.box.top + reach && small.box.bottom >= near.top &&
            small.box.left >= near.left && small.box.right <= near.right
    }
}

private fun belongTogether(a: TextLine, b: TextLine): Boolean {
    val small = min(a.thickness, b.thickness)
    if (max(a.thickness, b.thickness) > small * 1.7) return false
    val overlapX = min(a.box.right, b.box.right) - max(a.box.left, b.box.left)
    val overlapY = min(a.box.bottom, b.box.bottom) - max(a.box.top, b.box.top)
    if (a.isVertical != b.isVertical) return false
    if (a.isVertical) {
        val beside = -overlapX < small && overlapY > min(a.box.height, b.box.height) * 0.4
        val continued = -overlapY < small * 0.5 && overlapX > small * 0.6
        return beside || continued
    }
    val below = -overlapY < small * 0.9 && overlapX > min(a.box.width, b.box.width) * 0.4
    val sameRow = -overlapX < small * 0.5 && overlapY > small * 0.6
    return below || sameRow
}

/** Top to bottom, and left to right where the reader split one row into pieces. */
private fun inRows(lines: List<TextLine>): List<TextLine> {
    val rows = mutableListOf<MutableList<TextLine>>()
    for (line in lines.sortedBy { it.box.centerY }) {
        val row = rows.lastOrNull()
        val sameRow = row != null && row.none { min(it.box.right, line.box.right) - max(it.box.left, line.box.left) > line.thickness / 2 } &&
            line.box.centerY - row.first().box.centerY < line.thickness * 0.5
        if (sameRow) row.add(line) else rows.add(mutableListOf(line))
    }
    return rows.flatMap { row -> row.sortedBy { it.box.left } }
}

private val HYPHEN_BREAK = Regex("(\\p{L})-\\s+(?=\\p{L})")
private val SENTENCE_START = Regex("(^|[.!?…]\\s+|[\"“¿¡]\\s*)(\\p{Ll})")
private val LONE_I = Regex("\\bi\\b")

data class BalloonText(val text: String, val wasCapitals: Boolean)

/** Comics are lettered in capitals, which translators read badly, so they become normal sentences. */
fun readBalloon(balloon: Balloon, language: Language): BalloonText {
    val lines = balloon.lines.map { it.text.replace('\n', ' ').trim() }
    if (language.joinsWithoutSpaces) return BalloonText(lines.joinToString("").replace(" ", ""), false)

    val joined = lines.joinToString(" ").replace(HYPHEN_BREAK, "$1").replace(Regex("\\s+"), " ").trim(' ', '|', '_')
    val letters = joined.filter(Char::isLetter)
    val capitals = letters.length >= 2 && letters.count(Char::isUpperCase) >= letters.length * 0.75
    if (!capitals) return BalloonText(joined, false)

    val locale = java.util.Locale.forLanguageTag(language.code)
    var text = joined.lowercase(locale)
        .replace(SENTENCE_START) { it.groupValues[1] + it.groupValues[2].uppercase(locale) }
    if (language == Language.English) text = text.replace(LONE_I, "I")
    return BalloonText(text, true)
}

private val SIGNATURE = Regex("^\\W{0,2}@|https?:|www\\.|\\.(com|net|org|ink|online|site|xyz|info|club|io|cc)\\b", RegexOption.IGNORE_CASE)

/** Leaves out signatures, site names and specks that were mistaken for letters. */
fun isWorthTranslating(text: String, language: Language): Boolean {
    if (SIGNATURE.containsMatchIn(text)) return false
    val letters = when (language) {
        Language.Japanese, Language.Chinese -> text.count { Character.isIdeographic(it.code) || it in '\u3041'..'\u30fa' }
        else -> text.count(Char::isLetter)
    }
    return letters >= 2 || (letters == 1 && language.joinsWithoutSpaces) || text.trimEnd('.', '…', '!', '?', '-') == "I"
}
