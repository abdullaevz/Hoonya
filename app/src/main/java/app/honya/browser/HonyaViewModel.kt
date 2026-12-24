package app.honya.browser

import android.app.Application
import android.webkit.WebSettings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.honya.browser.browser.PageBridge
import app.honya.browser.comics.ComicTranslator
import app.honya.browser.comics.PictureReader
import app.honya.browser.comics.PictureStore
import app.honya.browser.data.Settings
import app.honya.browser.data.SettingsStore
import app.honya.browser.engine.HyTranslator
import app.honya.browser.engine.ModelState
import app.honya.browser.engine.ModelStore
import app.honya.browser.engine.SpeedTest
import app.honya.browser.gemini.GeminiKey
import app.honya.browser.gemini.GeminiTranslator
import app.honya.browser.gemini.KeyCheck
import app.honya.browser.history.ReadingHistory
import app.honya.browser.translate.Language
import app.honya.browser.translate.LanguageDetector
import app.honya.browser.translate.LanguagePacks
import app.honya.browser.translate.MlKitTranslator
import app.honya.browser.translate.PageTranslator
import app.honya.browser.translate.TranslatorChoice
import app.honya.browser.translate.Translators
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HonyaViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private val _settings = MutableStateFlow<Settings?>(null)
    val hyModel = ModelStore(app, viewModelScope)
    private val geminiKey = GeminiKey(app)
    val apiKey = geminiKey.state

    /**
     * Null until the saved settings are read. An engine without its model or key cannot be in use, so ML Kit
     * is shown and used until it is back.
     */
    val settings = combine(_settings, hyModel.state, apiKey) { saved, model, key ->
        val canWork = when (saved?.translator) {
            TranslatorChoice.HyMt3 -> model == ModelState.Ready
            TranslatorChoice.Gemini -> key != null
            else -> true
        }
        if (canWork) saved else saved?.copy(translator = TranslatorChoice.MlKit)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val packs = LanguagePacks(app, viewModelScope)

    val hy = HyTranslator(app, viewModelScope) { hyModel.file }
    val gemini = GeminiTranslator({ apiKey.value?.value.orEmpty() })
    private val translators = Translators(MlKitTranslator(), hy, gemini)
    private val translator = PageTranslator(translators::pick)
    private val detector = LanguageDetector()
    private val pictures = PictureStore { WebSettings.getDefaultUserAgent(app) }
    private val comics = ComicTranslator(pictures, PictureReader(app.assets), translator, detector, translators::pickForScenes)

    // Nothing is written before the settings are read, because the reader may have switched it off.
    val history = ReadingHistory(app, viewModelScope) { _settings.value?.keepHistory == true }
    val bridge = PageBridge(viewModelScope, translator, detector, comics, pictures, history.watcher)

    val speedTest = SpeedTest(app, viewModelScope, hy)

    init {
        viewModelScope.launch { _settings.value = store.settings.first() }
        viewModelScope.launch {
            combine(settings.filterNotNull(), packs.states, ::Pair).collect { (settings, packs) ->
                translators.choice = settings.translator
                gemini.model = settings.geminiModel
                hy.choose(settings.translator == TranslatorChoice.HyMt3)
                bridge.update(settings, packs)
            }
        }
    }

    fun change(edit: (Settings) -> Settings) {
        val next = edit(_settings.value ?: return)
        _settings.value = next
        viewModelScope.launch { store.save(next) }
    }

    /** Called when the browser opens, so the first comic page does not wait for the reader to load. */
    fun prepareComics() {
        val current = settings.value ?: return
        if (!current.autoTranslate) return
        viewModelScope.launch { hy.warmUp() }
        if (!current.translateComics) return
        viewModelScope.launch {
            comics.warmUp(current.direction.source ?: Language.Japanese, current.readerChoice)
            if (current.direction.source == null) comics.warmUp(Language.English, current.readerChoice)
        }
    }

    /** Tries the key first, so a mistyped one is noticed here and not in the middle of a comic. */
    suspend fun saveApiKey(value: String): KeyCheck {
        val result = GeminiTranslator.check(value)
        if (result == KeyCheck.Works) {
            geminiKey.save(value)
            gemini.reset()
        }
        return result
    }

    fun useBuiltInApiKey() {
        geminiKey.clear()
        gemini.reset()
    }

    fun deleteModel() {
        // Saved as well, so a later download does not switch engines by itself.
        change { it.copy(translator = TranslatorChoice.MlKit) }
        hyModel.delete()
    }

    fun downloadPack(language: Language) = packs.download(language, _settings.value?.wifiOnly ?: true)
}
