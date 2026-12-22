package app.honya.browser

import app.honya.browser.browser.shareOf
import app.honya.browser.engine.BatteryReading
import app.honya.browser.engine.Rest
import app.honya.browser.engine.restFor
import app.honya.browser.translate.Language
import app.honya.browser.translate.Language.English
import app.honya.browser.translate.Language.Japanese
import app.honya.browser.translate.TextTranslator
import app.honya.browser.translate.TranslatorChoice
import app.honya.browser.translate.Translators
import app.honya.browser.translate.splitIntoPassages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ProgressTest {
    private class Fake(override val choice: TranslatorChoice, override var isAvailable: Boolean = true) : TextTranslator {
        override suspend fun translate(text: String, from: Language, to: Language) = text
    }

    private fun battery(percent: Int = 80, temperature: Float = 30f, plugged: Boolean = false) =
        BatteryReading(percent, temperature, null, plugged)

    @Test fun onlyAFinishedPageFillsTheLine() {
        assertEquals(0.5f, shareOf(10.0, 20.0))
        assertEquals(0.98f, shareOf(9999.0, 10000.0))
        assertEquals(1f, shareOf(20.0, 20.0))
    }

    @Test fun aPageCannotReportNonsense() {
        assertNull(shareOf(0.0, 0.0))
        assertNull(shareOf(Double.NaN, 5.0))
        assertEquals(0f, shareOf(-3.0, 5.0))
        assertEquals(1f, shareOf(9.0, 5.0))
    }

    @Test fun mlKitIsTheDefaultAndStandsInForARestingModel() {
        val mlKit = Fake(TranslatorChoice.MlKit)
        val hy = Fake(TranslatorChoice.HyMt3)
        val translators = Translators(mlKit, hy)
        assertSame(mlKit, translators.pick())
        translators.choice = TranslatorChoice.HyMt3
        assertSame(hy, translators.pick())
        hy.isAvailable = false
        assertSame(mlKit, translators.pick())
    }

    @Test fun restsWhenHotAndReturnsOnlyAfterCoolingDown() {
        assertNull(restFor(null, battery(temperature = 43f), 0))
        assertEquals(Rest.Hot, restFor(null, battery(temperature = 45f), 0))
        assertEquals(Rest.Hot, restFor(Rest.Hot, battery(temperature = 43f), 0))
        assertNull(restFor(Rest.Hot, battery(temperature = 41f), 1))
        assertEquals(Rest.Hot, restFor(null, battery(plugged = true), 3))
    }

    @Test fun restsOnALowBatteryUnlessPluggedIn() {
        assertEquals(Rest.LowBattery, restFor(null, battery(percent = 15), 0))
        assertEquals(Rest.LowBattery, restFor(Rest.LowBattery, battery(percent = 18), 0))
        assertNull(restFor(null, battery(percent = 18), 0))
        assertNull(restFor(Rest.LowBattery, battery(percent = 10, plugged = true), 0))
        assertEquals(Rest.Broken, restFor(Rest.Broken, battery(), 0))
    }

    @Test fun keepsNeighbouringSentencesTogether() {
        assertEquals(listOf("One day. Then two?", "Three."), splitIntoPassages("One day. Then two? Three.", English, 18))
        assertEquals(listOf("本を読む。楽しい！"), splitIntoPassages("本を読む。楽しい！", Japanese, 500))
    }
}
