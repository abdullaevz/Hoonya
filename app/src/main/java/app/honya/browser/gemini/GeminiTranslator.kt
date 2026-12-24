package app.honya.browser.gemini

import app.honya.browser.engine.callCancellable
import app.honya.browser.translate.SceneLine
import app.honya.browser.translate.ScenePage
import app.honya.browser.translate.SceneTranslator
import app.honya.browser.translate.TranslatorChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import java.io.IOException
import java.util.TreeMap

/** Why ML Kit is translating although Gemini was chosen. */
enum class GeminiProblem { Key, Limit, DayLimit, Busy, Offline }

/** The [limit] of the model that goes first is used up, and [to] translates in its place. */
data class ModelSwitch(val from: GeminiModel, val to: GeminiModel, val limit: LimitKind)

enum class KeyCheck { Works, Wrong, Offline }

/** Where the time went for the last page: reading it, waiting for the first balloon, and for all of them. */
data class PageTiming(val readIn: Long, val firstIn: Long, val allIn: Long, val model: GeminiModel)

/** Sends one request and hands over the answer piece by piece. Null when Google could not be reached. */
typealias Sender = suspend (model: String, key: String, body: String, onPiece: (String) -> Unit) -> Reply?

/**
 * Translates comic pages so that the reader waits as little as possible:
 * - A page on the screen, and the first two of a chapter, are sent at once and alone.
 * - Later pages go together in threes, which saves requests and keeps their story together.
 * - Two requests run at a time.
 * - When a model gives no balloon in time, the next model gets the same pages, and the first to answer wins.
 */
