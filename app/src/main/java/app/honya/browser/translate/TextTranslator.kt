package app.honya.browser.translate

/** A translation engine. */
interface TextTranslator {
    val choice: TranslatorChoice

    /** False while the engine cannot work, for example because the phone is too hot. */
    val isAvailable: Boolean get() = true

    /** Cuts a paragraph into the pieces this engine translates best. */
    fun split(text: String, from: Language): List<String> = splitSentences(text, from)

    suspend fun translate(text: String, from: Language, to: Language): String

    /** A slow engine finishes the texts inside [block] before any others. */
    suspend fun <T> ahead(block: suspend () -> T): T = block()
}
