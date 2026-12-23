package app.honya.browser.translate

/** One balloon and its translation, which is null while it is still on its way. */
data class SceneLine(val text: String, val translation: String?)

/**
 * The balloons of one comic page in reading order. [place] counts the pages of the site from the top.
 * [isUrgent] tells whether the page is on the screen right now. [readIn] is how long reading it took, in milliseconds.
 */
class ScenePage(val balloons: List<String>, val place: Int, val to: Language, val isUrgent: () -> Boolean, val readIn: Long = 0)

/** An engine that translates all balloons of a page together, so each one is understood from the others. */
interface SceneTranslator {
    val choice: TranslatorChoice

    /** Changes when the same page would now be translated by another model. */
    val version: String

    /** How many pages are worth handing over at the same time. */
    val pagesAtOnce: Int

    /**
     * Calls [onLine] with the position and translation of each balloon as soon as it is there. Throws
     * when it has to give up. A null translation means that the text is part of the drawing and stays.
     * Balloons without a call by then were not translated.
     */
    suspend fun translate(page: ScenePage, onLine: suspend (Int, String?) -> Unit)

    /** Forgets the story so far, because the reader opened another page. */
    fun forget()
}
