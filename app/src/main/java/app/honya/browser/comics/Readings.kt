package app.honya.browser.comics

import kotlin.math.max
import kotlin.math.min

/**
 * Merges what the two readers found, so that no word is lost that one of them read. Text seen by only
 * one of them is kept. Where both read the same place, PP-OCRv6 is right more often, so ML Kit is
 * preferred only when PP-OCRv6 is unsure and ML Kit is not. The words the preferred one left out are
 * taken from the other. The limits come from a comparison on 30 comic pages.
 */
fun combineReadings(mlKit: List<TextLine>, paddle: List<TextLine>): List<TextLine> {
    val first = splitAtGaps(mlKit, paddle)
    val second = splitAtGaps(paddle, mlKit)
    val lines = first + second
    val parent = IntArray(lines.size) { it }
    fun root(i: Int): Int = if (parent[i] == i) i else root(parent[i]).also { parent[i] = it }
    for (i in first.indices) for (j in first.size until lines.size) {
        if (sharesPlace(lines[i].box, lines[j].box)) parent[root(j)] = root(i)
    }
    return lines.indices.groupBy(::root).values.flatMap { members ->
        val (a, b) = members.partition { it < first.size }.let { (a, b) -> a.map(lines::get) to b.map(lines::get) }
        when {
            b.isEmpty() -> a
            // Below the limit there were only specks and strokes in the comparison, and not one word.
            a.isEmpty() -> b.filter { it.confidence >= LONE_LIMIT }
            certainty(b) < PADDLE_UNSURE && certainty(a) > ML_KIT_SURE -> complete(a, b, first - a.toSet())
            else -> complete(repairU(b, a), a, second - b.toSet())
        }
    }
}

/** Two balloons side by side can be read as one line. If the other reader saw a wide gap there, the line is cut at it. */
private fun splitAtGaps(lines: List<TextLine>, others: List<TextLine>) = lines.flatMap { line ->
    val pieces = others.filter { other ->
        sharesPlace(line.box, other.box) && min(line.box.bottom, other.box.bottom) - max(line.box.top, other.box.top) > other.box.height * 0.5
    }.sortedBy { it.box.left }
    val gaps = pieces.zipWithNext().filter { (a, b) -> b.box.left - a.box.right > line.box.height * WIDE_GAP }
    val words = line.text.split(' ')
    if (gaps.isEmpty() || line.isVertical || words.size < 2) return@flatMap listOf(line)

    val result = mutableListOf<TextLine>()
    var from = 0
    var left = line.box.left
    fun cut(to: Int, right: Int) {
        if (to > from) result += line.copy(text = words.subList(from, to).joinToString(" "), box = line.box.copy(left = left, right = right))
        from = max(from, to)
    }
    for ((a, b) in gaps) {
        // The letters are about equally wide, so the place of the gap tells between which words it lies.
        val at = ((a.box.right + b.box.left) / 2.0 - line.box.left) / line.box.width * line.text.length
        var passed = 0
        val to = (1 until words.size).minBy { i -> passed += words[i - 1].length + 1; kotlin.math.abs(passed - at) }
        cut(to, a.box.right)
        left = b.box.left
    }
    cut(words.size, line.box.right)
    result
}

/** The preferred reading, or the other one when it holds the same words and more. [near] are other lines of the preferred reader. */
private fun complete(chosen: List<TextLine>, other: List<TextLine>, near: List<TextLine>): List<TextLine> {
    if (lettersOf(other) < lettersOf(chosen) + 2 || certainty(other) < LEAST_SURE) return chosen
    val known = wordsOf(chosen).toMutableList()
    val isSure = certainty(chosen) >= SURE_ENOUGH
    val offered = wordsOf(other)
    // A different word at the same place is a misreading by one of them, and nothing that is missing.
    if (isSure && known.any { word -> offered.none { isAlike(it, word) } }) return chosen

    val area = other.map { it.box }.reduce(Box::union)
    val beside = near.filter { it.confidence >= LONE_LIMIT && area.clip(it.box).let { s -> s.width > 0 && s.height > 0 && s.width * s.height > it.box.width * it.box.height * 0.3 } }
        .let(::wordsOf)
    var isMissing = false
    val lines = other.map { line ->
        line.copy(text = line.text.split(' ').joinToString(" ") { word ->
            val same = known.filter { isAlike(it, word) }.maxByOrNull { alike(it, word) }
            when {
                same != null -> { known -= same; if (isSure) same else word }
                else -> {
                    if (word.count(Char::isLetter) >= 2 && beside.none { isAlike(it, word) }) isMissing = true
                    word
                }
            }
        })
    }
    return if (isMissing) lines else chosen
}

