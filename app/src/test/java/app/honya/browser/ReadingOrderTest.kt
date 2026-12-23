package app.honya.browser

import app.honya.browser.comics.Box
import app.honya.browser.comics.Brightness
import app.honya.browser.comics.ReadingDirection
import app.honya.browser.comics.isRightToLeft
import app.honya.browser.comics.panelsOf
import app.honya.browser.comics.readingOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingOrderTest {
    private val page = Box(0, 0, 1000, 1000)

    private fun draw(vararg panels: Box): Brightness {
        val bright = BooleanArray(1_000_000) { true }
        for (p in panels) for (y in p.top until p.bottom) for (x in p.left until p.right) {
            if (x < p.left + 4 || x >= p.right - 4 || y < p.top + 4 || y >= p.bottom - 4) bright[y * 1000 + x] = false
        }
        return Brightness(1000, 1000, bright)
    }

    private val wide = Box(50, 50, 950, 400)
    private val left = Box(50, 430, 480, 950)
    private val right = Box(510, 430, 950, 950)

    @Test fun findsPanelsInReadingOrder() {
        assertEquals(listOf(wide, right, left), panelsOf(draw(wide, left, right), page, rightToLeft = true))
        assertEquals(listOf(wide, left, right), panelsOf(draw(wide, left, right), page, rightToLeft = false))
    }

    @Test fun finishesAPanelBeforeTheNextOne() {
        // The left panel's first balloon is higher than the right panel's second one.
        val balloons = listOf(Box(100, 450, 200, 500), Box(600, 800, 700, 900), Box(800, 440, 900, 520), Box(300, 600, 400, 700))
        assertEquals(listOf(2, 1, 0, 3), readingOrder(balloons, panelsOf(draw(wide, left, right), page, true), true))
        assertEquals(listOf(0, 3, 2, 1), readingOrder(balloons, panelsOf(draw(wide, left, right), page, false), false))
    }

    @Test fun ordersBalloonsWithoutPanels() =
        assertEquals(listOf(1, 0, 2), readingOrder(listOf(Box(0, 0, 100, 100), Box(300, 20, 400, 90), Box(0, 200, 90, 300)), emptyList(), true))

    @Test fun onlyStripsRunLeftToRightByThemselves() {
        assertTrue(ReadingDirection.Auto.isRightToLeft(isStrip = false))
        assertFalse(ReadingDirection.Auto.isRightToLeft(isStrip = true))
        assertTrue(ReadingDirection.RightToLeft.isRightToLeft(isStrip = true))
    }
}
