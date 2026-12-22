package app.honya.browser

import app.honya.browser.comics.Box
import app.honya.browser.comics.TextLine
import app.honya.browser.comics.combineReadings
import org.junit.Assert.assertEquals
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
}
