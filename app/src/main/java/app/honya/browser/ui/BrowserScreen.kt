package app.honya.browser.ui

import android.content.Context
import android.graphics.Bitmap
import android.text.format.DateUtils
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honya.browser.R
import app.honya.browser.browser.BrowserController
import app.honya.browser.browser.ComicTrouble
import app.honya.browser.browser.PageBridge
import app.honya.browser.browser.PageFailure
import app.honya.browser.browser.PageProblem
import app.honya.browser.browser.PageStatus
import app.honya.browser.browser.resolveAddress
import app.honya.browser.data.Settings
import app.honya.browser.engine.Rest
import app.honya.browser.gemini.GeminiProblem
import app.honya.browser.gemini.LimitKind
import app.honya.browser.gemini.ModelSwitch
import app.honya.browser.history.Reading
import app.honya.browser.translate.Language
import app.honya.browser.translate.PackState
import app.honya.browser.translate.TranslatorChoice
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MOST_ROWS = 8

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BrowserScreen(
    browser: BrowserController,
    bridge: PageBridge,
    resting: StateFlow<Rest?>,
    geminiProblem: StateFlow<GeminiProblem?>,
    modelSwitch: StateFlow<ModelSwitch?>,
    onSwitchSeen: () -> Unit,
    settings: Settings,
    packs: Map<Language, PackState>,
    onChange: ((Settings) -> Settings) -> Unit,
    onDownload: (Language) -> Unit,
    onSettings: () -> Unit,
    history: List<Reading>?,
    icons: Map<String, Bitmap>,
    onRemove: (Reading) -> Unit,
    onRestore: (Reading) -> Unit,
) {
    val status by bridge.status.collectAsStateWithLifecycle()
    val progress by bridge.progress.collectAsStateWithLifecycle()
    val trouble by bridge.trouble.collectAsStateWithLifecycle()
    val rest by resting.collectAsStateWithLifecycle()
    val problem by geminiProblem.collectAsStateWithLifecycle()
    val switch by modelSwitch.collectAsStateWithLifecycle()
    val messages = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val removed = stringResource(R.string.history_removed)
    val undo = stringResource(R.string.undo)
    // On the start page the phone's own back gesture leaves the app.
    BackHandler(browser.showsPage) { browser.goBack() }

    Box(Modifier.fillMaxSize().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(browser, status, settings, onSettings)
            if (browser.showsPage) {
                ProgressLine(progress.takeIf { status is PageStatus.Translating }, browser.progress)
                val failure = browser.failure
                val isGemini = settings.translator == TranslatorChoice.Gemini
                val note = noteOf(browser.canTranslate, status, trouble, rest, problem.takeIf { isGemini }, switch.takeIf { isGemini }, packs)
                // A page that failed has a card of its own.
                if (failure == null) Notice(note, packs, isGemini && note is Note.NeedsPacks, onDownload, onSwitchSeen)
                if (failure == null) Page(browser, Modifier.weight(1f)) else FailedPage(failure, browser, Modifier.weight(1f))
            } else {
                // Until the list is read, an empty one must not be claimed.
                if (history != null) StartPage(history, icons, onOpen = browser::open) { reading ->
                    onRemove(reading)
                    scope.launch {
                        messages.currentSnackbarData?.dismiss()
                        if (messages.showSnackbar(removed, undo, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) onRestore(reading)
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = !WindowInsets.isImeVisible && !(browser.showsPage && browser.failure == null && browser.isReadingOn),
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it * 2 } + fadeIn(),
            exit = slideOutVertically { it * 2 } + fadeOut(),
        ) { Toolbar(browser.showsPage, settings, onChange, onSettings) }
        // Above the floating bar.
        if (!browser.showsPage) SnackbarHost(messages, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp)) { Snackbar(it, shape = RoundedCornerShape(20.dp)) }
    }
}

/** Floats over the page: the original or the translation, and the way to the settings. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Toolbar(showsPage: Boolean, settings: Settings, onChange: ((Settings) -> Settings) -> Unit, onSettings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    HorizontalFloatingToolbar(
        expanded = true,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 16.dp).height(64.dp),
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = colors.primaryContainer,
            toolbarContentColor = colors.onPrimaryContainer,
        ),
        expandedShadowElevation = 4.dp,
    ) {
        if (showsPage) {
            Row(Modifier.weight(1f, fill = false).selectableGroup(), Arrangement.spacedBy(3.dp)) {
                listOf(false to stringResource(R.string.original), true to settings.direction.target.nativeName).forEach { (translated, label) ->
                    ToggleButton(
                        checked = settings.autoTranslate == translated,
                        onCheckedChange = { onChange { it.copy(autoTranslate = translated) } },
                        modifier = Modifier.heightIn(min = 52.dp).semantics { role = Role.RadioButton },
                        shapes = SoftShapes,
                        colors = ToggleButtonDefaults.colors(containerColor = Color.Transparent, contentColor = colors.onPrimaryContainer),
                        contentPadding = PaddingValues(horizontal = 18.dp),
                    ) { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        } else {
            val from = settings.direction.source?.nativeName ?: stringResource(R.string.detected)
            Text(
                "$from → ${settings.direction.target.nativeName}",
                Modifier.weight(1f, fill = false).align(Alignment.CenterVertically).padding(start = 14.dp, end = 10.dp),
                style = MaterialTheme.typography.labelLarge,
                // The bar has one line, also with very large text.
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = MaterialTheme.typography.labelMedium.fontSize, maxFontSize = MaterialTheme.typography.labelLarge.fontSize),
            )
        }
        IconButton(onSettings) { Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.tab_settings)) }
    }
}

@Composable
private fun Page(browser: BrowserController, modifier: Modifier) {
    DisposableEffect(browser.webView) {
        browser.onResume()
        onDispose { browser.onPause() }
    }
    key(browser.webView) {
        AndroidView(
            factory = {
                browser.webView.also { page ->
                    (page.parent as? ViewGroup)?.removeView(page)
                    // Otherwise focus falls back to the address field and the keyboard stays open.
                    page.post { page.requestFocus() }
                }
            },
            // Without clipping, a page that is still loading paints over the address bar.
            modifier = modifier.fillMaxWidth().clipToBounds(),
        )
    }
}

/** Fills a screen that has nothing else to show: an icon, a title and what to do. */
@Composable
private fun MessageCard(@DrawableRes icon: Int, title: String, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerLowest, RoundedCornerShape(36.dp))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Badge(icon)
        Text(title, Modifier.semantics { heading() }, color = colors.onSurface, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}

/** Says in plain words why the page did not open, and offers the two ways out. */
@Composable
private fun FailedPage(failure: PageFailure, browser: BrowserController, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val site = failure.url.toUri().host?.removePrefix("www.") ?: failure.url
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 110.dp)) {
        val hasStopped = failure.problem == PageProblem.Crashed || failure.problem == PageProblem.OutOfMemory
        val title = when {
            hasStopped -> R.string.page_stopped_title
            failure.problem == PageProblem.Offline -> R.string.page_offline_title
            else -> R.string.page_failed_title
        }
        MessageCard(R.drawable.ic_globe, stringResource(title)) {
            Text(
                when (failure.problem) {
                    PageProblem.Offline -> stringResource(R.string.page_offline)
                    PageProblem.NotFound -> stringResource(R.string.page_not_found, site)
                    PageProblem.NoAnswer -> stringResource(R.string.page_no_answer, site)
                    PageProblem.TooSlow -> stringResource(R.string.page_too_slow, site)
                    PageProblem.Insecure -> stringResource(R.string.page_insecure, site)
                    PageProblem.Other -> stringResource(R.string.page_failed, site)
                    PageProblem.Crashed -> stringResource(R.string.page_crashed, site)
                    PageProblem.OutOfMemory -> stringResource(R.string.page_out_of_memory)
                },
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
            // Comic sites often send the reader to an ad, and those addresses are often dead.
            if (failure.problem == PageProblem.NotFound || failure.problem == PageProblem.NoAnswer) {
                Text(stringResource(R.string.page_failed_ad), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasStopped) {
                    Button(browser::reload) { Text(stringResource(R.string.open_again)) }
                    TextButton({ browser.goBack() }) { Text(stringResource(R.string.back)) }
                } else {
                    Button({ browser.goBack() }) { Text(stringResource(R.string.back)) }
                    TextButton(browser::reload) { Text(stringResource(R.string.try_again)) }
                }
            }
        }
        if (failure.detail.isNotEmpty()) Hint(failure.detail)
    }
}

