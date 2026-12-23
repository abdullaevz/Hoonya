package app.honya.browser.translate

/**
 * The translation engines the reader can choose from, in the order the settings show them.
 * [needsPacks] is about comics, [pagesNeedPacks] about the text of web pages.
 */
enum class TranslatorChoice(val title: String, val needsPacks: Boolean, val pagesNeedPacks: Boolean = needsPacks) {
    MlKit("Google ML Kit", needsPacks = true),
    HyMt3("Hy-MT3", needsPacks = false),

    /** Only translates comics. The text around them would use up its free requests. */
    Gemini("Google Gemini", needsPacks = false, pagesNeedPacks = true),
}

/** Knows which engine the reader chose, and which one can work right now. */
class Translators(private val mlKit: TextTranslator, private val hy: TextTranslator, private val gemini: SceneTranslator? = null) {
    @Volatile
    var choice = TranslatorChoice.MlKit

    /** ML Kit stands in while the chosen engine is resting. */
    fun pick(): TextTranslator = when (choice) {
        TranslatorChoice.MlKit, TranslatorChoice.Gemini -> mlKit
        TranslatorChoice.HyMt3 -> if (hy.isAvailable) hy else mlKit
    }

    /** The engine for whole comic pages, if the reader chose one. */
    fun pickForScenes(): SceneTranslator? = gemini?.takeIf { choice == it.choice }
}
