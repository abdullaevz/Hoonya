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

/** Keeps neighbouring sentences together up to [limit] characters, for engines that use the context. */
fun splitIntoPassages(text: String, language: Language, limit: Int): List<String> {
    val gap = if (language.joinsWithoutSpaces) "" else " "
    val passages = mutableListOf<String>()
    for (sentence in splitSentences(text, language)) {
        val last = passages.lastOrNull()
        if (last != null && last.length + gap.length + sentence.length <= limit) passages[passages.lastIndex] = last + gap + sentence
        else passages += sentence
    }
    return passages
}
