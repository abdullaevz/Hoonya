package app.honya.browser.ui

import app.honya.browser.browser.ComicTrouble
import app.honya.browser.browser.PageStatus
import app.honya.browser.engine.Rest
import app.honya.browser.gemini.GeminiProblem
import app.honya.browser.gemini.ModelSwitch
import app.honya.browser.translate.Language
import app.honya.browser.translate.PackState

/** What the card under the address bar says. [packs] are the language packs it offers to download. */
sealed interface Note {
    val packs: List<Language> get() = emptyList()

    data object OldWebView : Note
    data class PacksNeedWifi(override val packs: List<Language>) : Note
    data class PacksFailed(override val packs: List<Language>) : Note
    data class NeedsPacks(override val packs: List<Language>) : Note

    /** Without [packs] ML Kit stands in. With them nobody translates until they are downloaded. */
    data class GeminiFails(val problem: GeminiProblem, override val packs: List<Language>) : Note
    data class HyRests(val rest: Rest, override val packs: List<Language>) : Note
    data class NoComic(val trouble: ComicTrouble) : Note
    data class SameLanguage(val language: Language) : Note
    data object UnknownLanguage : Note

    /** Only for information, so everything else goes first. */
    data class OtherModel(val switch: ModelSwitch) : Note
}

/** Picks the most important message. There is only ever one. */
fun noteOf(
    canTranslate: Boolean,
    status: PageStatus,
    trouble: ComicTrouble?,
    rest: Rest?,
    problem: GeminiProblem?,
    switch: ModelSwitch?,
    packs: Map<Language, PackState>,
): Note? {
    val translating = status as? PageStatus.Translating
    val isStopped = translating != null && (problem != null || rest != null)
    val lacking = (status as? PageStatus.NeedsPacks)?.languages ?: translating?.lacksForMlKit?.takeIf { isStopped }.orEmpty()
    val states = lacking.map { packs[it] }
    val failing = when {
        translating == null -> null
        problem != null -> Note.GeminiFails(problem, lacking)
        rest != null -> Note.HyRests(rest, lacking)
        else -> null
    }
    return when {
        !canTranslate -> Note.OldWebView
        PackState.NeedsWifi in states -> Note.PacksNeedWifi(lacking)
        PackState.Failed in states -> Note.PacksFailed(lacking)
        failing != null && lacking.isNotEmpty() -> failing
        lacking.isNotEmpty() -> Note.NeedsPacks(lacking)
        trouble != null -> Note.NoComic(trouble)
        status is PageStatus.SameLanguage -> Note.SameLanguage(status.language)
        status == PageStatus.Unsupported -> Note.UnknownLanguage
        failing != null -> failing
        translating != null && switch != null -> Note.OtherModel(switch)
        else -> null
    }
}
