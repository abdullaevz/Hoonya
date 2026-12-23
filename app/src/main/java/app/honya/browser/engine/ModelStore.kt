package app.honya.browser.engine

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

sealed interface ModelState {
    data object Unsupported : ModelState
    data object Absent : ModelState
    data class Downloading(val share: Float, val waiting: Boolean) : ModelState
    data object Checking : ModelState
    data object Ready : ModelState
    data class Failed(val reason: Reason) : ModelState

    enum class Reason { Network, Space, Damaged }
}

/**
 * Keeps the Hy-MT3 file. Android's own download service fetches it, so the download goes on when
 * the app is closed and continues after a lost connection.
 */
class ModelStore(private val context: Context, private val scope: CoroutineScope) {
    private val downloads = context.getSystemService(DownloadManager::class.java)
    private val memory = context.getSharedPreferences("hy_model", Context.MODE_PRIVATE)
    private val folder: File? get() = context.getExternalFilesDir(FOLDER)
    private var work: Job? = null

    val file: File? get() = folder?.resolve(NAME)

    private val _state = MutableStateFlow<ModelState>(ModelState.Absent)
    val state = _state.asStateFlow()

    /** The model alone needs 1.5 GB, so phones below this may close other apps or Honya itself. */
    val isMemoryTight: Boolean
        get() {
            val info = ActivityManager.MemoryInfo()
            context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
            return info.totalMem < COMFORTABLE_MEMORY
        }

    init {
        _state.value = when {
            !HyEngine.isSupported -> ModelState.Unsupported
            file?.length() == SIZE -> ModelState.Ready
            else -> ModelState.Absent
        }
        if (_state.value == ModelState.Absent && downloadId >= 0) follow()
    }

    private var downloadId: Long
        get() = memory.getLong("download", -1)
        set(value) = memory.edit().putLong("download", value).apply()

    fun download(wifiOnly: Boolean) {
        if (state.value !is ModelState.Absent && state.value !is ModelState.Failed) return
        val target = folder
        if (target == null || target.usableSpace < SIZE + SPARE_SPACE) {
            _state.value = ModelState.Failed(ModelState.Reason.Space)
            return
        }
        forget()
        val request = DownloadManager.Request(Uri.parse(ADDRESS))
            .setTitle("Hoonya: Hy-MT3")
            .setAllowedOverMetered(!wifiOnly)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(context, FOLDER, PARTIAL)
        downloadId = downloads.enqueue(request)
        follow()
    }

    fun cancel() {
        work?.cancel()
        forget()
        _state.value = ModelState.Absent
    }

    fun delete() {
        file?.delete()
        cancel()
    }

    /** Removes an unfinished download together with its file. */
    private fun forget() {
        if (downloadId >= 0) downloads.remove(downloadId)
        downloadId = -1
        folder?.listFiles()?.filter { it.name != NAME }?.forEach { it.delete() }
    }

    private fun follow() {
        work?.cancel()
        _state.value = ModelState.Downloading(0f, waiting = true)
        work = scope.launch {
            while (true) {
                when (val step = withContext(Dispatchers.IO) { look() }) {
                    null, DownloadManager.STATUS_FAILED -> {
                        forget()
                        _state.value = ModelState.Failed(ModelState.Reason.Network)
                        return@launch
                    }
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        check()
                        return@launch
                    }
                    else -> _state.value = ModelState.Downloading(share, waiting = step != DownloadManager.STATUS_RUNNING)
                }
                delay(700)
            }
        }
    }

    private var share = 0f

    private fun look(): Int? = downloads.query(DownloadManager.Query().setFilterById(downloadId))?.use { row ->
        if (!row.moveToFirst()) return null
        val done = row.getLong(row.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
        share = (done.toFloat() / SIZE).coerceIn(0f, 1f)
        row.getInt(row.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
    }

    /** A damaged model would crash the engine, so only a file with the published checksum is used. */
    private suspend fun check() {
        _state.value = ModelState.Checking
        val partial = folder?.resolve(PARTIAL)
        val target = file
        val good = partial != null && target != null && withContext(Dispatchers.IO) {
            runCatching { partial.length() == SIZE && sha256(partial) == SHA256 && partial.renameTo(target) }.getOrElse {
                ensureActive()
                false
            }
        }
        if (!good) partial?.delete()
        // Removing the entry also removes the file it points to, and that one has been renamed by now.
        if (downloadId >= 0) downloads.remove(downloadId)
        downloadId = -1
        _state.value = if (good) ModelState.Ready else ModelState.Failed(ModelState.Reason.Damaged)
    }

    private suspend fun sha256(file: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(1 shl 20)
        file.inputStream().use { input ->
            while (true) {
                ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val SIZE = 1_348_432_160L
        private const val SHA256 = "bae6e591103654ff43ef0de7d1492f6e6df1f955505f6bb2cc52e86fc399a942"

        // Pinned to one revision, so the file always matches the checksum above.
        private const val ADDRESS = "https://huggingface.co/tencent/Hy-MT3-1.8B-GGUF/resolve/" +
            "02969629feae5b30a9c084179517a5de188f8862/Hy-MT3-1.8B-Q4_K_M.gguf"
        private const val FOLDER = "models"
        private const val NAME = "hy-mt3-1.8b-q4_k_m.gguf"
        private const val PARTIAL = "hy-mt3.part"
        private const val SPARE_SPACE = 300_000_000L
        private const val COMFORTABLE_MEMORY = 7_000_000_000L
    }
}
