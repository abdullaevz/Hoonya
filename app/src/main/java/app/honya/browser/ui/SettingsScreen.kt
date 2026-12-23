package app.honya.browser.ui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.honya.browser.BuildConfig
import app.honya.browser.R
import app.honya.browser.comics.ReaderChoice
import app.honya.browser.comics.ReadingDirection
import app.honya.browser.data.SearchEngine
import app.honya.browser.data.Settings
import app.honya.browser.translate.Direction
import app.honya.browser.translate.Language
import app.honya.browser.translate.PackState

private enum class Picker { Source, Target, Reader, Direction, Search }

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

private val Edge = 20.dp

@Composable
fun SettingsScreen(
    settings: Settings,
    packs: Map<Language, PackState>,
    onChange: ((Settings) -> Settings) -> Unit,
    onDownload: (Language) -> Unit,
    onDelete: (Language) -> Unit,
    onClearData: () -> Unit,
    translators: @Composable () -> Unit,
) {
    var picker by remember { mutableStateOf<Picker?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        DirectionPanel(
            direction = settings.direction,
            onSource = { picker = Picker.Source },
            onTarget = { picker = Picker.Target },
            onSwap = { onChange { it.copy(direction = it.direction.swapped()) } },
        )
        SwitchRow(
            title = stringResource(R.string.auto_translate),
            note = stringResource(R.string.auto_translate_note),
            checked = settings.autoTranslate,
            onChange = { on -> onChange { it.copy(autoTranslate = on) } },
            modifier = Modifier.padding(top = 8.dp),
        )
        SwitchRow(
            title = stringResource(R.string.translate_comics),
            note = stringResource(R.string.translate_comics_note),
            checked = settings.translateComics,
            onChange = { on -> onChange { it.copy(translateComics = on) } },
        )
        if (settings.translateComics) {
            ActionRow(stringResource(R.string.reader), stringResource(settings.readerChoice.title)) { picker = Picker.Reader }
            ActionRow(stringResource(R.string.reading_direction), stringResource(settings.readingDirection.title)) { picker = Picker.Direction }
        }

        SectionTitle(stringResource(R.string.engine_title))
        translators()

        SectionTitle(stringResource(R.string.packs))
        Text(
            stringResource(R.string.packs_note),
            Modifier.padding(start = Edge, end = Edge, bottom = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Language.entries.forEach { language ->
            PackRow(language, packs[language] ?: PackState.Absent, { onDownload(language) }, { onDelete(language) })
        }
        SwitchRow(
            title = stringResource(R.string.wifi_only),
            checked = settings.wifiOnly,
            onChange = { on -> onChange { it.copy(wifiOnly = on) } },
        )

        SectionTitle(stringResource(R.string.browsing))
        ActionRow(stringResource(R.string.search_engine), settings.searchEngine.label) { picker = Picker.Search }
        ActionRow(stringResource(R.string.clear_data), stringResource(R.string.clear_data_note)) { confirmClear = true }

        Text(
            stringResource(R.string.about, BuildConfig.VERSION_NAME),
            Modifier.padding(horizontal = Edge, vertical = 28.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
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

        Picker.Reader -> ChoiceSheet(
            title = stringResource(R.string.reader),
            choices = ReaderChoice.entries,
            selected = settings.readerChoice,
            label = { stringResource(it.title) },
            note = { stringResource(it.note) },
            onPick = { picked -> onChange { it.copy(readerChoice = picked) } },
            onClose = { picker = null },
        )

        Picker.Direction -> ChoiceSheet(
            title = stringResource(R.string.reading_direction),
            choices = ReadingDirection.entries,
            selected = settings.readingDirection,
            label = { stringResource(it.title) },
            note = { if (it == ReadingDirection.Auto) stringResource(R.string.direction_auto_note) else null },
            onPick = { picked -> onChange { it.copy(readingDirection = picked) } },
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

/** The one thing this app is about, so it gets the top of the screen and the only block of color. */
@Composable
private fun DirectionPanel(direction: Direction, onSource: () -> Unit, onTarget: () -> Unit, onSwap: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.primaryContainer)
            .statusBarsPadding()
            .padding(top = 12.dp, bottom = 12.dp),
    ) {
        DirectionLine(
            stringResource(R.string.from),
            direction.source?.nativeName ?: stringResource(R.string.detect),
            onSource,
        )
        Row(
            Modifier.fillMaxWidth().padding(start = Edge, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).height(1.dp).background(colors.onPrimaryContainer.copy(alpha = 0.25f)))
            IconButton(onClick = onSwap, enabled = direction.source != null) {
                Icon(
                    painterResource(R.drawable.ic_swap),
                    stringResource(R.string.swap),
                    tint = colors.onPrimaryContainer.copy(alpha = if (direction.source != null) 1f else 0.35f),
                )
            }
        }
        DirectionLine(stringResource(R.string.to), direction.target.nativeName, onTarget)
    }
}

@Composable
private fun DirectionLine(label: String, language: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Edge, vertical = 8.dp),
    ) {
        Text(label, color = colors.onPrimaryContainer.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
        Text(language, color = colors.onPrimaryContainer, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(start = Edge, end = Edge, top = 28.dp, bottom = 4.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
internal fun RowText(title: String, note: String?, modifier: Modifier = Modifier, noteIsError: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        Text(title, color = colors.onBackground, style = MaterialTheme.typography.bodyLarge)
        if (note != null) {
            Text(
                note,
                color = if (noteIsError) colors.error else colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 60.dp)
            .padding(horizontal = Edge, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(title, note, Modifier.weight(1f).padding(end = 16.dp))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
internal fun ActionRow(title: String, note: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = Edge, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) { RowText(title, note) }
}

@Composable
private fun PackRow(language: Language, state: PackState, onDownload: () -> Unit, onDelete: () -> Unit) {
    val note = when (state) {
        PackState.BuiltIn -> R.string.pack_builtin
        PackState.Absent -> R.string.pack_absent
        PackState.Downloading -> R.string.pack_downloading
        PackState.Ready -> R.string.pack_ready
        PackState.Failed -> R.string.pack_failed
        PackState.NeedsWifi -> R.string.pack_needs_wifi
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = Edge, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(
            language.nativeName,
            stringResource(note),
            Modifier.weight(1f).padding(vertical = 8.dp),
            noteIsError = state == PackState.Failed || state == PackState.NeedsWifi,
        )
        when (state) {
            PackState.BuiltIn -> Unit
            PackState.Downloading -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }

            PackState.Ready -> IconButton(onDelete) {
                Icon(
                    painterResource(R.drawable.ic_delete),
                    stringResource(R.string.pack_delete, language.nativeName),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> IconButton(onDownload) {
                Icon(
                    painterResource(R.drawable.ic_download),
                    stringResource(R.string.pack_download, language.nativeName),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> ChoiceSheet(
    title: String,
    choices: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onPick: (T) -> Unit,
    onClose: () -> Unit,
    note: (@Composable (T) -> String?)? = null,
) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Text(
                title,
                Modifier.padding(PaddingValues(start = 24.dp, end = 24.dp, bottom = 8.dp)).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            choices.forEach { choice ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(choice == selected, role = Role.RadioButton) {
                            onPick(choice)
                            onClose()
                        }
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RowText(label(choice), note?.invoke(choice), Modifier.weight(1f).padding(vertical = 8.dp))
                    if (choice == selected) {
                        Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}
