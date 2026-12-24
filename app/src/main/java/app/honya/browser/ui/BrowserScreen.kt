package app.honya.browser.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honya.browser.R
import app.honya.browser.browser.BrowserController
import app.honya.browser.browser.PageBridge
import app.honya.browser.browser.PageFailure
import app.honya.browser.browser.PageProblem
import app.honya.browser.browser.PageStatus
import app.honya.browser.browser.resolveAddress
import app.honya.browser.data.Settings
import app.honya.browser.engine.Rest
import app.honya.browser.gemini.GeminiProblem
import app.honya.browser.translate.TranslatorChoice
import app.honya.browser.translate.Language
import app.honya.browser.translate.PackState
import kotlinx.coroutines.flow.StateFlow

private val PagesToTry = listOf(
    Language.Japanese to "https://ja.wikipedia.org/wiki/漫画",
    Language.Chinese to "https://zh.wikipedia.org/wiki/漫画",
    Language.Spanish to "https://www.bbc.com/mundo",
    Language.English to "https://en.wikipedia.org/wiki/Manga",
    Language.Turkish to "https://tr.wikipedia.org/wiki/Manga",
)

@Composable
fun BrowserScreen(
    browser: BrowserController,
    bridge: PageBridge,
    resting: StateFlow<Rest?>,
    geminiProblem: StateFlow<GeminiProblem?>,
    settings: Settings,
    packs: Map<Language, PackState>,
    onChange: ((Settings) -> Settings) -> Unit,
    onDownload: (Language) -> Unit,
    onLeave: () -> Unit,
) {
    val status by bridge.status.collectAsStateWithLifecycle()
    val progress by bridge.progress.collectAsStateWithLifecycle()
    val rest by resting.collectAsStateWithLifecycle()
    val problem by geminiProblem.collectAsStateWithLifecycle()
    BackHandler { if (!browser.goBack()) onLeave() }

    Column(Modifier.fillMaxSize()) {
        TopBar(browser, status, settings, onChange)
        if (browser.showsPage) {
            Notice(browser.canTranslate, status, rest, problem.takeIf { settings.translator == TranslatorChoice.Gemini }, packs, onDownload)
            val failure = browser.failure
            if (failure == null) Page(browser, Modifier.weight(1f)) else FailedPage(failure, browser, Modifier.weight(1f))
            TranslationLine(progress.takeIf { status is PageStatus.Translating })
        } else {
            StartPage(settings.direction.target, onOpen = browser::open)
        }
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

/** Says in plain words why the page did not open, and offers the two ways out. */
@Composable
private fun FailedPage(failure: PageFailure, browser: BrowserController, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val site = failure.url.toUri().host?.removePrefix("www.") ?: failure.url
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 32.dp)) {
        Text(
            stringResource(if (failure.problem == PageProblem.Offline) R.string.page_offline_title else R.string.page_failed_title),
            Modifier.semantics { heading() },
            color = colors.onBackground,
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            when (failure.problem) {
                PageProblem.Offline -> stringResource(R.string.page_offline)
                PageProblem.NotFound -> stringResource(R.string.page_not_found, site)
                PageProblem.NoAnswer -> stringResource(R.string.page_no_answer, site)
                PageProblem.TooSlow -> stringResource(R.string.page_too_slow, site)
                PageProblem.Insecure -> stringResource(R.string.page_insecure, site)
                PageProblem.Other -> stringResource(R.string.page_failed, site)
            },
            Modifier.padding(top = 8.dp),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
        // Comic sites often send the reader to an ad, and those addresses are often dead.
        if (failure.problem == PageProblem.NotFound || failure.problem == PageProblem.NoAnswer) {
            Text(
                stringResource(R.string.page_failed_ad),
                Modifier.padding(top = 8.dp),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ browser.goBack() }, shape = RoundedCornerShape(8.dp)) { Text(stringResource(R.string.back)) }
            TextButton(browser::reload) { Text(stringResource(R.string.try_again)) }
        }
        Text(
            failure.detail,
            Modifier.padding(top = 24.dp),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Fills from left to right like the loading line at the top. A full line means the translation is finished. */
@Composable
private fun TranslationLine(share: Float?) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(if (share == 1f) R.string.translation_done else R.string.translation_running)
    // A first sliver shows that work has begun, because a large model needs a few seconds to load.
    val filled by animateFloatAsState(share?.coerceAtLeast(0.03f) ?: 0f, tween(300), label = "translation")
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .background(colors.surfaceContainerHigh)
            .semantics {
                if (share != null) {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f)
                }
            }
            .drawBehind { if (share != null) drawRect(colors.primary, size = Size(size.width * filled, size.height)) },
    )
}

