package app.honya.browser

import app.honya.browser.comics.TurnQueue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class TurnQueueTest {
    @Test fun theLowestRankGoesNextEvenWhenItChangesWhileWaiting() = runBlocking {
        val queue = TurnQueue()
        val gate = CompletableDeferred<Unit>()
        val order = mutableListOf<String>()
        val ranks = mutableMapOf("a" to 1L, "b" to 2L, "c" to 3L)
        launch(start = CoroutineStart.UNDISPATCHED) { queue.take({ 0 }) { gate.await() } }
        val jobs = ranks.keys.toList().associateWith { name ->
            launch(start = CoroutineStart.UNDISPATCHED) { queue.take({ ranks.getValue(name) }) { order += name } }
        }
        ranks["c"] = 0
        jobs.getValue("b").cancel()
        gate.complete(Unit)
        jobs.values.forEach { it.join() }
        assertEquals(listOf("c", "a"), order)
        // Nothing is left blocked behind the cancelled one.
        assertEquals("free", queue.take({ 0 }) { "free" })
    }
}
