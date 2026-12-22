package app.honya.browser.translate

import android.content.Context
import android.net.ConnectivityManager
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class PackState { BuiltIn, Absent, Downloading, Ready, Failed, NeedsWifi }

class LanguagePacks(context: Context, private val scope: CoroutineScope) {
    private val models = RemoteModelManager.getInstance()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    private val _states = MutableStateFlow(
        Language.entries.associateWith { if (it.isBuiltIn) PackState.BuiltIn else PackState.Absent },
    )
    val states = _states.asStateFlow()

    init {
        scope.launch {
            val present = runCatching {
                models.getDownloadedModels(TranslateRemoteModel::class.java).await().map { it.language }
            }.getOrDefault(emptyList())
            Language.entries.filter { !it.isBuiltIn && it.code in present }.forEach { set(it, PackState.Ready) }
        }
    }

    fun download(language: Language, wifiOnly: Boolean) {
        if (states.value[language] in setOf(PackState.BuiltIn, PackState.Ready, PackState.Downloading)) return
        // ML Kit would wait for Wi-Fi without saying so.
        if (wifiOnly && connectivity.isActiveNetworkMetered) {
            set(language, PackState.NeedsWifi)
            return
        }
        set(language, PackState.Downloading)
        scope.launch {
            val conditions = DownloadConditions.Builder().apply { if (wifiOnly) requireWifi() }.build()
            val done = runCatching { models.download(modelOf(language), conditions).await() }.isSuccess
            set(language, if (done) PackState.Ready else PackState.Failed)
        }
    }

    fun delete(language: Language) {
        if (language.isBuiltIn) return
        scope.launch {
            if (runCatching { models.deleteDownloadedModel(modelOf(language)).await() }.isSuccess) {
                set(language, PackState.Absent)
            }
        }
    }

    private fun set(language: Language, state: PackState) = _states.update { it + (language to state) }

    private fun modelOf(language: Language) = TranslateRemoteModel.Builder(language.code).build()
}

val PackState?.isUsable get() = this == PackState.Ready || this == PackState.BuiltIn
