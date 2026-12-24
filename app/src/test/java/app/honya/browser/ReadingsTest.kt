package app.honya.browser

import app.honya.browser.comics.Box
import app.honya.browser.comics.TextLine
import app.honya.browser.comics.combineReadings
import app.honya.browser.comics.isBetterReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingsTest {
    private fun line(text: String, left: Int, confidence: Float) = TextLine(text, Box(left, 0, left + 100, 30), confidence)
    private fun texts(mlKit: List<TextLine>, paddle: List<TextLine>) = combineReadings(mlKit, paddle).map { it.text }

    @Test fun keepsWhatOnlyOneReaderFound() =
        assertEquals(listOf("YES", "HUH?!"), texts(listOf(line("YES", 0, 0.4f)), listOf(line("HUH?!", 300, 0.9f))))

    @Test fun dropsLoneGuesses() = assertEquals(emptyList<String>(), texts(emptyList(), listOf(line("x7", 0, 0.55f))))

    @Test fun prefersPaddleOnTheSamePlace() =
        assertEquals(listOf("IS SHE"), texts(listOf(line("1S SHE", 0, 0.8f)), listOf(line("IS SHE", 4, 0.97f))))

    @Test fun usesMlKitWhenPaddleIsUnsure() {
        assertEquals(listOf("RIGHT"), texts(listOf(line("RIGHT", 0, 0.8f)), listOf(line("RIGHTI", 4, 0.7f))))
        assertEquals(listOf("RIGHTI"), texts(listOf(line("RlGH", 0, 0.5f)), listOf(line("RIGHTI", 4, 0.7f))))
    }

    @Test fun oneLongLineReplacesItsPieces() =
        assertEquals(
            listOf("WE CAN GO"),
            texts(
                listOf(TextLine("WE", Box(0, 0, 40, 30), 0.7f), TextLine("CAN GO", Box(50, 0, 150, 30), 0.7f)),
                listOf(TextLine("WE CAN GO", Box(0, 0, 150, 30), 0.98f)),
            ),
        )

    private fun at(text: String, left: Int, right: Int, confidence: Float, top: Int = 0, bottom: Int = 25) = TextLine(text, Box(left, top, right, bottom), confidence)

    // The readings below are real ones, from pages the readers disagreed on.

    @Test fun takesTheWordTheSurerReaderLeftOut() {
        assertEquals(listOf("BE THE"), texts(listOf(at("BE THE", 537, 600, 0.78f)), listOf(at("THE", 559, 607, 1f))))
        assertEquals(listOf("END OF"), texts(listOf(at("END OF", 536, 600, 0.71f)), listOf(at("OF", 572, 607, 1f))))
    }

    @Test fun undoesAMisreadU() {
        assertEquals(listOf("THE HUNTERS"), texts(listOf(line("THE HUNTERS", 0, 0.79f)), listOf(line("THE HUINTERS", 4, 0.96f))))
        assertEquals(listOf("ENOUGH FOR"), texts(listOf(line("ENOUGH FOR", 0, 0.64f)), listOf(line("ENOLGH FOR", 4, 0.97f))))
        assertEquals(listOf(".BUT YOu"), texts(listOf(at(".BUT YOu", 54, 137, 0.59f)), listOf(at("...BLIT", 49, 107, 0.92f))))
        // ML Kit drops thin letters, so its BULD proves nothing.
        assertEquals(listOf("BUILD"), texts(listOf(line("BULD", 0, 0.7f)), listOf(line("BUILD", 4, 0.99f))))
    }

    @Test fun aDifferentReadingIsNoMissingWord() =
        assertEquals(listOf("I'LL GO"), texts(listOf(line("TIWE G0ES", 0, 0.7f)), listOf(line("I'LL GO", 4, 0.99f))))

    @Test fun aWordInItsOwnLineIsNotWrittenTwice() =
        assertEquals(
            listOf("SLASHED", "HE"),
            texts(listOf(at("HE SLASHED", 93, 185, 0.74f)), listOf(at("SLASHED", 115, 189, 1f), at("HE", 86, 129, 0.66f, -5, 44))),
        )

    @Test fun oneLineOverTwoBalloonsIsCutAtTheGap() {
        val lines = combineReadings(listOf(at("WELL OK", 0, 60, 0.7f), at("COME ON", 200, 260, 0.7f)), listOf(at("WELL, OK COME ON!", 0, 260, 0.98f)))
        assertEquals(listOf("WELL, OK", "COME ON!"), lines.map { it.text })
        assertEquals(listOf(0 to 60, 200 to 260), lines.map { it.box.left to it.box.right })
        // The balloon the other reader missed stays too.
        assertEquals(listOf("LOSE MANY WARMTH"), texts(listOf(at("LOSE MANY WARMTH", 223, 404, 0.75f)), listOf(at("WARMTH", 335, 409, 1f))))
    }

    @Test fun aSecondLookMayNotLoseWords() {
        val before = listOf(line("DON'T GO", 0, 0.7f), line("THERE", 0, 0.7f))
        assertFalse(isBetterReading(listOf(line("DON'T GO", 0, 0.99f)), before))
        assertFalse(isBetterReading(listOf(line("DON'T GO THERE", 0, 0.5f)), before))
        assertFalse(isBetterReading(emptyList(), before))
        assertTrue(isBetterReading(listOf(line("DON'T GO THERE!", 0, 0.9f)), before))
    }
}
