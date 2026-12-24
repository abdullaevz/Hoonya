package app.honya.browser.ui

import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.honya.browser.BuildConfig
import app.honya.browser.R
import app.honya.browser.comics.ReaderChoice
import app.honya.browser.comics.ReadingDirection
import app.honya.browser.data.AppLanguage
import app.honya.browser.data.AppLocale
import app.honya.browser.data.SearchEngine
import app.honya.browser.data.Settings
import app.honya.browser.data.ThemeChoice
import app.honya.browser.translate.Direction
import app.honya.browser.translate.Language
import app.honya.browser.translate.PackState

private enum class Picker { Source, Target, Search }

@get:StringRes
private val ReaderChoice.title
    get() = when (this) {
        ReaderChoice.Both -> R.string.reader_both
        ReaderChoice.MlKit -> R.string.reader_mlkit
        ReaderChoice.Paddle -> R.string.reader_paddle
    }

@get:StringRes
private val ReaderChoice.note
    get() = when (this) {
        ReaderChoice.Both -> R.string.reader_both_note
        ReaderChoice.MlKit -> R.string.reader_mlkit_note
        ReaderChoice.Paddle -> R.string.reader_paddle_note
    }

@get:StringRes
private val ReadingDirection.title
    get() = when (this) {
        ReadingDirection.Auto -> R.string.direction_auto
        ReadingDirection.RightToLeft -> R.string.direction_rtl
        ReadingDirection.LeftToRight -> R.string.direction_ltr
    }

@get:StringRes
private val ThemeChoice.title
    get() = when (this) {
        ThemeChoice.System -> R.string.theme_system
        ThemeChoice.Light -> R.string.theme_light
        ThemeChoice.Dark -> R.string.theme_dark
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    settings: Settings,
    packs: Map<Language, PackState>,
    onChange: ((Settings) -> Settings) -> Unit,
    onDownload: (Language) -> Unit,
    onDelete: (Language) -> Unit,
    onClearData: () -> Unit,
    onBack: () -> Unit,
    translators: @Composable () -> Unit,
) {
    var picker by remember { mutableStateOf<Picker?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val activity = LocalActivity.current
    val entering = remember { Animatable(1f) }
    val motion = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) { entering.animateTo(0f, motion) }

    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = entering.value * 40.dp.toPx()
                alpha = 1f - entering.value.coerceIn(0f, 1f)
            }
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp),
    ) {
        Row(Modifier.padding(top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton(
                onBack,
                Modifier.size(48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back_to_browser)) }
            Text(
                stringResource(R.string.tab_settings),
                Modifier.padding(start = 14.dp).semantics { heading() },
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.headlineLarge,
            )
        }
        DirectionPanel(
            direction = settings.direction,
            onSource = { picker = Picker.Source },
            onTarget = { picker = Picker.Target },
            onSwap = { onChange { it.copy(direction = it.direction.swapped()) } },
        )
        Group(Modifier.padding(top = 14.dp)) {
            SwitchRow(stringResource(R.string.auto_translate), stringResource(R.string.auto_translate_note), settings.autoTranslate, 0, 2) { on ->
                onChange { it.copy(autoTranslate = on) }
            }
            SwitchRow(stringResource(R.string.translate_comics), stringResource(R.string.translate_comics_note), settings.translateComics, 1, 2) { on ->
                onChange { it.copy(translateComics = on) }
            }
        }
        AnimatedVisibility(settings.translateComics) {
            Column {
                SectionTitle(stringResource(R.string.reading_direction))
                ConnectedChoice(ReadingDirection.entries, settings.readingDirection, { stringResource(it.title) }) { picked ->
                    onChange { it.copy(readingDirection = picked) }
                }
                if (settings.readingDirection == ReadingDirection.Auto) Hint(stringResource(R.string.direction_auto_note))
                SectionTitle(stringResource(R.string.reader))
                ConnectedChoice(ReaderChoice.entries, settings.readerChoice, { stringResource(it.title) }) { picked ->
                    onChange { it.copy(readerChoice = picked) }
                }
                Hint(stringResource(settings.readerChoice.note))
            }
        }

        SectionTitle(stringResource(R.string.engine_title))
        translators()

        SectionTitle(stringResource(R.string.packs))
        Packs(packs, onDownload, onDelete)
        SwitchRow(stringResource(R.string.wifi_only), null, settings.wifiOnly, 0, 1) { on -> onChange { it.copy(wifiOnly = on) } }

        SectionTitle(stringResource(R.string.theme))
        ConnectedChoice(ThemeChoice.entries, settings.theme, { stringResource(it.title) }) { picked -> onChange { it.copy(theme = picked) } }

        SectionTitle(stringResource(R.string.app_language))
        // The texts themselves know their language, so this is right even when the phone decided it.
        val shown = stringResource(R.string.language_code)
        ConnectedChoice(AppLanguage.entries, AppLanguage.entries.first { it.tag == shown }, { it.label }) { picked ->
            activity?.let { AppLocale.choose(it, picked) }
        }

        SectionTitle(stringResource(R.string.browsing))
        Group {
            ActionRow(stringResource(R.string.search_engine), settings.searchEngine.label, 0, 3) { picker = Picker.Search }
            SwitchRow(stringResource(R.string.keep_history), stringResource(R.string.keep_history_note), settings.keepHistory, 1, 3) { on ->
                onChange { it.copy(keepHistory = on) }
            }
            ActionRow(stringResource(R.string.clear_data), stringResource(R.string.clear_data_note), 2, 3) { confirmClear = true }
        }

        Text(
            stringResource(R.string.about, BuildConfig.VERSION_NAME),
            Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 28.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }

    when (picker) {
        Picker.Source -> ChoiceSheet(
            title = stringResource(R.string.choose_source),
            choices = listOf(null) + Language.entries,
            selected = settings.direction.source,
            label = { it?.nativeName ?: stringResource(R.string.detect_long) },
            onPick = { picked -> onChange { it.copy(direction = it.direction.withSource(picked)) } },
            onClose = { picker = null },
        )

        Picker.Target -> ChoiceSheet(
            title = stringResource(R.string.choose_target),
            choices = Language.entries,
            selected = settings.direction.target,
            label = { it.nativeName },
            onPick = { picked -> onChange { it.copy(direction = it.direction.withTarget(picked)) } },
            onClose = { picker = null },
        )

        Picker.Search -> ChoiceSheet(
            title = stringResource(R.string.search_engine),
            choices = SearchEngine.entries,
            selected = settings.searchEngine,
            label = { it.label },
            onPick = { picked -> onChange { it.copy(searchEngine = picked) } },
            onClose = { picker = null },
        )

        null -> Unit
    }

    if (confirmClear) {
        val cleared = stringResource(R.string.cleared)
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            text = { Text(stringResource(R.string.clear_data_confirm), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearData()
                    Toast.makeText(context, cleared, Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.clear), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** The one thing this app is about, so it gets the top of the screen. */
@Composable
private fun DirectionPanel(direction: Direction, onSource: () -> Unit, onTarget: () -> Unit, onSwap: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), colors.primaryContainer, colors.onPrimaryContainer) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            DirectionSide(stringResource(R.string.from), direction.source?.nativeName ?: stringResource(R.string.detect), Modifier.weight(1f), onSource)
            FilledIconButton(onSwap, Modifier.size(60.dp), enabled = direction.source != null, shape = RoundedCornerShape(20.dp)) {
                Icon(painterResource(R.drawable.ic_swap), stringResource(R.string.swap), Modifier.size(28.dp))
            }
            DirectionSide(stringResource(R.string.to), direction.target.nativeName, Modifier.weight(1f), onTarget)
        }
    }
}

