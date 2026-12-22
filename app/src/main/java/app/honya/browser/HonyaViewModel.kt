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
import app.honya.browser.translate.Language
import app.honya.browser.translate.LanguageDetector
import app.honya.browser.translate.LanguagePacks
import app.honya.browser.translate.MlKitTranslator
import app.honya.browser.translate.PageTranslator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class HonyaViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private val _settings = MutableStateFlow<Settings?>(null)

    /** Null until the saved settings are read. */
    val settings = _settings.asStateFlow()
    val packs = LanguagePacks(app, viewModelScope)

    private val translator = PageTranslator(MlKitTranslator())
    private val detector = LanguageDetector()
    private val pictures = PictureStore { WebSettings.getDefaultUserAgent(app) }
    private val comics = ComicTranslator(pictures, PictureReader(app.assets), translator, detector)
    val bridge = PageBridge(viewModelScope, translator, detector, comics, pictures)

    init {
        viewModelScope.launch { _settings.value = store.settings.first() }
        viewModelScope.launch {
            combine(settings.filterNotNull(), packs.states, ::Pair).collect { (settings, packs) ->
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
        val current = _settings.value ?: return
        if (!current.autoTranslate || !current.translateComics) return
        viewModelScope.launch {
            comics.warmUp(current.direction.source ?: Language.Japanese, current.readerChoice)
            if (current.direction.source == null) comics.warmUp(Language.English, current.readerChoice)
        }
    }

    fun downloadPack(language: Language) = packs.download(language, _settings.value?.wifiOnly ?: true)
}
