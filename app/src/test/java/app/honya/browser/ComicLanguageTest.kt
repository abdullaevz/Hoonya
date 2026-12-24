package app.honya.browser

import app.honya.browser.comics.ComicLanguage
import app.honya.browser.comics.LanguageSample
import app.honya.browser.translate.Detection
import app.honya.browser.translate.Detection.Unknown
import app.honya.browser.translate.Detection.Unsupported
import app.honya.browser.translate.Language.English
import app.honya.browser.translate.Language.Spanish
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicLanguageTest {
    private val language = ComicLanguage()
    private var next = 0
    private fun look(detection: Detection, letters: Int) = language.add("p${next++}", LanguageSample(detection, letters, "HUH"))
    private val english = Detection.Found(English)
    private val spanish = Detection.Found(Spanish)

    @Test fun anUnsupportedCoverDoesNotDecideForTheChapter() {
        look(Unsupported, 60)
        assertNull(language.current)
        assertTrue(language.needsLook("p1"))
        look(english, 150)
        assertEquals(English, language.current)
        // The cover was skipped, so the page has to ask for it again.
        assertEquals(1, language.round)
    }

    @Test fun nothingIsAskedAgainWhenTheFirstPictureTells() {
        look(english, 150)
        assertEquals(English, language.current)
        assertEquals(0, language.round)
    }

    @Test fun looksNoFurtherOnceItIsCertain() {
        look(english, 150)
        assertTrue(language.needsLook("p1"))
        look(english, 90)
        assertTrue(language.isSettled)
        assertFalse(language.needsLook("p2"))
        assertFalse(look(spanish, 200))
        assertEquals(English, language.current)
    }

    @Test fun oneLookAtEachPictureIsEnough() {
        look(Unknown, 8)
        assertFalse(language.needsLook("p0"))
    }

    @Test fun aSpanishCoverIsCorrectedByTheNextPages() {
        look(spanish, 30)
        assertEquals(Spanish, language.current)
        look(english, 150)
        assertEquals(English, language.current)
        assertEquals(1, language.round)
        look(english, 150)
        assertTrue(language.isSettled)
    }

    @Test fun theLanguageDoesNotJumpFromPictureToPicture() {
        look(english, 150)
        look(spanish, 120)
        look(english, 60)
        look(spanish, 50)
        assertEquals(English, language.current)
        assertEquals(0, language.round)
    }

    @Test fun aComicInAnotherLanguageIsNotTakenForAKnownOne() {
        repeat(4) { look(Unsupported, 150) }
        look(spanish, 20)
        assertNull(language.current)
    }

    @Test fun wordlessPicturesAreFinishedAndScrapsAreCollected() {
        assertTrue(LanguageSample(Unknown, 0).isWordless)
        assertFalse(LanguageSample(Unknown, 9).isWordless)
        look(Unknown, 0)
        look(english, 100)
        assertEquals(0, language.round)
        val other = ComicLanguage()
        other.add("a", LanguageSample(Unknown, 6, "NO WAY"))
        other.add("b", LanguageSample(Unknown, 5, "STOP!"))
        assertEquals("NO WAY\nSTOP!", other.scraps)
    }
}
