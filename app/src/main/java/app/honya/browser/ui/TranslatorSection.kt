package app.honya.browser.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honya.browser.R
import app.honya.browser.engine.ModelState
import app.honya.browser.engine.ModelStore
import app.honya.browser.engine.SpeedReport
import app.honya.browser.engine.SpeedTest
import app.honya.browser.engine.TestState
import app.honya.browser.engine.summaryOf
import app.honya.browser.gemini.ApiKey
import app.honya.browser.gemini.GeminiModel
import app.honya.browser.gemini.KeyCheck
import app.honya.browser.gemini.PageTiming
import app.honya.browser.translate.TranslatorChoice
import kotlinx.coroutines.delay
import java.util.Locale

/** Every translation engine as one card. The filled one is in use, and what belongs to an engine lies below it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TranslatorSection(
    selected: TranslatorChoice,
    store: ModelStore,
    test: SpeedTest,
    wifiOnly: Boolean,
    onSelect: (TranslatorChoice) -> Unit,
    onDeleteModel: () -> Unit,
    apiKey: ApiKey?,
    onSaveKey: suspend (String) -> KeyCheck,
    onUseBuiltInKey: () -> Unit,
    geminiModel: GeminiModel,
    onGeminiModel: (GeminiModel) -> Unit,
    geminiTiming: PageTiming?,
) = Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val state by store.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDownload by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showTest by rememberSaveable { mutableStateOf(false) }
    val size = Formatter.formatShortFileSize(context, ModelStore.SIZE)

    EngineCard(TranslatorChoice.MlKit, R.drawable.ic_engine_fast, selected, stringResource(R.string.engine_mlkit_note), onClick = { onSelect(TranslatorChoice.MlKit) })

    val note = when (val now = state) {
        ModelState.Unsupported -> stringResource(R.string.hy_unsupported)
        ModelState.Absent -> stringResource(R.string.engine_hy_note) + "\n" + stringResource(R.string.hy_absent, size)
        is ModelState.Downloading ->
            if (now.waiting) stringResource(R.string.hy_waiting) else stringResource(R.string.hy_downloading, (now.share * 100).toInt(), size)
        ModelState.Checking -> stringResource(R.string.hy_checking)
        ModelState.Ready -> stringResource(R.string.engine_hy_note)
        is ModelState.Failed -> stringResource(
            when (now.reason) {
                ModelState.Reason.Network -> R.string.pack_failed
                ModelState.Reason.Space -> R.string.hy_no_space
                ModelState.Reason.Damaged -> R.string.hy_damaged
            },
        )
    }
    val canDownload = state == ModelState.Absent || state is ModelState.Failed
    EngineCard(
        TranslatorChoice.HyMt3, R.drawable.ic_engine_model, selected, note,
        noteIsError = state is ModelState.Failed,
        enabled = state != ModelState.Unsupported,
        // It cannot be chosen before it is on the phone, so the first tap offers the download.
        onClick = { if (canDownload) confirmDownload = true else if (state == ModelState.Ready) onSelect(TranslatorChoice.HyMt3) },
    ) {
        if (canDownload) Icon(painterResource(R.drawable.ic_download), stringResource(R.string.pack_download, "Hy-MT3"))
    }
    val now = state
    if (now is ModelState.Downloading || now == ModelState.Checking) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (now is ModelState.Downloading && !now.waiting) LinearWavyProgressIndicator({ now.share }, Modifier.weight(1f))
            else LinearWavyProgressIndicator(Modifier.weight(1f))
            if (now is ModelState.Downloading) TextButton(store::cancel, Modifier.padding(start = 8.dp)) { Text(stringResource(R.string.cancel)) }
        }
    }
    if (now == ModelState.Ready) Group {
        ActionRow(stringResource(R.string.test_title), stringResource(R.string.test_note), 0, 2) { showTest = true }
        ActionRow(stringResource(R.string.pack_delete, "Hy-MT3"), size, 1, 2) { confirmDelete = true }
    }

    GeminiRows(selected, apiKey, onSelect, onSaveKey, onUseBuiltInKey, geminiModel, onGeminiModel, geminiTiming)

    if (confirmDownload) {
        AlertDialog(
            onDismissRequest = { confirmDownload = false },
            text = {
                val warning = if (store.isMemoryTight) "\n\n" + stringResource(R.string.hy_memory_warning) else ""
                Text(stringResource(R.string.hy_download_confirm, size) + warning, style = MaterialTheme.typography.bodyLarge)
            },
            confirmButton = {
                TextButton({ confirmDownload = false; store.download(wifiOnly) }) { Text(stringResource(R.string.download)) }
            },
            dismissButton = { TextButton({ confirmDownload = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text(stringResource(R.string.hy_delete_confirm, size), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton({ confirmDelete = false; onDeleteModel() }) {
                    Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (showTest) TestSheet(store, test) { test.clear(); showTest = false }
}

@Composable
internal fun EngineCard(
    engine: TranslatorChoice,
    @DrawableRes icon: Int,
    selected: TranslatorChoice,
    note: String,
    noteIsError: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    action: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val isPicked = engine == selected
    val corner by animateDpAsState(if (isPicked) 40.dp else 24.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "corner")
    val container by animateColorAsState(if (isPicked) colors.picked else colors.surfaceContainerLowest, label = "container")
    val content by animateColorAsState(if (isPicked) colors.onPicked else colors.onSurface, label = "content")
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            .selectable(isPicked, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .heightIn(min = 80.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(icon)
        Column(Modifier.weight(1f)) {
            Text(engine.title, color = content, style = MaterialTheme.typography.titleSmall)
            Text(note, color = if (noteIsError) colors.error else content, style = MaterialTheme.typography.bodyMedium)
        }
        CompositionLocalProvider(LocalContentColor provides content) { action() }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TestSheet(store: ModelStore, test: SpeedTest, onClose: () -> Unit) {
    val state by test.state.collectAsStateWithLifecycle()
    val running = state is TestState.Loading || state is TestState.Running
    // A stray swipe must not throw away five minutes of measuring.
    // The rule must stay the same object: with a new one Compose replaces the open sheet by a hidden
    // one, which still covers the screen and swallows every touch.
    val isRunning = rememberUpdatedState(running)
    val mayMove = remember { { to: SheetValue -> to != SheetValue.Hidden || !isRunning.value } }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = mayMove)

    val view = LocalView.current
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }

    ModalBottomSheet(onDismissRequest = { if (!running) onClose() }, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.test_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            when (val now = state) {
                TestState.Idle -> Intro(test) { store.file?.let(test::start) }
                is TestState.Loading -> {
                    Note(stringResource(R.string.test_loading))
                    if (now.share == 0f) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
                    else LinearWavyProgressIndicator({ now.share }, Modifier.fillMaxWidth().padding(vertical = 16.dp))
                    OutlinedButton(test::stop) { Text(stringResource(R.string.stop_test)) }
                }
                is TestState.Running -> {
                    Text(
                        now.balloonSeconds?.let { stringResource(R.string.test_seconds, decimal(it)) } ?: "…",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Note(stringResource(R.string.test_running, clock(now.passed), clock(now.total), decimal(now.temperature.toDouble())))
                    LinearWavyProgressIndicator({ now.passed.toFloat() / now.total }, Modifier.fillMaxWidth().padding(vertical = 16.dp))
                    OutlinedButton(test::stop) { Text(stringResource(R.string.stop_test)) }
                }
                is TestState.Interrupted -> {
                    Text(
                        stringResource(if (now.closed) R.string.test_closed else R.string.test_interrupted),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row {
                        now.summary?.let { summary ->
                            Button({ copy(view.context, summary) }) { Text(stringResource(R.string.test_copy)) }
                            Spacer(Modifier.size(8.dp))
                        }
                        TextButton(test::clear) { Text(stringResource(R.string.test_again)) }
                    }
                }
                is TestState.Failed -> {
                    Text(stringResource(R.string.test_failed, now.message), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(16.dp))
                    Button(test::clear) { Text(stringResource(R.string.test_again)) }
                }
                is TestState.Done -> Result(now.report, onAgain = test::clear)
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun Intro(test: SpeedTest, onStart: () -> Unit) {
    var plugged by remember { mutableStateOf(test.readBattery().isPlugged) }
    LaunchedEffect(Unit) {
        while (true) {
            plugged = test.readBattery().isPlugged
            delay(1000)
        }
    }
    Note(stringResource(R.string.test_intro))
    if (plugged) {
        Text(
            stringResource(R.string.test_unplug),
            Modifier.padding(top = 12.dp),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    Spacer(Modifier.height(16.dp))
    Button(onStart, enabled = !plugged) { Text(stringResource(R.string.test_start)) }
}

@Composable
private fun Result(report: SpeedReport, onAgain: () -> Unit) {
    val context = LocalContext.current
    Text(stringResource(R.string.test_seconds, decimal(report.balloonSeconds)), style = MaterialTheme.typography.headlineMedium)
    if (report.isPartial) {
        Text(
            stringResource(R.string.test_partial, clock((report.minutes * 60).toInt())),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge,
        )
    }
    if (report.stoppedByHeat) {
        Text(stringResource(R.string.test_heat), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
    }
    Spacer(Modifier.height(12.dp))
    Figure(R.string.figure_page, stringResource(R.string.seconds, decimal(report.pageSeconds)))
    Figure(R.string.figure_slowdown, stringResource(R.string.seconds_from_to, decimal(report.firstMinute), decimal(report.lastMinute)))
    Figure(R.string.figure_temperature, "${decimal(report.before.temperature.toDouble())} → ${decimal(report.hottest.toDouble())} °C")
    Figure(
        R.string.figure_battery,
        "${report.before.percent}% → ${report.after.percent}%" + (report.usedCharge?.let { ", ${it.toInt()} mAh" } ?: ""),
    )
    Figure(R.string.figure_memory, "${report.memoryMb} MB")
    Figure(R.string.figure_loading, stringResource(R.string.seconds, decimal(report.loadSeconds)))
    Spacer(Modifier.height(16.dp))
    Row {
        Button({ copy(context, summaryOf(report)) }) { Text(stringResource(R.string.test_copy)) }
        Spacer(Modifier.size(8.dp))
        TextButton(onAgain) { Text(stringResource(R.string.test_again)) }
    }
    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.test_samples), style = MaterialTheme.typography.titleMedium)
    report.sample.forEach { (original, translated) ->
        Note(original, Modifier.padding(top = 10.dp))
        Text(translated, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Figure(label: Int, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text(stringResource(label), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    Text(value, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

private fun copy(context: Context, text: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Hoonya", text))

private fun decimal(value: Double) = String.format(Locale.getDefault(), "%.1f", value)
private fun clock(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)
