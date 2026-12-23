package app.honya.browser.comics

import kotlinx.coroutines.CompletableDeferred

/** Lets one task run at a time. The next one is always the task with the lowest rank at that moment. */
class TurnQueue {
    private class Waiting(val rank: () -> Long) { val turn = CompletableDeferred<Unit>() }

    private val waiting = mutableListOf<Waiting>()
    private var isBusy = false

    suspend fun <T> take(rank: () -> Long, task: suspend () -> T): T {
        val entry = Waiting(rank)
        val mustWait = synchronized(waiting) {
            if (isBusy) waiting += entry
            isBusy.also { isBusy = true }
        }
        if (mustWait) {
            try {
                entry.turn.await()
            } catch (e: Throwable) {
                // The turn may have come at the very moment of the cancellation.
                val hadTurn = synchronized(waiting) { !waiting.remove(entry) }
                if (hadTurn) pass()
                throw e
            }
        }
        try {
            return task()
        } finally {
            pass()
        }
    }

    private fun pass() {
        synchronized(waiting) {
            val next = waiting.minByOrNull { it.rank() }
            if (next == null) isBusy = false else waiting -= next
            next
        }?.turn?.complete(Unit)
    }
}
