package app.honya.browser.engine

import android.content.Context
import android.os.Build
import android.os.PowerManager
import app.honya.browser.translate.Language
import app.honya.browser.translate.TextTranslator
import app.honya.browser.translate.TranslatorChoice
import app.honya.browser.translate.splitIntoPassages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext

/** Why Hy-MT3 is not translating although it was chosen. */
enum class Rest { Hot, LowBattery, Broken }

/** Stops early and starts again late, so the phone does not swing between the two engines. */
fun restFor(now: Rest?, battery: BatteryReading, thermal: Int): Rest? = when {
    now == Rest.Broken -> now
    thermal >= PowerManager.THERMAL_STATUS_SEVERE || battery.temperature >= 45f -> Rest.Hot
    now == Rest.Hot && (thermal >= PowerManager.THERMAL_STATUS_MODERATE || battery.temperature >= 42f) -> Rest.Hot
    battery.isPlugged || battery.percent < 0 -> null
    battery.percent <= 15 || (now == Rest.LowBattery && battery.percent <= 20) -> Rest.LowBattery
    else -> null
}

/**
 * Translates with Hy-MT3, one text at a time. The model is loaded for the first text and leaves
 * memory when another engine is chosen or Honya goes to the background.
 */
class HyTranslator(
    private val context: Context,
    private val scope: CoroutineScope,
    private val model: () -> File?,
) : TextTranslator {
    override val choice = TranslatorChoice.HyMt3
    override val isAvailable get() = rest.value == null

    private val _rest = MutableStateFlow<Rest?>(null)
    val rest = _rest.asStateFlow()

    private val lock = Mutex()
    private var opening: Deferred<HyEngine>? = null
    private val chosen = MutableStateFlow(false)
    private val visible = MutableStateFlow(true)
    private val aheadCount = MutableStateFlow(0)
    private var leaving: Job? = null

    init {
        scope.launch {
            combine(chosen, visible) { chosen, visible -> chosen && visible }.collectLatest { active ->
                while (active) {
                    _rest.value = restFor(_rest.value, readBattery(context), thermalStatus())
                    delay(5000)
                }
            }
        }
    }

    override fun split(text: String, from: Language) = splitIntoPassages(text, from, PASSAGE)

    override suspend fun translate(text: String, from: Language, to: Language): String = inTurn {
        val maxTokens = (60 + text.length * 2).coerceAtMost(1200)
        val answer = opened().ask(HyPrompt.balloon(text, to), maxTokens)
        // An answer that never ends is the model repeating itself.
        if (answer.text.isEmpty() || answer.answerTokens >= maxTokens) throw IOException("no usable answer")
        answer.text
    }

    /** Everything translated inside [block] goes before the texts of the page around it. */
    override suspend fun <T> ahead(block: suspend () -> T): T {
        aheadCount.update { it + 1 }
        try {
            return withContext(Ahead) { block() }
        } finally {
            aheadCount.update { it - 1 }
        }
    }

    fun choose(on: Boolean) {
        if (chosen.value == on) return
        chosen.value = on
        _rest.value = null
        if (!on) release()
    }

    fun setVisible(on: Boolean) {
        visible.value = on
        leaving?.cancel()
        // Switching apps for a moment should not cost another loading.
        if (!on) leaving = scope.launch { delay(5000); release() }
    }

    /** Loads the model before the first page needs it. */
    suspend fun warmUp() {
        if (!chosen.value || !isAvailable) return
        try {
            inTurn { opened() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Already noted in [rest].
        }
    }

    fun release() {
        scope.launch { lock.withLock { closeEngine() } }
    }

    /** Keeps the model out of memory while [block] runs. Texts wait until it ends. */
    suspend fun <T> whileClosed(block: suspend () -> T): T = lock.withLock {
        closeEngine()
        block()
    }

    private suspend fun <T> inTurn(block: suspend () -> T): T {
        val goesFirst = currentCoroutineContext()[Ahead] != null
        while (true) {
            combine(visible, aheadCount) { visible, ahead -> visible && (goesFirst || ahead == 0) }.first { it }
            lock.withLock {
                // It may have changed while this text waited for its turn.
                if (visible.value && (goesFirst || aheadCount.value == 0)) return block()
            }
        }
    }

    /** The loading belongs to the app, so leaving a page does not throw it away. */
    private suspend fun opened(): HyEngine {
        val current = opening ?: scope.async {
            HyEngine.open(context, model() ?: throw IOException("the model is missing"), THREADS)
        }.also { opening = it }
        return try {
            current.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            opening = null
            _rest.value = Rest.Broken
            throw e
        }
    }

    private suspend fun closeEngine() {
        val current = opening ?: return
        opening = null
        try {
            current.await().close()
        } catch (e: CancellationException) {
            // The caller gave up, the model still has to go.
            current.invokeOnCompletion { error -> if (error == null) current.getCompleted().close() }
            throw e
        } catch (_: Exception) {
            // It never opened.
        }
    }

    private fun thermalStatus() =
        if (Build.VERSION.SDK_INT >= 29) context.getSystemService(PowerManager::class.java).currentThermalStatus else 0

    private object Ahead : CoroutineContext.Element, CoroutineContext.Key<Ahead> {
        override val key get() = this
    }

    private companion object {
        const val THREADS = 4

        /** The model reads and writes at most 2048 tokens at once. */
        const val PASSAGE = 500
    }
}
