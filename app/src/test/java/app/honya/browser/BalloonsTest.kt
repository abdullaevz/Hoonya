package app.honya.browser

import app.honya.browser.comics.Balloon
import app.honya.browser.comics.Box
import app.honya.browser.comics.TextLine
import app.honya.browser.comics.groupIntoBalloons
import app.honya.browser.comics.isWorthTranslating
import app.honya.browser.comics.readBalloon
import app.honya.browser.translate.Language.English
import app.honya.browser.translate.Language.Japanese
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BalloonsTest {
    private fun line(text: String, left: Int, top: Int, right: Int, bottom: Int) = TextLine(text, Box(left, top, right, bottom))
    private fun textOf(text: String) = readBalloon(Balloon(listOf(line(text, 0, 0, 200, 30))), English).text

    @Test fun joinsStackedLinesAndSeparatesBalloons() {
        val balloons = groupIntoBalloons(
            listOf(
                line("THERE'S", 605, 342, 746, 372), line("SOMEONE", 608, 376, 740, 406),
                line("RECORD", 800, 342, 930, 372), line("SHOP", 820, 376, 910, 406),
                line("CUTE", 120, 1667, 200, 1697),
            ),
            English,
        )
        assertEquals(listOf("There's someone", "Record shop", "Cute"), balloons.map { readBalloon(it, English).text })
    }

    @Test fun anOutlineBetweenLinesKeepsThemApart() {
        val lines = listOf(line("ONE", 0, 0, 100, 30), line("TWO", 0, 45, 100, 75))
        assertEquals(1, groupIntoBalloons(lines, English).size)
        assertEquals(2, groupIntoBalloons(lines, English) { _, _ -> true }.size)
    }

    @Test fun readsColumnsFromTheRightAndSkipsReadings() {
        val balloon = groupIntoBalloons(
            listOf(
                line("忘れるなんて", 381, 95, 420, 293), line("わす", 421, 96, 434, 124),
                line("約束を", 438, 95, 469, 192), line("やくそく", 471, 97, 484, 158),
            ),
            Japanese,
        ).single()
        assertEquals("約束を忘れるなんて", readBalloon(balloon, Japanese).text)
        assertEquals(2, balloon.notes.size)
    }

    @Test fun turnsCapitalsIntoSentences() {
        assertEquals("I need to clear up the misunderstanding. I'm late!", textOf("I NEED TO CLEAR UP THE MISUNDERSTAND- ING. I'M LATE!"))
        assertEquals("Carrot! You're so cute", textOf("Carrot! You're so cute"))
        assertTrue(readBalloon(Balloon(listOf(line("WHAT?!", 0, 0, 99, 30))), English).wasCapitals)
    }

    @Test fun skipsSignaturesAndSpecks() {
        assertFalse(isWorthTranslating("@agu-knzm", English))
        assertFalse(isWorthTranslating("read at mangasite.com", English))
        assertFalse(isWorthTranslating("2.", English))
        assertTrue(isWorthTranslating("I...", English))
        assertTrue(isWorthTranslating("本", Japanese))
    }
}