class GeminiTranslator(
    private val key: () -> String,
    private val groupWait: Long = 2500,
    private val stall: Long = 3000,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val send: Sender = ::sendToGoogle,
) : SceneTranslator {
    override val choice = TranslatorChoice.Gemini
    override val version get() = model.name
    override val pagesAtOnce = 6

    private val _switch = MutableStateFlow<ModelSwitch?>(null)

    /** Set once for each model and limit. A backup that was merely faster is no reason. */
    val switch = _switch.asStateFlow()
    private val told = mutableSetOf<Pair<GeminiModel, LimitKind>>()

    @Volatile var model = GeminiModel.Standard
        set(value) {
            if (field != value) _switch.value = null
            field = value
        }

    private val _problem = MutableStateFlow<GeminiProblem?>(null)
    val problem = _problem.asStateFlow()
    private val _timing = MutableStateFlow<PageTiming?>(null)
    val timing = _timing.asStateFlow()

    private val quotas = GeminiModel.entries.associateWith { ModelQuota(it.perMinute) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private inner class Waiting(val page: ScenePage) {
        val since = clock()
        val lines = Channel<Pair<Int, String?>>(Channel.UNLIMITED)
        var group: Group? = null
        var isGone = false
    }

    private class Group(val pages: List<Waiting>) { var job: Job? = null }

    // All of these are guarded by [lock].
    private val lock = Any()
    private val waiting = mutableListOf<Waiting>()
    private val running = mutableListOf<Group>()
    private val story = TreeMap<Int, Array<SceneLine>>()
    private var sentSoFar = 0

    /** Call after the key changed: the old key's limits do not count for the new one. */
    fun reset() {
        quotas.values.forEach { it.forget() }
        _problem.value = null
        _switch.value = null
        synchronized(lock) { told.clear() }
    }

    fun dismissSwitch() { _switch.value = null }

    /** [limit] is what kept the first model from translating these balloons, null when it was only slower. */
    private fun noteLeader(first: GeminiModel, leader: GeminiModel, limit: LimitKind?) {
        if (leader == first) _switch.value = null
        else if (limit != null && synchronized(lock) { told.add(first to limit) }) _switch.value = ModelSwitch(first, leader, limit)
    }

    override fun forget() = synchronized(lock) {
        story.clear()
        sentSoFar = 0
    }

    override suspend fun translate(page: ScenePage, onLine: suspend (Int, String?) -> Unit) {
        val entry = Waiting(page)
        synchronized(lock) {
            story[page.place] = Array(page.balloons.size) { SceneLine(page.balloons[it], null) }
            waiting += entry
        }
        sendWaiting()
        // Nobody else may come to fill the group.
        scope.launch { delay(groupWait + 20); sendWaiting() }
        try {
            // Throws the reason when the group failed.
            for ((i, text) in entry.lines) onLine(i, text)
        } finally {
            synchronized(lock) {
                entry.isGone = true
                waiting -= entry
                entry.group?.takeIf { group -> group.pages.all { it.isGone } }?.job?.cancel()
            }
        }
    }

    private fun sendWaiting() {
        while (true) {
            val group = synchronized(lock) { nextGroup()?.also { running += it } } ?: return
            val job = scope.launch {
                val failure = runCatching { serve(group) }.exceptionOrNull()
                group.pages.forEach { it.lines.close(failure) }
            }
            synchronized(lock) {
                group.job = job
                // Everyone may have left before there was a job to cancel.
                if (group.pages.all { it.isGone }) job.cancel()
            }
            job.invokeOnCompletion {
                group.pages.forEach { it.lines.close() }
                synchronized(lock) { running -= group }
                sendWaiting()
            }
        }
    }

    private fun nextGroup(): Group? {
        val urgent = waiting.filter { it.page.isUrgent() }.minByOrNull { it.page.place }
        // What is on the screen does not wait for pages further down.
        if (running.size >= REQUESTS + (if (urgent != null) 1 else 0)) return null
        val byPlace = waiting.sortedBy { it.page.place }
        val pages = when {
            urgent != null -> listOf(urgent)
            byPlace.isEmpty() -> return null
            sentSoFar < ALONE -> byPlace.take(1)
            byPlace.size >= GROUP || byPlace.any { clock() - it.since >= groupWait } -> {
                var balloons = 0
                byPlace.filter { it.page.to == byPlace[0].page.to }.take(GROUP)
                    .takeWhile { balloons += it.page.balloons.size; balloons <= MOST_BALLOONS || it === byPlace[0] }
            }
            else -> return null
        }
        waiting -= pages.toSet()
        sentSoFar += pages.size
        return Group(pages).also { group -> pages.forEach { it.group = group } }
    }

    private class Open(val page: Waiting, val index: Int) { val text get() = page.page.balloons[index] }

    private suspend fun serve(group: Group) {
        val started = clock()
        var open = group.pages.flatMap { page -> page.page.balloons.indices.map { Open(page, it) } }
        var firstIn = -1L
        var by = model.order.first()
        // The model that left balloons out is not asked for them again.
        var tried = mutableSetOf<GeminiModel>()
        repeat(ROUNDS) {
            if (open.isEmpty()) return@repeat
            var leader: GeminiModel? = null
            val answered = mutableSetOf<Int>()
            race(open.map { it.text }, previousOf(group), group.pages[0].page, tried) { from, number, text ->
                val line = open.getOrNull(number - 1)
                leader = from
                if (line != null && answered.add(number)) {
                    if (firstIn < 0) { firstIn = clock() - started; by = from }
                    synchronized(lock) { story[line.page.page.place]?.let { if (line.index < it.size) it[line.index] = SceneLine(line.text, text) } }
                    line.page.lines.trySend(line.index to text)
                }
            }
            open = open.filterIndexed { i, _ -> i + 1 !in answered }
            leader?.let { tried = mutableSetOf(it) }
        }
        if (firstIn < 0) throw IOException("Gemini: ${_problem.value ?: "refused the page"}")
        _timing.value = PageTiming(group.pages[0].page.readIn, firstIn, clock() - started, by)
    }

    private fun previousOf(group: Group): List<SceneLine> = synchronized(lock) {
        val place = group.pages[0].page.place
        // Balloons from much further up would only confuse.
        story.lowerEntry(place)?.takeIf { place - it.key <= NEAR }?.value?.takeLast(CONTEXT).orEmpty()
    }

    private sealed interface Event {
        class Line(val from: GeminiModel, val number: Int, val text: String?) : Event
        class End(val from: GeminiModel, val problem: GeminiProblem?) : Event
    }

    /** Asks one model after the other until one begins to answer, and stays with that one. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun race(
        texts: List<String>, previous: List<SceneLine>, page: ScenePage, tried: MutableSet<GeminiModel>,
        onLine: (GeminiModel, Int, String?) -> Unit,
    ) = coroutineScope {
        val events = Channel<Event>(Channel.UNLIMITED)
        val jobs = mutableMapOf<GeminiModel, Job>()
        var leader: GeminiModel? = null
        var problem: GeminiProblem? = null
        var patience = 0L
        val first = model.order.first()
        var usedUp: LimitKind? = null

        /** False when no model is free. */
        fun askNext(): Boolean {
            val now = clock()
            val next = model.order.firstOrNull { it !in tried && quotas.getValue(it).waitAt(now) == 0L } ?: return false
            if (first !in tried) usedUp = quotas.getValue(first).limitAt(now)
            tried += next
            quotas.getValue(next).askedAt(now)
            patience = next.patience
            val body = GeminiPrompt.request(texts, previous, page.to, next.thinking)
            jobs[next] = launch {
                val reader = AnswerReader()
                val reply = send(next.id!!, key(), body) { piece ->
                    reader.add(GeminiPrompt.textOf(piece)).forEach { (number, text) -> events.trySend(Event.Line(next, number, text)) }
                }
                events.send(Event.End(next, problemOf(next, reply)))
            }
            return true
        }

        if (!askNext()) {
            // A short wait for a free place is better than a page in another style.
            val wait = model.order.filter { it !in tried }.minOfOrNull { quotas.getValue(it).waitAt(clock()) } ?: return@coroutineScope
            if (wait > PATIENCE) {
                if (_problem.value == null || _problem.value == GeminiProblem.Limit) _problem.value = limit()
                return@coroutineScope
            }
            delay(wait + 10)
            if (!askNext()) return@coroutineScope
        }
        val missing = (1..texts.size).toMutableSet()
        while (missing.isNotEmpty() && jobs.isNotEmpty()) {
            val event = select<Event?> {
                events.onReceive { it }
                onTimeout(if (leader == null) patience else stall) { null }
            }
            when (event) {
                null -> {
                    // A model that stops in the middle of its answer seldom goes on.
                    if (leader != null) break
                    if (!askNext()) patience = Long.MAX_VALUE / 2
                }
                is Event.Line -> {
                    if (leader == null) {
                        leader = event.from
                        _problem.value = null
                        noteLeader(first, event.from, usedUp)
                        // Two models in one page would mix two styles.
                        jobs.filterKeys { it != leader }.values.forEach { it.cancel() }
                        jobs.keys.retainAll { it == leader }
                    }
                    if (event.from == leader) { missing -= event.number; onLine(event.from, event.number, event.text) }
                }
                is Event.End -> if (jobs.remove(event.from) != null) {
                    problem = event.problem ?: problem
                    if (event.from == first && event.problem == GeminiProblem.Limit) usedUp = quotas.getValue(first).limitAt(clock())
                    if (leader == null && event.problem != null && jobs.isEmpty()) askNext()
                }
            }
        }
        jobs.values.forEach { it.cancel() }
        if (leader == null && problem != null) _problem.value = if (problem == GeminiProblem.Limit) limit() else problem
    }

    /** Tells a used up day from a used up minute by how long every model still has to rest. */
    private fun limit(): GeminiProblem {
        val wait = model.order.minOf { quotas.getValue(it).waitAt(clock()) }
        return if (wait > LONG_REST) GeminiProblem.DayLimit else GeminiProblem.Limit
    }

    /** Notes how long the model has to be left alone. Null when it answered, also if it refused the page. */
    private fun problemOf(model: GeminiModel, reply: Reply?): GeminiProblem? {
        val quota = quotas.getValue(model)
        fun rest(time: Long) = quota.restUntil(clock() + time)
        return when {
            reply == null -> GeminiProblem.Offline
            reply.status == 200 -> null
            reply.status == 429 -> GeminiProblem.Limit.also { quota.restUntil(clock() + ModelQuota.restAfterLimit(reply.body), ModelQuota.limitIn(reply.body)) }
            isKeyRefused(reply) -> GeminiProblem.Key.also { rest(30_000) }
            // Google does not offer this model for this key.
            reply.status == 404 || reply.status == 400 -> GeminiProblem.Busy.also { rest(60 * ModelQuota.MINUTE) }
            else -> GeminiProblem.Busy.also { rest(5_000) }
        }
    }

    companion object {
        private const val REQUESTS = 2
        private const val ALONE = 2
        private const val GROUP = 3
        private const val MOST_BALLOONS = 45
        private const val ROUNDS = 3
        private const val PATIENCE = 10_000L
        private const val LONG_REST = 10 * ModelQuota.MINUTE

        /** How many balloons of the page before are sent along, and how far up that page may be. */
        private const val CONTEXT = 5
        private const val NEAR = 3

        suspend fun check(key: String): KeyCheck {
            val reply = run(GeminiClient().modelList(key)) ?: return KeyCheck.Offline
            return when {
                reply.status == 200 -> KeyCheck.Works
                isKeyRefused(reply) -> KeyCheck.Wrong
                else -> KeyCheck.Offline
            }
        }

        private fun isKeyRefused(reply: Reply) =
            reply.status == 401 || reply.status == 403 || (reply.status == 400 && reply.body.contains("API key", ignoreCase = true))

        private suspend fun sendToGoogle(model: String, key: String, body: String, onPiece: (String) -> Unit) =
            run(GeminiClient().translation(model, key, body, onPiece))

        /** Null when Google could not be reached in time. */
        private suspend fun run(request: GeminiClient.Request): Reply? =
            callCancellable(Dispatchers.IO, cancel = request::stop) {
                try {
                    request.run()
                } catch (_: IOException) {
                    null
                }
            }
    }
}