/**
 * One wavy line for both jobs. It shows the translation as soon as there is one, and until then the
 * loading page. A full line means the translation is finished.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProgressLine(translated: Float?, loaded: Int) {
    val share = translated ?: (loaded / 100f).takeIf { loaded < 100 }
    val label = stringResource(
        when {
            translated == null -> R.string.page_loading
            translated == 1f -> R.string.translation_done
            else -> R.string.translation_running
        },
    )
    // A first sliver shows that work has begun, because a large model needs a few seconds to load.
    val filled by animateFloatAsState(share?.coerceAtLeast(0.03f) ?: 0f, tween(300), label = "progress")
    Box(Modifier.fillMaxWidth().height(14.dp).padding(horizontal = 12.dp), Alignment.Center) {
        if (share != null) LinearWavyProgressIndicator({ filled }, Modifier.fillMaxWidth().semantics { contentDescription = label })
    }
}

@Composable
private fun TopBar(browser: BrowserController, status: PageStatus, settings: Settings, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = if (browser.showsPage) 6.dp else 12.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AddressField(
            address = browser.url.takeIf { browser.showsPage },
            loading = browser.showsPage && browser.progress < 100,
            onGo = { text ->
                resolveAddress(text, settings.searchEngine)?.let {
                    browser.open(it)
                    browser.webView.requestFocus()
                }
            },
            onReload = browser::reload,
            onStop = browser::stop,
            modifier = Modifier.weight(1f),
        )
        if (browser.showsPage) {
            Spacer(Modifier.width(4.dp))
            PageMenu(browser, (status as? PageStatus.Translating)?.from ?: settings.direction.source, settings.direction.target, onSettings)
        }
    }
}

@Composable
private fun AddressField(
    address: String?,
    loading: Boolean,
    onGo: (String) -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue()) }

    // While reading, the site name is enough. The full address appears for editing.
    LaunchedEffect(address, focused) {
        field = if (focused) {
            val full = address.orEmpty()
            TextFieldValue(full, TextRange(0, full.length))
        } else {
            TextFieldValue(address?.toUri()?.host?.removePrefix("www.").orEmpty())
        }
    }

    Row(
        modifier
            .height(56.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainerLowest)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.padding(end = 12.dp), colors.onSurface)
        val hint = stringResource(R.string.address_hint)
        BasicTextField(
            value = field,
            onValueChange = { field = it },
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = hint },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = {
                val text = field.text
                focus.clearFocus()
                keyboard?.hide()
                onGo(text)
            }),
            decorationBox = { input ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (field.text.isEmpty()) {
                        Text(
                            hint,
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    input()
                }
            },
        )
        when {
            focused && field.text.isNotEmpty() ->
                BarButton(R.drawable.ic_close, R.string.clear_address) { field = TextFieldValue() }

            focused || address == null -> Unit
            loading -> BarButton(R.drawable.ic_close, R.string.stop, onStop)
            else -> BarButton(R.drawable.ic_reload, R.string.reload, onReload)
        }
    }
}

@Composable
private fun BarButton(icon: Int, label: Int, onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(
            painterResource(icon),
            stringResource(label),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** [from] is null while the language of the page is not known. */
