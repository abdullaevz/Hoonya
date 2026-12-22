package app.honya.browser.translate

import android.util.LruCache
import kotlinx.coroutines.CancellationException

/** Translates paragraphs sentence by sentence and remembers results until the app closes. */
class PageTranslator(private val engine: TextTranslator) {
    private data class Key(val from: Language, val to: Language, val sentence: String)

    private val cache = LruCache<Key, String>(6000)

    /** Returns null for a paragraph that could not be translated, so the page keeps the original. */
    suspend fun translate(paragraph: String, from: Language, to: Language): String? = try {
        splitSentences(paragraph, from)
            .map { sentence ->
                val key = Key(from, to, sentence)
                cache.get(key) ?: engine.translate(sentence, from, to).also { cache.put(key, it) }
            }
            .joinToString(if (to.joinsWithoutSpaces) "" else " ")
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
