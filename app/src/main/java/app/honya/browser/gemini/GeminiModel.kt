package app.honya.browser.gemini

/**
 * The Gemini models the reader can choose from. [Standard] is Honya's own mix. [patience] is how many
 * milliseconds a model has for its first balloon before another one is asked as well.
 */
enum class GeminiModel(val id: String?, val title: String, val thinking: String = "minimal", val patience: Long = 1500) {
    Standard(null, "Hoonya"),
    FlashLite31("gemini-3.1-flash-lite", "Gemini 3.1 Flash-Lite"),
    FlashLite35("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", patience = 3000),
    Helium("gemini-helium", "Gemini Helium", patience = 4000),
    Helium4("gemini-4-helium", "Gemini 4 Helium", patience = 4000),
    Hydrogen4("gemini-4-hydrogen", "Gemini 4 Hydrogen", thinking = "low", patience = 5000),
    Flash35("gemini-3.5-flash", "Gemini 3.5 Flash", patience = 10_000),
    Flash36("gemini-3.6-flash", "Gemini 3.6 Flash", patience = 10_000),
    ;

    /** The chosen model first, then the ones that step in for it. */
    val order: List<GeminiModel> get() = (listOf(this) + STANDARD).filter { it != Standard }.distinct()

    companion object {
        /** From the measurements in PLAN.md: fast ones first, and never only one, because each is slow at times. */
        private val STANDARD = listOf(FlashLite31, FlashLite35, Helium)
    }
}