@Composable
private fun PageMenu(browser: BrowserController, from: Language?, to: Language, onSettings: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box {
        IconButton({ open = true }) {
            Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more), tint = colors.onSurface)
        }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(16.dp), containerColor = colors.surfaceContainer) {
            @Composable
            fun item(label: String, icon: Int, enabled: Boolean = true, action: () -> Unit) = DropdownMenuItem(
                text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(painterResource(icon), null) },
                onClick = { open = false; action() },
                enabled = enabled,
            )
            item("${from?.nativeName ?: stringResource(R.string.detected)} → ${to.nativeName}", R.drawable.ic_swap, action = onSettings)
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = colors.outlineVariant)
            item(stringResource(R.string.forward), R.drawable.ic_forward, browser.canGoForward, browser::goForward)
            item(stringResource(R.string.start_page), R.drawable.ic_browse, action = browser::goToStart)
            item(stringResource(R.string.share), R.drawable.ic_share, action = browser::share)
            item(stringResource(R.string.open_elsewhere), R.drawable.ic_globe, action = browser::openElsewhere)
        }
    }
}

@Composable
private fun textOf(note: Note): String {
    val reason = when (note) {
        Note.OldWebView -> stringResource(R.string.webview_old)
        is Note.PacksNeedWifi -> stringResource(R.string.pack_needs_wifi_here)
        is Note.PacksFailed -> stringResource(R.string.pack_failed)
        is Note.NeedsPacks -> stringResource(R.string.need_packs, note.packs.joinToString { it.nativeName })
        is Note.NoComic -> stringResource(
            when (note.trouble) {
                ComicTrouble.NotLoaded -> R.string.comics_not_loaded
                ComicTrouble.NoLanguage -> R.string.comics_no_language
            },
        )
        is Note.SameLanguage -> stringResource(R.string.same_language, note.language.nativeName)
        Note.UnknownLanguage -> stringResource(R.string.unsupported_language)
        is Note.GeminiFails -> stringResource(
            when (note.problem) {
                GeminiProblem.Key -> R.string.gemini_problem_key
                GeminiProblem.Limit -> R.string.gemini_problem_limit
                GeminiProblem.DayLimit -> R.string.gemini_problem_day_limit
                GeminiProblem.Busy -> R.string.gemini_problem_busy
                GeminiProblem.Offline -> R.string.gemini_problem_offline
            },
        )
        is Note.HyRests -> stringResource(
            when (note.rest) {
                Rest.Hot -> R.string.rest_hot
                Rest.LowBattery -> R.string.rest_battery
                Rest.Broken -> R.string.rest_broken
            },
        )
        is Note.OtherModel -> stringResource(
            when (note.switch.limit) {
                LimitKind.Minute -> R.string.model_minute_used
                LimitKind.Day -> R.string.model_day_used
            },
            note.switch.from.title, note.switch.to.title,
        )
    }
    if (note !is Note.GeminiFails && note !is Note.HyRests) return reason
    val what = if (note.packs.isEmpty()) stringResource(R.string.mlkit_stands_in)
    else stringResource(R.string.mlkit_needs_packs, note.packs.joinToString { it.nativeName })
    return "$reason $what"
}

