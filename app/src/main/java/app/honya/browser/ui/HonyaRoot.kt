package app.honya.browser.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honya.browser.HonyaViewModel
import app.honya.browser.R
import app.honya.browser.browser.BrowserController

enum class Tab(@StringRes val label: Int, @DrawableRes val icon: Int) {
    Settings(R.string.tab_settings, R.drawable.ic_settings),
    Browser(R.string.tab_browser, R.drawable.ic_browse),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HonyaRoot(model: HonyaViewModel, browser: Lazy<BrowserController>) {
    var tab by rememberSaveable { mutableStateOf(Tab.Settings) }
    val settings by model.settings.collectAsStateWithLifecycle()
    val packs by model.packs.states.collectAsStateWithLifecycle()
    val apiKey by model.apiKey.collectAsStateWithLifecycle()
    val timing by model.gemini.timing.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val current = settings ?: return@Box
            when (tab) {
                Tab.Settings -> SettingsScreen(
                    settings = current,
                    packs = packs,
                    onChange = model::change,
                    onDownload = model::downloadPack,
                    onDelete = model.packs::delete,
                    onClearData = { browser.value.clearData() },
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

                Tab.Browser -> {
                    LaunchedEffect(Unit) { model.prepareComics() }
                    BrowserScreen(
                    browser = browser.value,
                    bridge = model.bridge,
                    resting = model.hy.rest,
                    geminiProblem = model.gemini.problem,
                    settings = current,
                    packs = packs,
                    onChange = model::change,
                    onDownload = model::downloadPack,
                    onLeave = { tab = Tab.Settings },
                )
                }
            }
        }
        if (!WindowInsets.isImeVisible) TabBar(tab, onSelect = { tab = it })
    }
}

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup()) {
            Tab.entries.forEach { tab ->
                TabItem(tab, tab == selected, Modifier.weight(1f)) { onSelect(tab) }
            }
        }
    }
}

@Composable
private fun TabItem(tab: Tab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(if (selected) colors.primary else colors.onSurfaceVariant, label = "tab")
    Row(
        modifier
            .height(60.dp)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .drawBehind {
                // A bookmark ribbon hangs from the top edge of the open tab. That edge itself stays
                // free, because the browser draws its translation line there.
                if (!selected) return@drawBehind
                val left = 20.dp.toPx()
                val width = 10.dp.toPx()
                val length = 20.dp.toPx()
                val notch = 5.dp.toPx()
                val ribbon = Path().apply {
                    moveTo(left, 0f)
                    lineTo(left + width, 0f)
                    lineTo(left + width, length)
                    lineTo(left + width / 2, length - notch)
                    lineTo(left, length)
                    close()
                }
                drawPath(ribbon, colors.primary)
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(tab.icon), null, Modifier.size(22.dp), tint)
        Box(Modifier.width(8.dp))
        Text(stringResource(tab.label), color = tint, style = MaterialTheme.typography.labelLarge)
    }
}
