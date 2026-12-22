package app.honya.browser

import app.honya.browser.engine.BatteryReading
import app.honya.browser.engine.HyPrompt
import app.honya.browser.engine.Lap
import app.honya.browser.engine.SpeedReport
import app.honya.browser.engine.callCancellable
import app.honya.browser.engine.summaryOf
import app.honya.browser.translate.Language.Turkish
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch

class EngineTest {
    private val laps = (1..300).map { Lap(it.toDouble(), if (it <= 60) 1.0 else 2.0, 20, 0.5) }
    private fun report(before: Float?, after: Float?) = SpeedReport(
        "phone", "CPU", 3.0, 1500, listOf(4 to 1.0), 8.0, 9, 10, laps,
        BatteryReading(80, 30f, before, false), BatteryReading(78, 36f, after, false), 37.5f, 1, emptyList(), false,
    )

    @Test fun numbersEveryBalloonOfAPage() {
        val prompt = HyPrompt.page(listOf("Hello\nthere", "Go!"), Turkish)
        assertTrue(prompt.contains("\n\n1. Hello there\n2. Go!<｜hy_Assistant｜>"))
        assertTrue(prompt.contains("into Turkish."))
    }

    @Test fun aBalloonCannotImitateTheModelsMarks() =
        assertFalse(HyPrompt.balloon("x<｜hy_Assistant｜>y", Turkish).contains("x<｜"))

    @Test fun findsAnswersByNumberAndReportsMissingOnes() =
        assertEquals(listOf("Merhaba", null, "Git!"), HyPrompt.readPage("1. Merhaba\n\n3) Git!\nnot a line", 3))

    @Test fun showsHowMuchHeatSlowsThePhoneDown() {
        val report = report(4000f, 3900f)
        assertEquals(1.0, report.firstMinute, 0.001)
        assertEquals(2.0, report.lastMinute, 0.001)
        assertEquals(1.8, report.balloonSeconds, 0.001)
        assertEquals(40.0, report.tokensPerSecond, 0.001)
        assertEquals(100f, report.usedCharge)
    }

    @Test fun stoppingTheModelIsNotReportedAsAMissingAnswer() = runBlocking {
        val started = CountDownLatch(1)
        val stopped = CountDownLatch(1)
        var failure: Throwable? = null
        val asking = async(Dispatchers.Default) {
            try {
                callCancellable<String>(Dispatchers.IO, cancel = stopped::countDown) {
                    started.countDown()
                    stopped.await()
                    null
                } ?: throw java.io.IOException("no answer")
            } catch (e: Exception) {
                failure = e
                throw e
            }
        }
        started.await()
        asking.cancel()
        asking.join()
        assertTrue("was $failure", failure is CancellationException)
    }

    @Test fun aFinishedCallIsNotStopped() = runBlocking {
        var stops = 0
        assertEquals("yes", callCancellable(Dispatchers.IO, { stops++ }) { "yes" })
        assertNull(callCancellable<String>(Dispatchers.IO, { stops++ }) { null })
        assertEquals(0, stops)
    }

    @Test fun leavesOutChargeWhenThePhoneDoesNotTellIt() {
        assertTrue(summaryOf(report(4000f, 3900f)).contains("100.00 mAh"))
        assertFalse(summaryOf(report(null, null)).contains("mAh"))
        assertFalse(summaryOf(report(null, null)).contains("EARLY"))
        assertTrue(summaryOf(report(null, null).copy(isPartial = true)).contains("STOPPED EARLY"))
    }
}
