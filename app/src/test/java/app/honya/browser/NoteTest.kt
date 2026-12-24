package app.honya.browser

import app.honya.browser.browser.BackTrail
import app.honya.browser.browser.ComicTrouble
import app.honya.browser.browser.PageStatus
import app.honya.browser.engine.Rest
import app.honya.browser.gemini.GeminiModel
import app.honya.browser.gemini.GeminiProblem
import app.honya.browser.gemini.LimitKind
import app.honya.browser.gemini.ModelSwitch
import app.honya.browser.translate.Language.English
import app.honya.browser.translate.Language.Turkish
import app.honya.browser.translate.PackState
import app.honya.browser.ui.Note
import app.honya.browser.ui.noteOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteTest {
    private val switch = ModelSwitch(GeminiModel.Helium, GeminiModel.FlashLite31, LimitKind.Day)
    private val withPack = PageStatus.Translating(English, Turkish)
    private val withoutPack = PageStatus.Translating(English, Turkish, listOf(Turkish))

    private fun note(
        status: PageStatus, problem: GeminiProblem? = null, rest: Rest? = null, trouble: ComicTrouble? = null,
        switch: ModelSwitch? = null, pack: PackState = PackState.Absent, canTranslate: Boolean = true,
    ) = noteOf(canTranslate, status, trouble, rest, problem, switch, mapOf(Turkish to pack))

    @Test fun mlKitIsOnlyPromisedWhenItCanWork() {
        assertEquals(Note.GeminiFails(GeminiProblem.DayLimit, emptyList()), note(withPack, GeminiProblem.DayLimit))
        assertEquals(Note.GeminiFails(GeminiProblem.DayLimit, listOf(Turkish)), note(withoutPack, GeminiProblem.DayLimit))
        assertEquals(Note.HyRests(Rest.Hot, emptyList()), note(withPack, rest = Rest.Hot))
        assertEquals(Note.HyRests(Rest.Hot, listOf(Turkish)), note(withoutPack, rest = Rest.Hot))
    }

    @Test fun noPackIsAskedForWhileTheEngineWorks() = assertNull(note(withoutPack))

    @Test fun aDownloadThatIsStuckIsSaidFirst() {
        assertEquals(Note.PacksNeedWifi(listOf(Turkish)), note(withoutPack, GeminiProblem.Limit, pack = PackState.NeedsWifi))
        assertEquals(Note.PacksFailed(listOf(Turkish)), note(PageStatus.NeedsPacks(listOf(Turkish)), pack = PackState.Failed))
        assertEquals(Note.GeminiFails(GeminiProblem.Limit, listOf(Turkish)), note(withoutPack, GeminiProblem.Limit, pack = PackState.Downloading))
    }

    @Test fun everythingElseGoesBeforeInformation() {
        assertEquals(Note.OldWebView, note(withoutPack, GeminiProblem.Key, canTranslate = false))
        assertEquals(Note.NeedsPacks(listOf(Turkish)), note(PageStatus.NeedsPacks(listOf(Turkish)), switch = switch))
        assertEquals(Note.GeminiFails(GeminiProblem.Busy, listOf(Turkish)), note(withoutPack, GeminiProblem.Busy, trouble = ComicTrouble.NotLoaded, switch = switch))
        assertEquals(Note.NoComic(ComicTrouble.NotLoaded), note(withPack, GeminiProblem.Busy, trouble = ComicTrouble.NotLoaded, switch = switch))
        assertEquals(Note.GeminiFails(GeminiProblem.Offline, emptyList()), note(withPack, GeminiProblem.Offline, switch = switch))
        assertEquals(Note.OtherModel(switch), note(withPack, switch = switch))
        assertNull(note(PageStatus.Idle, GeminiProblem.Limit, switch = switch))
    }

    @Test fun theWayBackOutlivesTheWebView() {
        val trail = BackTrail()
        trail.onVisited(listOf("about:blank", "https://a.example/", "https://a.example/1", "https://a.example/2"))
        trail.onLost("https://a.example/2")
        assertEquals("https://a.example/1", trail.takeLast())
        // The page before stops as well.
        trail.onVisited(listOf("https://a.example/1"))
        trail.onLost("https://a.example/1")
        assertEquals("https://a.example/", trail.takeLast())
        assertNull(trail.takeLast())
    }

    @Test fun aSingleStoppedPageHasNothingBehindIt() {
        val trail = BackTrail()
        trail.onVisited(listOf("https://a.example/"))
        trail.onLost("https://a.example/")
        assertNull(trail.takeLast())
    }
}
