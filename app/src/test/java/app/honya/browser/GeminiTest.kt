package app.honya.browser

import app.honya.browser.gemini.AnswerReader
import app.honya.browser.gemini.GeminiModel
import app.honya.browser.gemini.GeminiProblem
import app.honya.browser.gemini.GeminiPrompt
import app.honya.browser.gemini.GeminiTranslator
import app.honya.browser.gemini.LimitKind
import app.honya.browser.gemini.ModelQuota
import app.honya.browser.gemini.ModelSwitch
import app.honya.browser.gemini.Reply
import app.honya.browser.translate.Language.Turkish
import app.honya.browser.translate.SceneLine
import app.honya.browser.translate.ScenePage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

class GeminiTest {
    private class Sent(val model: String, val scene: JSONObject) {
        val texts = scene.getJSONArray("balloons").let { list -> (0 until list.length()).map { list.getJSONObject(it).getString("text") } }
    }

    private val sent: MutableList<Sent> = Collections.synchronizedList(mutableListOf())

    private fun sceneOf(body: String) = JSONObject(
        JSONObject(body).getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"),
    )

    private fun piece(text: String) = JSONObject().put(
        "candidates", JSONArray().put(JSONObject().put("content", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text))))),
    ).toString()

    /** Answers every balloon with its text in capitals, one piece per balloon. */
    private fun answerAll(request: Sent, onPiece: (String) -> Unit): Reply {
        request.texts.forEachIndexed { i, text -> onPiece(piece("""${if (i == 0) "[" else ","}{"id":${i + 1},"tr":"${text.uppercase()}"}""")) }
        return Reply(200, "")
    }

    private fun gemini(act: suspend CoroutineScope.(Sent, (String) -> Unit) -> Reply?) = GeminiTranslator({ "key" }, groupWait = 150, stall = 200) { model, _, body, onPiece ->
        val request = Sent(model, sceneOf(body)).also(sent::add)
        kotlinx.coroutines.coroutineScope { act(request, onPiece) }
    }

    private suspend fun GeminiTranslator.page(place: Int, urgent: Boolean = false, vararg texts: String): Map<Int, String?> {
        val found = mutableMapOf<Int, String?>()
        translate(ScenePage(texts.toList(), place, Turkish, { urgent })) { i, text -> found[i] = text }
        return found
    }

    @Test fun sendsThePageTogetherWithTheBalloonsBeforeIt() {
        val request = JSONObject(GeminiPrompt.request(listOf("If you use \"wine\"...", "Yes"), listOf(SceneLine("However...", "Yine de..."), SceneLine("Hm", null)), Turkish, "minimal"))
        val scene = sceneOf(request.toString())
        assertEquals("Yine de...", scene.getJSONArray("previous").getJSONObject(0).getString("tr"))
        assertFalse(scene.getJSONArray("previous").getJSONObject(1).has("tr"))
        assertEquals("If you use \"wine\"...", scene.getJSONArray("balloons").getJSONObject(0).getString("text"))
        assertEquals(2, scene.getJSONArray("balloons").getJSONObject(1).getInt("id"))
        assertTrue(request.getJSONObject("systemInstruction").toString().contains("spoken Turkish"))
    }

    @Test fun readsBalloonsWhileTheAnswerIsStillBeingWritten() {
        val reader = AnswerReader()
        assertEquals(emptyList<Pair<Int, String?>>(), reader.add("""[{"id": 1, "tr": "Bir {par"""))
        assertEquals(listOf(1 to "Bir {parça} \"tırnak\""), reader.add("""ça} \"tırnak\""}, {"tr": "İki","""))
        assertEquals(listOf(2 to "İki"), reader.add(""" "id": 2}, {"id": 3, "tr": ""}]"""))
        assertEquals(listOf(4 to null), reader.add(""",{"id": 4, "skip": true, "tr": ""}"""))
    }

    @Test fun sendsTheFirstPagesAloneAndLaterOnesTogether() = runBlocking {
        val gemini = gemini { request, onPiece -> delay(60); answerAll(request, onPiece) }
        val answers = (0..4).map { place -> async(Dispatchers.Default) { delay(place * 5L); gemini.page(place, false, "a$place", "b$place") } }.awaitAll()
        answers.forEachIndexed { place, found -> assertEquals(mapOf(0 to "A$place", 1 to "B$place"), found) }
        assertEquals(listOf(2, 2, 6), sent.map { it.texts.size })
        assertEquals(listOf("a2", "b2", "a3", "b3", "a4", "b4"), sent[2].texts)
        assertEquals("a1", sent[2].scene.getJSONArray("previous").getJSONObject(0).getString("text"))
    }

    @Test fun aPageOnTheScreenDoesNotWaitForOthers() = runBlocking {
        val gemini = gemini { request, onPiece -> answerAll(request, onPiece) }
        repeat(2) { gemini.page(it, false, "x") }
        val started = System.nanoTime()
        gemini.page(9, true, "now")
        assertTrue((System.nanoTime() - started) / 1_000_000 < 140)
        assertEquals(listOf("now"), sent.last().texts)
    }

    @Test fun asksASecondModelWhenTheFirstIsSlowAndStaysWithTheWinner() = runBlocking {
        var stopped = false
        val gemini = gemini { request, onPiece ->
            if (request.model == GeminiModel.FlashLite31.id) try { awaitCancellation() } finally { stopped = true }
            answerAll(request, onPiece)
        }
        assertEquals(mapOf(0 to "YES", 1 to "NO"), gemini.page(0, true, "yes", "no"))
        assertEquals(listOf(GeminiModel.FlashLite31.id, GeminiModel.FlashLite35.id), sent.map { it.model })
        assertTrue(stopped)
        assertEquals(GeminiModel.FlashLite35, gemini.timing.value?.model)
    }

    @Test fun leavesAUsedUpModelAlone() = runBlocking {
        val gemini = gemini { request, onPiece ->
            if (request.model == GeminiModel.FlashLite31.id) Reply(429, """{"quotaId":"RequestsPerDayPerModel"}""") else answerAll(request, onPiece)
        }
        repeat(2) { gemini.page(it, true, "yes") }
        assertEquals(listOf(GeminiModel.FlashLite31.id, GeminiModel.FlashLite35.id, GeminiModel.FlashLite35.id), sent.map { it.model })
        assertNull(gemini.problem.value)
    }

    @Test fun startsWithTheModelTheReaderChose() = runBlocking {
        val gemini = gemini { request, onPiece -> answerAll(request, onPiece) }
        gemini.model = GeminiModel.Flash35
        gemini.page(0, true, "yes")
        assertEquals(listOf("gemini-3.5-flash"), sent.map { it.model })
        assertEquals(listOf(GeminiModel.FlashLite31, GeminiModel.FlashLite35, GeminiModel.Helium), GeminiModel.Standard.order)
    }

    @Test fun asksAnotherModelOnlyForWhatIsMissing() = runBlocking {
        val gemini = gemini { request, onPiece ->
            if (sent.size == 1) { onPiece(piece("""[{"id":1,"tr":"BİR"}]""")); Reply(200, "") } else answerAll(request, onPiece)
        }
        assertEquals(mapOf(0 to "BİR", 1 to "TWO"), gemini.page(0, true, "one", "two"))
        assertEquals(listOf("two"), sent[1].texts)
    }

    @Test fun handsOverTheRestWhenAModelStopsHalfway() = runBlocking {
        val gemini = gemini { request, onPiece ->
            if (sent.size == 1) { onPiece(piece("""[{"id":1,"tr":"BİR"}""")); awaitCancellation() }
            answerAll(request, onPiece)
        }
        assertEquals(mapOf(0 to "BİR", 1 to "TWO"), gemini.page(0, true, "one", "two"))
        assertEquals(listOf(GeminiModel.FlashLite31.id, GeminiModel.FlashLite35.id), sent.map { it.model })
    }

    @Test fun reportsARefusedKeyAndForgetsItWithANewOne() = runBlocking {
        val gemini = gemini { _, _ -> Reply(400, "API key not valid. Please pass a valid API key.") }
        assertTrue(runCatching { gemini.page(0, true, "yes") }.isFailure)
        assertEquals(GeminiProblem.Key, gemini.problem.value)
        gemini.reset()
        assertNull(gemini.problem.value)
    }

    @Test fun tellsAUsedUpDayFromAUsedUpMinute() = runBlocking {
        for ((body, problem) in listOf("RequestsPerDayPerModel" to GeminiProblem.DayLimit, """{"retryDelay": "45s"}""" to GeminiProblem.Limit)) {
            val gemini = gemini { _, _ -> Reply(429, body) }
            // The second page is not even sent, and the reason must stay the same.
            repeat(2) {
                assertTrue(runCatching { gemini.page(it, true, "yes") }.isFailure)
                assertEquals(problem, gemini.problem.value)
            }
        }
    }

    @Test fun asksAModelWithASmallLimitLessOften() = runBlocking {
        val gemini = gemini { request, onPiece -> answerAll(request, onPiece) }
        gemini.model = GeminiModel.Helium
        repeat(5) { gemini.page(it, true, "yes") }
        assertEquals(List(4) { GeminiModel.Helium.id } + GeminiModel.FlashLite31.id, sent.map { it.model })
    }

    @Test fun tellsOnceThatAnotherModelTookOverAfterALimit() = runBlocking {
        var isUsedUp = true
        val gemini = gemini { request, onPiece ->
            if (isUsedUp && request.model == GeminiModel.Helium.id) Reply(429, "RequestsPerDayPerModel") else answerAll(request, onPiece)
        }
        gemini.model = GeminiModel.Helium
        gemini.page(0, true, "yes")
        assertEquals(ModelSwitch(GeminiModel.Helium, GeminiModel.FlashLite31, LimitKind.Day), gemini.switch.value)
        gemini.dismissSwitch()
        repeat(3) { gemini.page(it + 1, true, "yes") }
        assertNull(gemini.switch.value)
        // Another key has limits of its own.
        gemini.reset()
        gemini.page(5, true, "yes")
        assertEquals(LimitKind.Day, gemini.switch.value?.limit)
        // The chosen model works again, so there is nothing left to say.
        isUsedUp = false
        gemini.reset()
        gemini.page(6, true, "yes")
        assertNull(gemini.switch.value)
    }

    @Test fun theMinuteCountsAsALimitOfItsOwn() = runBlocking {
        val gemini = gemini { request, onPiece -> answerAll(request, onPiece) }
        gemini.model = GeminiModel.Helium
        repeat(4) { gemini.page(it, true, "yes") }
        assertNull(gemini.switch.value)
        gemini.page(4, true, "yes")
        assertEquals(ModelSwitch(GeminiModel.Helium, GeminiModel.FlashLite31, LimitKind.Minute), gemini.switch.value)
        gemini.model = GeminiModel.Standard
        assertNull(gemini.switch.value)
    }

    @Test fun aFasterBackupOrABusyModelIsNoNews() = runBlocking {
        val slow = gemini { request, onPiece -> if (request.model == GeminiModel.FlashLite31.id) awaitCancellation() else answerAll(request, onPiece) }
        slow.page(0, true, "yes")
        assertEquals(GeminiModel.FlashLite35, slow.timing.value?.model)
        assertNull(slow.switch.value)
        val busy = gemini { request, onPiece -> if (request.model == GeminiModel.FlashLite31.id) Reply(503, "") else answerAll(request, onPiece) }
        repeat(2) { busy.page(it, true, "yes") }
        assertNull(busy.switch.value)
        // Its last free request of the minute, answered late: slow, but not used up.
        val last = gemini { request, onPiece -> if (sent.count { it.model == GeminiModel.Helium.id } == 4 && request.model == GeminiModel.Helium.id) awaitCancellation() else answerAll(request, onPiece) }
        sent.clear()
        last.model = GeminiModel.Helium
        repeat(4) { last.page(it, true, "yes") }
        assertNull(last.switch.value)
    }

    @Test fun staysBelowTheLimitPerMinute() {
        val quota = ModelQuota(perMinute = 2)
        quota.askedAt(1000)
        assertEquals(0, quota.waitAt(2000))
        quota.askedAt(2000)
        assertEquals(58_000, quota.waitAt(3000))
        assertEquals(0, quota.waitAt(61_001))
        quota.restUntil(100_000)
        assertEquals(30_000, quota.waitAt(70_000))
        assertEquals(45_000, ModelQuota.restAfterLimit("""{"retryDelay": "45s"}"""))
        assertFalse(ModelQuota.restAfterLimit("GenerateRequestsPerDayPerProject") < 3_000_000)
    }
}
