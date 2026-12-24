package app.honya.browser.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.honya.browser.comics.ReaderChoice
import app.honya.browser.comics.ReadingDirection
import app.honya.browser.gemini.GeminiModel
import app.honya.browser.translate.Direction
import app.honya.browser.translate.Language
import app.honya.browser.translate.TranslatorChoice
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

enum class SearchEngine(val label: String, val prefix: String) {
    Google("Google", "https://www.google.com/search?q="),
    DuckDuckGo("DuckDuckGo", "https://duckduckgo.com/?q="),
    Bing("Bing", "https://www.bing.com/search?q="),
}

data class Settings(
    val direction: Direction = Direction(source = null, target = Language.Turkish),
    val autoTranslate: Boolean = true,
    val translateComics: Boolean = true,
    val readerChoice: ReaderChoice = ReaderChoice.Both,
    val readingDirection: ReadingDirection = ReadingDirection.Auto,
    val translator: TranslatorChoice = TranslatorChoice.MlKit,
    val geminiModel: GeminiModel = GeminiModel.Standard,
    val wifiOnly: Boolean = true,
    val searchEngine: SearchEngine = SearchEngine.Google,
    val theme: ThemeChoice = ThemeChoice.System,
    val keepHistory: Boolean = true,
)

class SettingsStore(context: Context) {
    private val store = context.applicationContext.dataStore

    val settings = store.data.map { saved ->
        val default = Settings()
        Settings(
            direction = Direction(
                source = Language.fromTag(saved[SOURCE]),
                target = Language.fromTag(saved[TARGET]) ?: default.direction.target,
            ),
            autoTranslate = saved[AUTO] ?: default.autoTranslate,
            translateComics = saved[COMICS] ?: default.translateComics,
            readerChoice = ReaderChoice.entries.firstOrNull { it.name == saved[READER] } ?: default.readerChoice,
            readingDirection = ReadingDirection.entries.firstOrNull { it.name == saved[READING_DIRECTION] } ?: default.readingDirection,
            translator = TranslatorChoice.entries.firstOrNull { it.name == saved[TRANSLATOR] } ?: default.translator,
            geminiModel = GeminiModel.entries.firstOrNull { it.name == saved[GEMINI_MODEL] } ?: default.geminiModel,
            wifiOnly = saved[WIFI_ONLY] ?: default.wifiOnly,
            searchEngine = SearchEngine.entries.firstOrNull { it.name == saved[SEARCH] } ?: default.searchEngine,
            theme = ThemeChoice.entries.firstOrNull { it.name == saved[THEME] } ?: default.theme,
            keepHistory = saved[HISTORY] ?: default.keepHistory,
        )
    }

    suspend fun save(settings: Settings) {
        store.edit {
            it[SOURCE] = settings.direction.source?.code.orEmpty()
            it[TARGET] = settings.direction.target.code
            it[AUTO] = settings.autoTranslate
            it[COMICS] = settings.translateComics
            it[READER] = settings.readerChoice.name
            it[READING_DIRECTION] = settings.readingDirection.name
            it[TRANSLATOR] = settings.translator.name
            it[GEMINI_MODEL] = settings.geminiModel.name
            it[WIFI_ONLY] = settings.wifiOnly
            it[SEARCH] = settings.searchEngine.name
            it[THEME] = settings.theme.name
            it[HISTORY] = settings.keepHistory
        }
    }

    private companion object {
        val SOURCE = stringPreferencesKey("source")
        val TARGET = stringPreferencesKey("target")
        val AUTO = booleanPreferencesKey("auto_translate")
        val COMICS = booleanPreferencesKey("translate_comics")
        val READER = stringPreferencesKey("comic_reader")
        val READING_DIRECTION = stringPreferencesKey("reading_direction")
        val TRANSLATOR = stringPreferencesKey("translator")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val SEARCH = stringPreferencesKey("search_engine")
        val THEME = stringPreferencesKey("theme")
        val HISTORY = booleanPreferencesKey("keep_history")
    }
}