/**
 * A card under the address bar, only when the reader should know something. With [mayPass] it waits a
 * moment, because Gemini needs no pack for a comic and the page may turn out to be one.
 */
@Composable
private fun Notice(note: Note?, packs: Map<Language, PackState>, mayPass: Boolean, onDownload: (Language) -> Unit, onSwitchSeen: () -> Unit) {
    var hasWaited by remember(mayPass) { mutableStateOf(!mayPass) }
    LaunchedEffect(mayPass) { if (mayPass) { delay(4000); hasWaited = true } }
    val isInformation = note is Note.OtherModel
    LaunchedEffect(note) { if (isInformation) { delay(8000); onSwitchSeen() } }
    if (note == null || !hasWaited) return
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .fillMaxWidth()
            .background(colors.tertiaryContainer, RoundedCornerShape(24.dp))
            .heightIn(min = 52.dp)
            .padding(start = 18.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            textOf(note),
            Modifier.weight(1f).padding(vertical = 10.dp),
            color = colors.onTertiaryContainer,
            style = MaterialTheme.typography.bodyMedium,
        )
        when {
            isInformation -> IconButton(onSwitchSeen) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close), Modifier.size(20.dp), colors.onTertiaryContainer)
            }
            note.packs.isEmpty() -> Unit
            note.packs.any { packs[it] == PackState.Downloading } ->
                CircularProgressIndicator(Modifier.padding(horizontal = 12.dp).size(20.dp), colors.onTertiaryContainer, strokeWidth = 2.dp)

            else -> TextButton({ note.packs.forEach(onDownload) }, colors = ButtonDefaults.textButtonColors(contentColor = colors.onTertiaryContainer)) { Text(stringResource(R.string.download)) }
        }
    }
}