@Composable
private fun DirectionSide(label: String, language: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            language,
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = MaterialTheme.typography.headlineMedium.fontSize),
        )
    }
}

/** Filled languages are on the phone. A tap downloads a missing one, or asks before removing one. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Packs(packs: Map<Language, PackState>, onDownload: (Language) -> Unit, onDelete: (Language) -> Unit) {
    var removing by remember { mutableStateOf<Language?>(null) }
    val colors = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Language.entries.forEach { language ->
            val state = packs[language] ?: PackState.Absent
            val isHere = state == PackState.BuiltIn || state == PackState.Ready
            val hasProblem = state == PackState.Failed || state == PackState.NeedsWifi
            val status = stringResource(
                when (state) {
                    PackState.BuiltIn -> R.string.pack_builtin
                    PackState.Absent -> R.string.pack_absent
                    PackState.Downloading -> R.string.pack_downloading
                    PackState.Ready -> R.string.pack_ready
                    PackState.Failed -> R.string.pack_failed
                    PackState.NeedsWifi -> R.string.pack_needs_wifi
                },
            )
            val action = when (state) {
                PackState.BuiltIn, PackState.Downloading -> language.nativeName
                PackState.Ready -> stringResource(R.string.pack_delete, language.nativeName)
                else -> stringResource(R.string.pack_download, language.nativeName)
            }
            ToggleButton(
                checked = isHere,
                onCheckedChange = {
                    when (state) {
                        PackState.BuiltIn, PackState.Downloading -> Unit
                        PackState.Ready -> removing = language
                        else -> onDownload(language)
                    }
                },
                modifier = Modifier.heightIn(min = 52.dp).semantics { contentDescription = action; stateDescription = status },
                shapes = SoftShapes,
                colors = ToggleButtonDefaults.colors(
                    containerColor = colors.surfaceContainerHighest,
                    contentColor = if (hasProblem) colors.error else colors.onSurface,
                ),
            ) {
                Text(language.nativeName, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.labelLarge)
                if (state == PackState.Downloading) CircularProgressIndicator(Modifier.size(18.dp), LocalContentColor.current, strokeWidth = 2.dp)
                else Icon(painterResource(if (isHere) R.drawable.ic_check else R.drawable.ic_download), null, Modifier.size(18.dp))
            }
        }
    }
    if (PackState.NeedsWifi in packs.values) Hint(stringResource(R.string.pack_needs_wifi), isError = true)
    if (PackState.Failed in packs.values) Hint(stringResource(R.string.pack_failed), isError = true)
    Hint(stringResource(R.string.packs_note))

    removing?.let { language ->
        AlertDialog(
            onDismissRequest = { removing = null },
            text = { Text(stringResource(R.string.pack_delete_confirm, language.nativeName), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton({ removing = null; onDelete(language) }) { Text(stringResource(R.string.remove), color = colors.error) }
            },
            dismissButton = { TextButton({ removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