@Composable
private fun TopBar(
    browser: BrowserController,
    status: PageStatus,
    settings: Settings,
    onChange: ((Settings) -> Settings) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val loading = browser.showsPage && browser.progress < 100
    Column(Modifier.background(colors.surfaceContainer).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AddressField(
                address = browser.url.takeIf { browser.showsPage },
                loading = loading,
                onGo = { text ->
                    resolveAddress(text, settings.searchEngine)?.let(browser::open)
                    browser.webView.requestFocus()
                },
                onReload = browser::reload,
                onStop = browser::stop,
                modifier = Modifier.weight(1f),
            )
            if (browser.showsPage) {
                Spacer(Modifier.width(8.dp))
                TranslationToggle(status, settings, onChange)
                PageMenu(browser)
            } else {
                Spacer(Modifier.width(8.dp))
            }
        }
        Box(
            Modifier.fillMaxWidth().height(2.dp).drawBehind {
                drawRect(colors.outlineVariant, topLeft = Offset(0f, size.height / 2), size = Size(size.width, size.height / 2))
                if (loading) drawRect(colors.primary, size = Size(size.width * browser.progress / 100f, size.height))
            },
        )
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
            .height(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surfaceContainerHigh)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
            Modifier.size(20.dp),
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Shows the direction in use. Filled while the page is translated, outlined text when it is not. */
@Composable
private fun TranslationToggle(status: PageStatus, settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val active = status is PageStatus.Translating
    val label = stringResource(if (settings.autoTranslate) R.string.show_original else R.string.show_translation)
    val source = (status as? PageStatus.Translating)?.from ?: settings.direction.source
    Row(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) colors.primary else colors.surfaceContainerHigh)
            .toggleable(settings.autoTranslate, role = Role.Switch) { on -> onChange { it.copy(autoTranslate = on) } }
            .semantics { contentDescription = label }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (active) colors.onPrimary else colors.onSurfaceVariant
        Text(source?.code?.uppercase() ?: "?", color = tint, style = MaterialTheme.typography.labelLarge)
        Icon(painterResource(R.drawable.ic_forward), null, Modifier.padding(horizontal = 3.dp).size(14.dp), tint)
        Text(settings.direction.target.code.uppercase(), color = tint, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun PageMenu(browser: BrowserController) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) {
            Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(open, { open = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            @Composable
            fun item(label: Int, enabled: Boolean = true, action: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(label), style = MaterialTheme.typography.bodyLarge) },
                onClick = { open = false; action() },
                enabled = enabled,
            )
            item(R.string.forward, browser.canGoForward, browser::goForward)
            item(R.string.start_page, action = browser::goToStart)
            item(R.string.share, action = browser::share)
            item(R.string.open_elsewhere, action = browser::openElsewhere)
        }
    }
}

/** One line under the address bar, only when translation cannot run and the reader should know why. */
@Composable
private fun Notice(
    canTranslate: Boolean,
    status: PageStatus,
    rest: Rest?,
    problem: GeminiProblem?,
    packs: Map<Language, PackState>,
    onDownload: (Language) -> Unit,
) {
    val missing = (status as? PageStatus.NeedsPacks)?.languages.orEmpty()
    val states = missing.map { packs[it] }
    val text = when {
        !canTranslate -> stringResource(R.string.webview_old)
        PackState.NeedsWifi in states -> stringResource(R.string.pack_needs_wifi)
        PackState.Failed in states -> stringResource(R.string.pack_failed)
        missing.isNotEmpty() -> stringResource(R.string.need_packs, missing.joinToString { it.nativeName })
        status is PageStatus.SameLanguage -> stringResource(R.string.same_language, status.language.nativeName)
        status == PageStatus.Unsupported -> stringResource(R.string.unsupported_language)
        status is PageStatus.Translating && problem != null -> stringResource(
            when (problem) {
                GeminiProblem.Key -> R.string.gemini_problem_key
                GeminiProblem.Limit -> R.string.gemini_problem_limit
                GeminiProblem.DayLimit -> R.string.gemini_problem_day_limit
                GeminiProblem.Busy -> R.string.gemini_problem_busy
                GeminiProblem.Offline -> R.string.gemini_problem_offline
            },
        )
        status is PageStatus.Translating && rest != null -> stringResource(
            when (rest) {
                Rest.Hot -> R.string.rest_hot
                Rest.LowBattery -> R.string.rest_battery
                Rest.Broken -> R.string.rest_broken
            },
        )
        else -> return
    }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.primaryContainer)
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f).padding(vertical = 8.dp),
            color = colors.onPrimaryContainer,
            style = MaterialTheme.typography.bodyMedium,
        )
        when {
            missing.isEmpty() -> Unit
            PackState.Downloading in states ->
                CircularProgressIndicator(Modifier.padding(horizontal = 12.dp).size(20.dp), strokeWidth = 2.dp)

            else -> TextButton({ missing.forEach(onDownload) }) { Text(stringResource(R.string.download)) }
        }
    }
}

@Composable
private fun StartPage(target: Language, onOpen: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 32.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Text(
            stringResource(R.string.start_title, target.nativeName),
            Modifier.padding(horizontal = 20.dp).semantics { heading() },
            color = colors.onBackground,
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            stringResource(R.string.start_body),
            Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            stringResource(R.string.start_try),
            Modifier.padding(start = 20.dp, end = 20.dp, top = 36.dp, bottom = 8.dp).semantics { heading() },
            color = colors.onBackground,
            style = MaterialTheme.typography.titleMedium,
        )
        PagesToTry.filter { it.first != target }.forEach { (language, address) ->
            HorizontalDivider(Modifier.padding(start = 20.dp), color = colors.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onOpen(address) }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(language.nativeName, Modifier.width(96.dp), color = colors.onBackground, style = MaterialTheme.typography.bodyLarge)
                Text(
                    address.toUri().host.orEmpty().removePrefix("www."),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
