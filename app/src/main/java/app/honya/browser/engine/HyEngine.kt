package app.honya.browser.engine

import android.content.Context
import app.honya.browser.translate.Language
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.coroutines.CoroutineContext

/** One answer of the model and how long it took. */
data class Answer(val text: String, val promptTokens: Int, val answerTokens: Int, val promptSeconds: Double, val answerSeconds: Double) {
    val seconds get() = promptSeconds + answerSeconds
}

/**
 * Hy-MT3, a translation model that runs on the phone with llama.cpp. It takes about 1.5 GB of
 * memory from open() to close().
 */
class HyEngine private constructor(private val handle: Long, private val thread: java.util.concurrent.ExecutorService) : Closeable {
    private val dispatcher = thread.asCoroutineDispatcher()

    suspend fun setThreads(threads: Int) = withContext(dispatcher) { NativeEngine.setThreads(handle, threads) }

    suspend fun ask(prompt: String, maxTokens: Int): Answer {
        val numbers = LongArray(4)
        val text = callCancellable(dispatcher, cancel = { NativeEngine.cancel(handle) }) {
            NativeEngine.ask(handle, prompt.toByteArray(), maxTokens, numbers)
        } ?: throw IOException("the model gave no answer (code ${numbers[0]}, ${numbers[1]} of ${numbers[2]} tokens)")
        return Answer(text.decodeToString().trim(), numbers[0].toInt(), numbers[1].toInt(), numbers[2] / 1e6, numbers[3] / 1e6)
    }

    override fun close() {
        // Waits for an answer in progress, because the native side must not lose the model under it.
        NativeEngine.cancel(handle)
        thread.execute { NativeEngine.close(handle) }
        thread.shutdown()
    }

    companion object {
        /** False on 32-bit phones, where the model does not fit. */
        val isSupported: Boolean by lazy {
            runCatching { System.loadLibrary("honya-engine") }.isSuccess
        }

        suspend fun open(context: Context, model: File, threads: Int): HyEngine {
            if (!isSupported) throw IOException("this phone cannot run the model")
            val thread = Executors.newSingleThreadExecutor { task -> Thread(task, "hy-mt") }
            var handle = 0L
            try {
                withContext(thread.asCoroutineDispatcher() + NonCancellable) {
                    NativeEngine.prepare(context.applicationInfo.nativeLibraryDir.toByteArray())
                    NativeEngine.avoidFastestCores(threads)
                    handle = NativeEngine.open(model.path.toByteArray(), threads)
                }
            } catch (e: CancellationException) {
                // Loading runs to its end even after a cancel, so the model has to be freed here.
                thread.execute { if (handle != 0L) NativeEngine.close(handle) }
                thread.shutdown()
                throw e
            }
            if (handle == 0L) {
                thread.shutdown()
                throw IOException("the model could not be opened")
            }
            return HyEngine(handle, thread)
        }

        fun processor(): String = NativeEngine.processor().decodeToString()
    }
}

/**
 * Runs a blocking [call] that does not notice cancellation by itself. [cancel] makes it return early,
 * and that counts as a cancellation, not as a call without a result.
 */
internal suspend fun <T : Any> callCancellable(context: CoroutineContext, cancel: () -> Unit, call: () -> T?): T? = coroutineScope {
    val caller = coroutineContext.job
    val watch = launch {
        try {
            awaitCancellation()
        } finally {
            // The watch also ends when the call is over, and then there is nothing to stop.
            if (caller.isCancelled) cancel()
        }
    }
    try {
        withContext(context) { call().also { if (it == null) ensureActive() } }
    } finally {
        watch.cancel()
    }
}

/** The wording Tencent recommends, wrapped in the marks the model was trained with. */
object HyPrompt {
    private const val BEGIN = "<｜hy_begin▁of▁sentence｜><｜hy_User｜>"
    private const val END = "<｜hy_Assistant｜>"

    private fun nameOf(language: Language) = language.name

    fun balloon(text: String, to: Language) =
        BEGIN + "Translate the following text into ${nameOf(to)}. Note that you should only output the translated result " +
            "without any additional explanation:\n\n" + clean(text) + END

    /** A whole page at once. Every balloon keeps its number, so nothing has to be split afterwards. */
    fun page(balloons: List<String>, to: Language) =
        BEGIN + "Translate the following comic page into ${nameOf(to)}. Each numbered line is one speech balloon, in reading " +
            "order, and neighbouring lines belong to the same conversation. Keep every number and write exactly one line per " +
            "number. Only output the translated lines without any additional explanation:\n\n" +
            balloons.withIndex().joinToString("\n") { (i, text) -> "${i + 1}. ${clean(text)}" } + END

    /** Returns null for a balloon whose number is missing from the answer. */
    fun readPage(answer: String, count: Int): List<String?> {
        val found = NUMBERED.findAll(answer).associate { it.groupValues[1].toInt() to it.groupValues[2].trim() }
        return (1..count).map { found[it] }
    }

    /** Text from a page must not be able to imitate the model's own marks or numbering. */
    private fun clean(text: String) = text.replace("<｜", "< ").replace(Regex("\\s+"), " ").trim()

    private val NUMBERED = Regex("(?m)^\\s*(\\d{1,3})[.)]\\s*(.+)$")
}
