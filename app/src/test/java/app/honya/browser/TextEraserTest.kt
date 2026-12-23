package app.honya.browser

import app.honya.browser.comics.Box
import app.honya.browser.comics.LetterLine
import app.honya.browser.comics.TextEraser
import app.honya.browser.comics.TextLine
import app.honya.browser.comics.isWorthTranslating
import app.honya.browser.translate.Language.English
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TextEraserTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val green = 0xFFB0FF00.toInt()

    /** Green with a dark shelf line every 20 pixels, and black letters with a white outline on it. */
    private fun shelves(withText: Boolean) = IntArray(200 * 120) { i ->
        val x = i % 200
        val y = i / 200
        fun letter(extra: Int) = (0 until 5).any { k -> x in 60 + k * 16 - extra..66 + k * 16 + extra && y in 50 - extra..69 + extra }
        when {
            withText && letter(0) -> black
            withText && letter(3) -> white
            y % 20 in 8..10 -> black
            else -> green
        }
    }

    @Test fun drawsTheShelvesOnUnderneathTheLetters() {
        val erased = TextEraser(shelves(true), 200, 120).erase(listOf(LetterLine(95f, 59.5f, 76f, 22f, 0f)), 22)
        assertEquals(black, erased.ink)
        assertEquals(white, erased.outline)
        val before = shelves(true)
        val clean = shelves(false)
        val after = IntArray(before.size) { if (erased.pixels[it] != 0) erased.pixels[it] else before[it] }
        val wrong = after.indices.count { after[it] != clean[it] }
        val letters = before.indices.count { before[it] != clean[it] }
        assertTrue("$wrong of $letters pixels differ", wrong < letters * 0.06)
        // The drawing beside the letters is not touched.
        assertEquals(0, erased.pixels[20 * 200 + 20])
    }

    @Test fun slantedLinesKnowTheirRealSize() {
        val line = TextLine("NIRVANA IS THE BEST", Box(0, 0, 208, 98), 1f, -20f)
        assertTrue("${line.shape.width}", abs(line.shape.width - 211) < 4)
        assertTrue("${line.shape.height}", abs(line.shape.height - 28) < 4)
        assertEquals(0f, TextLine("STRAIGHT", Box(0, 0, 100, 20), 1f, 2f).angle)
    }

    @Test fun leavesSiteNamesAlone() {
        assertFalse(isWorthTranslating("LikeManga.ink", English))
        assertTrue(isWorthTranslating("Give me the ink.", English))
    }
}
