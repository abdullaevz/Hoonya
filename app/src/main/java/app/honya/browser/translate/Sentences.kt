package app.honya.browser.translate

import java.text.BreakIterator
import java.util.Locale

/** Splits a paragraph so that each sentence is translated whole and cached on its own. */
fun splitSentences(text: String, language: Language): List<String> {
    val breaks = BreakIterator.getSentenceInstance(Locale.forLanguageTag(language.code))
    breaks.setText(text)
    val sentences = mutableListOf<String>()
    var start = breaks.first()
    var end = breaks.next()
    while (end != BreakIterator.DONE) {
        text.substring(start, end).trim().takeIf { it.isNotEmpty() }?.let(sentences::add)
        start = end
        end = breaks.next()
    }
    return sentences
}
