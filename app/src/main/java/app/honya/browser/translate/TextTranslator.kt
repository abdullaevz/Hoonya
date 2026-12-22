package app.honya.browser.translate

/** A translation engine. ML Kit is the only one in the app. */
interface TextTranslator {
    suspend fun translate(text: String, from: Language, to: Language): String
}
