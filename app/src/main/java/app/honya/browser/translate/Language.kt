package app.honya.browser.translate

/** The languages Honya reads and writes. Names are shown in the language itself. */
enum class Language(val code: String, val nativeName: String) {
    Turkish("tr", "Türkçe"),
    English("en", "English"),
    Spanish("es", "Español"),
    Japanese("ja", "日本語"),
    Chinese("zh", "中文");

    /** ML Kit translates through English and ships that model with the app. */
    val isBuiltIn get() = this == English

    val joinsWithoutSpaces get() = this == Japanese || this == Chinese

    companion object {
        /** Accepts BCP 47 tags such as "zh-Hant-TW". */
        fun fromTag(tag: String?): Language? {
            val primary = tag?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_') ?: return null
            return entries.firstOrNull { it.code == primary }
        }
    }
}

/** The two choices on the settings screen. A null [source] means "detect from the page". */
data class Direction(val source: Language?, val target: Language) {

    fun withSource(new: Language?) =
        if (new == target) Direction(new, source ?: fallbackFor(target)) else copy(source = new)

    fun withTarget(new: Language) =
        if (new == source) Direction(target, new) else copy(target = new)

    fun swapped() = if (source == null) this else Direction(target, source)

    private fun fallbackFor(taken: Language) =
        if (taken == Language.English) Language.Turkish else Language.English
}
