package app.honya.browser.translate

/** The translation engines the reader can choose from, in the order the settings show them. */
enum class TranslatorChoice(val title: String, val needsPacks: Boolean) {
    MlKit("Google ML Kit", needsPacks = true),
    HyMt3("Hy-MT3", needsPacks = false),
}

/** Knows which engine the reader chose, and which one can work right now. */
class Translators(private val mlKit: TextTranslator, private val hy: TextTranslator) {
    @Volatile
    var choice = TranslatorChoice.MlKit

    /** ML Kit stands in while the chosen engine is resting. */
    fun pick(): TextTranslator = when (choice) {
        TranslatorChoice.MlKit -> mlKit
        TranslatorChoice.HyMt3 -> if (hy.isAvailable) hy else mlKit
    }
}