/** The last comic page on a large card, and the ones before it below. */
@Composable
private fun StartPage(history: List<Reading>, icons: Map<String, Bitmap>, onOpen: (String) -> Unit, onRemove: (Reading) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 110.dp)) {
        val last = history.firstOrNull()
        if (last == null) {
            MessageCard(R.drawable.ic_browse, stringResource(R.string.history_empty_title)) {
                Text(stringResource(R.string.history_empty), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
            return@Column
        }
        LastReading(last, icons[last.site], { onOpen(last.url) }) { onRemove(last) }
        val earlier = history.drop(1).take(MOST_ROWS)
        if (earlier.isEmpty()) return@Column
        SectionTitle(stringResource(R.string.recently_read))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            earlier.forEach { reading -> key(reading.page) { ReadingRow(reading, icons[reading.site], { onOpen(reading.url) }) { onRemove(reading) } } }
        }
    }
}

/** Looks like the card with the two languages in the settings. */
@Composable
private fun LastReading(reading: Reading, icon: Bitmap?, onOpen: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onOpen, Modifier.fillMaxWidth(), shape = RoundedCornerShape(36.dp), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp)) {
            Column(Modifier.weight(1f).padding(top = 12.dp)) {
                Text(stringResource(R.string.continue_reading), style = MaterialTheme.typography.bodyMedium)
                Text(
                    reading.title.ifEmpty { reading.site },
                    Modifier.padding(vertical = 4.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) SiteIcon(icon, 20.dp)
                    Text(detailsOf(reading), style = MaterialTheme.typography.bodyMedium)
                }
            }
            RemoveButton(reading, onRemove)
        }
    }
}

@Composable
private fun ReadingRow(reading: Reading, icon: Bitmap?, onOpen: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceContainerLowest)
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 72.dp)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(colors.primaryContainer, CircleShape), Alignment.Center) {
            val letter = reading.site.firstOrNull { it.isLetterOrDigit() }?.toString().orEmpty()
            if (icon != null) SiteIcon(icon, 24.dp)
            else Text(letter.uppercase(Locale.ROOT), color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelLarge)
        }
        Column(Modifier.weight(1f)) {
            Text(
                reading.title.ifEmpty { reading.site },
                color = colors.onSurface,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(detailsOf(reading), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        RemoveButton(reading, onRemove, colors.onSurfaceVariant)
    }
}

/** Says nothing to a screen reader, because the name of the site stands next to it. */
@Composable
private fun SiteIcon(icon: Bitmap, size: Dp) {
    val picture = remember(icon) { icon.asImageBitmap() }
    Image(picture, null, Modifier.size(size).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Fit, filterQuality = FilterQuality.High)
}

@Composable
private fun RemoveButton(reading: Reading, onClick: () -> Unit, tint: Color = LocalContentColor.current) = IconButton(onClick, Modifier.size(48.dp)) {
    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.history_remove, reading.title.ifEmpty { reading.site }), Modifier.size(20.dp), tint)
}

/** The site, unless it already stands in for the title, and when the page was read. */
@Composable
private fun detailsOf(reading: Reading): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val time = remember(reading.time, locale) { timeOf(context, reading.time) }
    return if (reading.title.isEmpty()) time else "${reading.site} · $time"
}

/** The clock follows the phone's 12 or 24 hours. Today and yesterday are named, older days get their date. */
private fun timeOf(context: Context, time: Long): String {
    val clock = DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_TIME)
    val now = System.currentTimeMillis()
    val day = if (DateUtils.isToday(time) || DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS)) {
        DateUtils.getRelativeTimeSpanString(time, now, DateUtils.DAY_IN_MILLIS)
    } else {
        DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
    }
    return "$day, $clock"
}
