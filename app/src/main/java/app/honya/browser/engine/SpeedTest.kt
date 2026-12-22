package app.honya.browser.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.SystemClock
import app.honya.browser.translate.Language
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** One moment of the phone's battery. [charge] is in mAh and missing on some phones. */
data class BatteryReading(val percent: Int, val temperature: Float, val charge: Float?, val isPlugged: Boolean)

fun readBattery(context: Context): BatteryReading {
    val now = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = now?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = now?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val charge = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
    return BatteryReading(
        percent = if (level < 0) -1 else level * 100 / scale.coerceAtLeast(1),
        temperature = (now?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
        charge = (charge / 1000f).takeIf { charge > 0 },
        isPlugged = (now?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0,
    )
}

/** One translated balloon: when it was ready, counted from the start, and how long it took. */
data class Lap(val atSeconds: Double, val seconds: Double, val answerTokens: Int, val answerSeconds: Double)

data class SpeedReport(
    val phone: String,
    val processor: String,
    val loadSeconds: Double,
    val memoryMb: Int,
    val threadSpeeds: List<Pair<Int, Double>>,
    val pageSeconds: Double,
    val pageKept: Int,
    val pageSize: Int,
    val laps: List<Lap>,
    val before: BatteryReading,
    val after: BatteryReading,
    val hottest: Float,
    val worstThermal: Int,
    val sample: List<Pair<String, String>>,
    val stoppedByHeat: Boolean,
    /** True when the reader stopped the test or left the app before the end. */
    val isPartial: Boolean = false,
) {
    val minutes get() = (laps.lastOrNull()?.atSeconds ?: 0.0) / 60
    val balloonSeconds get() = averageOf(laps)

    /** The first and the last minute side by side show how much heat slows the phone down. */
    val firstMinute get() = averageOf(laps.filter { it.atSeconds <= 60 })
    val lastMinute get() = averageOf(laps.filter { it.atSeconds >= minutes * 60 - 60 })
    val tokensPerSecond get() = laps.sumOf { it.answerTokens } / laps.sumOf { it.answerSeconds }.coerceAtLeast(0.001)
    val usedCharge get() = if (before.charge != null && after.charge != null) before.charge - after.charge else null

    private fun averageOf(part: List<Lap>) = if (part.isEmpty()) 0.0 else part.sumOf { it.seconds } / part.size
}

sealed interface TestState {
    data object Idle : TestState
    /** Loading the model and trying settings. [share] is the finished part, 0 while the model loads. */
    data class Loading(val share: Float) : TestState
    data class Running(val passed: Int, val total: Int, val balloonSeconds: Double?, val temperature: Float) : TestState
    data class Done(val report: SpeedReport) : TestState
    data class Failed(val message: String) : TestState

    /** Ended early without figures to show. After Android [closed] the app, [summary] is what was measured until then. */
    data class Interrupted(val closed: Boolean, val summary: String?) : TestState
}

/**
 * Shows what Hy-MT3 would mean on this phone. It translates balloons without a pause for five
 * minutes, which is harder on the phone than reading, where most of the time goes to looking.
 */
class SpeedTest(private val context: Context, private val scope: CoroutineScope, private val translator: HyTranslator) {
    private val _state = MutableStateFlow<TestState>(TestState.Idle)
    val state = _state.asStateFlow()
    private var work: Job? = null
    private var partial: SpeedReport? = null

    // Notes on disk survive when Android closes the app in the middle of a test.
    private val notes = context.getSharedPreferences("speed_test", Context.MODE_PRIVATE)

    init {
        if (notes.contains(RUNNING)) {
            _state.value = TestState.Interrupted(closed = true, listOfNotNull(notes.getString(RUNNING, "")?.ifEmpty { null }, lastExit()).joinToString("\n"))
            notes.edit().clear().apply()
        }
    }

    /** Android's own words on why the app ended last time. */
    private fun lastExit(): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        val exit = runCatching {
            context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1).firstOrNull()
        }.getOrNull() ?: return null
        return "app closed: reason ${exit.reason}, status ${exit.status}, ${exit.rss / 1024} MB, ${exit.description.orEmpty()}"
    }

    fun start(model: File) {
        if (work?.isActive == true) return
        work = scope.launch {
            partial = null
            notes.edit().putString(RUNNING, "").commit()
            _state.value = TestState.Loading(0f)
            _state.value = try {
                // Two loaded models would not fit in memory.
                TestState.Done(withContext(Dispatchers.Default) { translator.whileClosed { run(model) } })
            } catch (e: CancellationException) {
                _state.value = partial?.let { TestState.Done(it.copy(isPartial = true)) } ?: TestState.Interrupted(closed = false, summary = null)
                throw e
            } catch (e: Exception) {
                TestState.Failed(e.message ?: e.javaClass.simpleName)
            } finally {
                notes.edit().clear().apply()
            }
        }
    }

    fun stop() {
        work?.cancel()
    }

    fun clear() {
        stop()
        _state.value = TestState.Idle
    }

    private suspend fun run(model: File): SpeedReport {
        val power = context.getSystemService(PowerManager::class.java)
        val began = SystemClock.elapsedRealtime()
        val engine = HyEngine.open(context, model, THREADS)
        try {
            // The first answer also reads the model from storage, so it counts as loading.
            engine.ask(HyPrompt.balloon(BALLOONS[0], Language.Turkish), 60)
            val loadSeconds = (SystemClock.elapsedRealtime() - began) / 1000.0
            var step = 0
            fun stepDone() { _state.value = TestState.Loading(++step / 14f) }
            stepDone()
            val memory = Debug.MemoryInfo().also(Debug::getMemoryInfo).totalPss / 1024

            val speeds = listOf(2, 4, 6).map { threads ->
                engine.setThreads(threads)
                val answers = BALLOONS.take(4).map { text -> engine.ask(HyPrompt.balloon(text, Language.Turkish), 80).also { stepDone() } }
                threads to answers.sumOf { it.seconds } / answers.size
            }
            engine.setThreads(THREADS)

            val page = engine.ask(HyPrompt.page(BALLOONS, Language.Turkish), 700)
            val kept = HyPrompt.readPage(page.text, BALLOONS.size)

            val before = readBattery()
            var hottest = before.temperature
            var worst = 0
            val laps = mutableListOf<Lap>()
            val sample = mutableListOf<Pair<String, String>>()
            val started = SystemClock.elapsedRealtime()
            var stoppedByHeat = false
            fun report() = SpeedReport(
                phone = "${Build.MANUFACTURER} ${Build.MODEL}, ${if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else Build.HARDWARE}, Android ${Build.VERSION.RELEASE}",
                processor = HyEngine.processor(),
                loadSeconds = loadSeconds, memoryMb = memory, threadSpeeds = speeds,
                pageSeconds = page.seconds, pageKept = kept.count { it != null }, pageSize = BALLOONS.size,
                laps = laps.toList(), before = before, after = readBattery(), hottest = hottest, worstThermal = worst,
                sample = sample.toList(), stoppedByHeat = stoppedByHeat,
            )
            while (true) {
                val passed = (SystemClock.elapsedRealtime() - started) / 1000.0
                val battery = readBattery()
                hottest = maxOf(hottest, battery.temperature)
                val thermal = if (Build.VERSION.SDK_INT >= 29) power.currentThermalStatus else 0
                worst = maxOf(worst, thermal)
                _state.value = TestState.Running(passed.toInt(), DURATION, laps.takeLast(10).map { it.seconds }.average().takeIf { laps.isNotEmpty() }, battery.temperature)
                if (passed >= DURATION) break
                // From here on Android itself asks apps to slow down.
                if (thermal >= PowerManager.THERMAL_STATUS_SEVERE || battery.temperature >= TOO_HOT) { stoppedByHeat = true; break }

                val text = BALLOONS[laps.size % BALLOONS.size]
                val answer = engine.ask(HyPrompt.balloon(text, Language.Turkish), 80)
                laps += Lap((SystemClock.elapsedRealtime() - started) / 1000.0, answer.seconds, answer.answerTokens, answer.answerSeconds)
                if (sample.size < BALLOONS.size) sample += text to answer.text
                if (laps.size % 5 == 0) partial = report().also { notes.edit().putString(RUNNING, summaryOf(it.copy(isPartial = true))).apply() }
            }
            return report()
        } finally {
            engine.close()
        }
    }

    fun readBattery() = readBattery(context)

    companion object {
        const val DURATION = 300
        private const val THREADS = 4
        private const val RUNNING = "running"
        private const val TOO_HOT = 45f

        // Written for this test, about as long as real balloons.
        val BALLOONS = listOf(
            "Don't open that door! We still don't know who is behind it.",
            "I waited for you at the station all night.",
            "Huh?! You're telling me this now?",
            "My brother always said the old bridge was cursed.",
            "If we leave before sunrise, nobody will notice.",
            "That's not what I meant...",
            "Hand over the map and I'll let you go.",
            "She hasn't spoken a word since the accident.",
            "Calm down. We have been through worse than this.",
            "Next time, I won't hold back!",
        )
    }
}