/**
 * In comic lettering PP-OCRv6 often takes a U for LI, UI or L: BLIT, HUINTERS, ENOLGH. ML Kit seldom does.
 * If a word turns into the one ML Kit read by undoing just that, ML Kit was right.
 */
private fun repairU(paddle: List<TextLine>, mlKit: List<TextLine>): List<TextLine> {
    val known = wordsOf(mlKit).associateBy(::bare)
    return paddle.map { line ->
        line.copy(text = line.text.split(' ').joinToString(" ") { word ->
            val letters = bare(word)
            if (letters.length < 2 || letters in known || REAL_UI.containsMatchIn(letters)) word
            else known.entries.firstOrNull { (right, _) -> 'U' in right && turnsInto(letters, right) }?.value ?: word
        })
    }
}

private fun turnsInto(read: String, right: String, i: Int = 0, j: Int = 0): Boolean {
    if (i == read.length || j == right.length) return i == read.length && j == right.length
    if (read[i] == right[j] && turnsInto(read, right, i + 1, j + 1)) return true
    if (right[j] != 'U') return false
    return (read.startsWith("LI", i) || read.startsWith("UI", i)) && turnsInto(read, right, i + 2, j + 1) ||
        read[i] == 'L' && turnsInto(read, right, i + 1, j + 1)
}

/** Whether a second look at a balloon may replace the first: it must be surer and must not have lost a word. */
fun isBetterReading(again: List<TextLine>, before: List<TextLine>): Boolean {
    if (again.isEmpty() || lettersOf(again) < lettersOf(before)) return false
    if (again.map { it.confidence }.average() <= before.map { it.confidence }.average()) return false
    val left = wordsOf(again).toMutableList()
    return wordsOf(before).filter { word -> word.count(Char::isLetter) >= 2 }.all { word ->
        val same = left.filter { isAlike(it, word) }.maxByOrNull { alike(it, word) }
        if (same != null) left -= same
        same != null
    }
}

private fun wordsOf(lines: List<TextLine>) = lines.flatMap { it.text.split(' ', '\n') }.filter { bare(it).isNotEmpty() }
private fun lettersOf(lines: List<TextLine>) = lines.sumOf { line -> line.text.count(Char::isLetterOrDigit) }
private fun bare(word: String) = word.filter(Char::isLetterOrDigit).uppercase()

private fun isAlike(a: String, b: String) = alike(a, b) >= 0.6

/** The share of letters two words have in common in the same order, 1 for the same word. */
private fun alike(first: String, second: String): Double {
    val a = bare(first)
    val b = bare(second)
    if (a.isEmpty() || b.isEmpty()) return 0.0
    var row = IntArray(b.length + 1)
    for (letter in a) {
        val next = IntArray(b.length + 1)
        for (j in b.indices) next[j + 1] = if (letter == b[j]) row[j] + 1 else max(row[j + 1], next[j])
        row = next
    }
    return 2.0 * row.last() / (a.length + b.length)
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

/** Words such as BUILD, QUIET, SUIT, FRUIT and CUIDADO really have a UI. */
private val REAL_UI = Regex("QUI|BUIL|GUI|SUI[TC]|RUI|JUI|LUID|TUI|CUI|HUI[RD]")
private const val PADDLE_UNSURE = 0.9
private const val ML_KIT_SURE = 0.6
private const val LONE_LIMIT = 0.6f
private const val LEAST_SURE = 0.5
private const val SURE_ENOUGH = 0.7
private const val WIDE_GAP = 2.0
