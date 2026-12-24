package app.honya.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honya.browser.HonyaViewModel
import app.honya.browser.browser.BrowserController

/** The browser is home. The settings open over it and lead back to the same page. */
@Composable
fun HonyaRoot(model: HonyaViewModel, browser: BrowserController) {
    var showsSettings by rememberSaveable { mutableStateOf(false) }
    val settings by model.settings.collectAsStateWithLifecycle()
    val packs by model.packs.states.collectAsStateWithLifecycle()
    val apiKey by model.apiKey.collectAsStateWithLifecycle()
    val history by model.history.list.collectAsStateWithLifecycle()
    val icons by model.history.icons.collectAsStateWithLifecycle()
    val timing by model.gemini.timing.collectAsStateWithLifecycle()

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        val current = settings ?: return@Box
        if (showsSettings) {
            BackHandler { showsSettings = false }
            SettingsScreen(
                settings = current,
                packs = packs,
                onChange = model::change,
                onDownload = model::downloadPack,
                onDelete = model.packs::delete,
                onClearData = { browser.clearData(); model.history.clear() },
                onBack = { showsSettings = false },
                translators = {
                    TranslatorSection(
                        selected = current.translator,
                        store = model.hyModel,
                        test = model.speedTest,
                        wifiOnly = current.wifiOnly,
                        onSelect = { picked -> model.change { it.copy(translator = picked) } },
                        onDeleteModel = model::deleteModel,
                        apiKey = apiKey,
                        onSaveKey = model::saveApiKey,
                        onUseBuiltInKey = model::useBuiltInApiKey,
                        geminiModel = current.geminiModel,
                        onGeminiModel = { picked -> model.change { it.copy(geminiModel = picked) } },
                        geminiTiming = timing,
                    )
                },
            )
        } else {
            // The start page needs none of this, and loading it takes a lot of memory.
            LaunchedEffect(browser.showsPage) { if (browser.showsPage) model.prepareComics() }
            BrowserScreen(
                browser = browser,
                bridge = model.bridge,
                resting = model.hy.rest,
                geminiProblem = model.gemini.problem,
                modelSwitch = model.gemini.switch,
                onSwitchSeen = model.gemini::dismissSwitch,
                settings = current,
                packs = packs,
                onChange = model::change,
                onDownload = model::downloadPack,
                onSettings = { showsSettings = true },
                history = history,
                icons = icons,
                onRemove = model.history::remove,
                onRestore = model.history::restore,
            )
        }
    }
}
