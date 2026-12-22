package app.honya.browser.translate

import android.util.LruCache
import kotlinx.coroutines.CancellationException

/** Translates paragraphs with the engine in use and remembers results until the app closes. */
class PageTranslator(private val pick: () -> TextTranslator) {
    private data class Key(val engine: TranslatorChoice, val from: Language, val to: Language, val text: String)

    private val cache = LruCache<Key, String>(6000)

    /** The engine that would translate the next text. */
    val engine get() = pick().choice

    /** Returns null for a paragraph that could not be translated, so the page keeps the original. */
    suspend fun translate(paragraph: String, from: Language, to: Language): String? {
        val first = pick()
        return translateWith(first, paragraph, from, to)
            // The engine may have stopped working just now, and then another one stands in.
            ?: pick().takeIf { it !== first }?.let { translateWith(it, paragraph, from, to) }
    }

    /** Comics go before the text around them. */
    suspend fun <T> ahead(block: suspend () -> T): T = pick().ahead(block)

    private suspend fun translateWith(engine: TextTranslator, paragraph: String, from: Language, to: Language): String? = try {
        engine.split(paragraph, from)
            .map { text ->
                val key = Key(engine.choice, from, to, text)
                cache.get(key) ?: engine.translate(text, from, to).also { cache.put(key, it) }
            }
            .joinToString(if (to.joinsWithoutSpaces) "" else " ")
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
