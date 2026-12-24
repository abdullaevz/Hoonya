package app.honya.browser.comics

import app.honya.browser.translate.Detection
import app.honya.browser.translate.Language

/** What one picture says about the language of a comic. [letters] is how much text it had. */
data class LanguageSample(val detection: Detection, val letters: Int, val text: String = "") {
    /** A page without words is finished, and no reason to ask for the language. */
    val isWordless get() = letters < 3
}

/**
 * Finds the language of a comic from its first pictures. One picture can be wrong: a cover has few words
 * and often another language, and a site puts notices between the pages. So each picture has a vote as
 * large as its text, and the language is only [isSettled] when two pictures with enough text agree.
 */
class ComicLanguage {
    private val samples = LinkedHashMap<String, LanguageSample>()
    private var hasSkipped = false

    /** The best guess so far, good enough to translate with. */
    var current: Language? = null
        private set
    var isSettled = false
        private set

    /** Grows when pictures that were skipped or translated from a wrong language have to be done again. */
    var round = 0
        private set

    /** Words from pictures with too few of them to tell. Together they may be enough. */
    val scraps get() = if (current != null) "" else samples.values.filter { it.detection == Detection.Unknown }.joinToString("\n") { it.text }.takeLast(400)

    fun sampleOf(picture: String) = samples[picture]
    fun needsLook(picture: String) = !isSettled && picture !in samples

    /** True when [current] changed. */
    fun add(picture: String, sample: LanguageSample): Boolean {
        if (isSettled) return false
        samples[picture] = sample
        val votes = samples.values.mapNotNull { s -> (s.detection as? Detection.Found)?.let { it.language to minOf(s.letters, MOST) } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        val foreign = samples.values.filter { it.detection == Detection.Unsupported }.sumOf { minOf(it.letters, MOST) }
        val before = current
        val best = votes.maxByOrNull { it.value }
        // A comic in a language the app does not know is sometimes taken for one it knows.
        if (best != null && best.value * 3 >= foreign) {
            val held = votes[before] ?: 0
            if (before == null || best.key != before && best.value >= held * 1.5 + ENOUGH) current = best.key
        }
        val now = current
        if (now != null) {
            val agreeing = samples.values.count { it.detection == Detection.Found(now) && it.letters >= ENOUGH }
            val agreeingAtAll = samples.values.count { it.detection == Detection.Found(now) }
            isSettled = (agreeing >= 2 || agreeingAtAll >= 4) && votes.getValue(now) >= votes.values.sum() * 0.75
        }
        if (now != before && (before != null || hasSkipped)) {
            round++
            hasSkipped = false
        }
        if (now == null && !sample.isWordless) hasSkipped = true
        return now != before
    }

    private companion object {
        const val ENOUGH = 40
        const val MOST = 200
    }
}
