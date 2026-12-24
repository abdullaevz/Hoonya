package app.honya.browser.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.honya.browser.R
import app.honya.browser.gemini.ApiKey
import app.honya.browser.gemini.GeminiModel
import app.honya.browser.gemini.KeyCheck
import app.honya.browser.gemini.PageTiming
import app.honya.browser.translate.TranslatorChoice
import kotlinx.coroutines.launch
import java.util.Locale

/** Gemini among the translation engines, and the key it needs. */
@Composable
internal fun GeminiRows(
    selected: TranslatorChoice,
    key: ApiKey?,
    onSelect: (TranslatorChoice) -> Unit,
    onSave: suspend (String) -> KeyCheck,
    onUseBuiltIn: () -> Unit,
    model: GeminiModel,
    onModel: (GeminiModel) -> Unit,
    timing: PageTiming?,
) {
    var choosing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    EngineCard(
        TranslatorChoice.Gemini, R.drawable.ic_engine_page, selected, stringResource(R.string.engine_gemini_note),
        // Without a key it cannot work, so the first tap asks for one.
        onClick = { if (key == null) editing = true else onSelect(TranslatorChoice.Gemini) },
    )
    AnimatedVisibility(selected == TranslatorChoice.Gemini) {
        Column {
            Group {
                ActionRow(stringResource(R.string.gemini_model), model.label(), 0, 2) { choosing = true }
                ActionRow(
                    stringResource(R.string.gemini_key),
                    when {
                        key == null -> stringResource(R.string.gemini_key_none)
                        key.isOwn -> stringResource(R.string.gemini_key_own, key.ending)
                        else -> stringResource(R.string.gemini_key_built_in, key.ending)
                    },
                    1, 2,
                ) { editing = true }
            }
            if (timing != null) {
                fun seconds(time: Long) = String.format(Locale.getDefault(), "%.1f", time / 1000.0)
                Hint(stringResource(R.string.gemini_timing, seconds(timing.readIn), seconds(timing.firstIn), seconds(timing.allIn), timing.model.title))
            }
        }
    }
    if (choosing) {
        ChoiceSheet(
            title = stringResource(R.string.gemini_model),
            choices = GeminiModel.entries,
            selected = model,
            label = { it.label() },
            note = { choice ->
                val limit = choice.perDay?.let { " " + stringResource(R.string.model_per_day, it) }.orEmpty()
                stringResource(choice.note) + limit
            },
            onPick = onModel,
            onClose = { choosing = false },
        )
    }
    if (editing) KeyDialog(canReset = key?.isOwn == true, onSave, { onUseBuiltIn(); editing = false }) { editing = false }
}

@Composable
private fun GeminiModel.label() = if (this == GeminiModel.Standard) stringResource(R.string.model_standard) else title

@get:StringRes
private val GeminiModel.note
    get() = when (this) {
        GeminiModel.Standard -> R.string.model_standard_note
        GeminiModel.FlashLite31 -> R.string.model_flash_lite_31_note
        GeminiModel.FlashLite35 -> R.string.model_flash_lite_35_note
        GeminiModel.Helium -> R.string.model_helium_note
        GeminiModel.Helium4 -> R.string.model_helium_4_note
        GeminiModel.Hydrogen4 -> R.string.model_hydrogen_4_note
        GeminiModel.Flash35 -> R.string.model_flash_35_note
        GeminiModel.Flash36 -> R.string.model_flash_36_note
    }

@Composable
private fun KeyDialog(canReset: Boolean, onSave: suspend (String) -> KeyCheck, onUseBuiltIn: () -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<KeyCheck?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.gemini_key), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(stringResource(R.string.gemini_key_help), style = MaterialTheme.typography.bodyMedium)
                val error = when (result) {
                    KeyCheck.Wrong -> stringResource(R.string.gemini_key_wrong)
                    KeyCheck.Offline -> stringResource(R.string.gemini_key_offline)
                    else -> null
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.trim(); result = null },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    enabled = !checking,
                    singleLine = true,
                    isError = error != null,
                    label = { Text(stringResource(R.string.gemini_key_new)) },
                    supportingText = error?.let { { Text(it) } },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                )
                if (canReset) TextButton(onUseBuiltIn, enabled = !checking) { Text(stringResource(R.string.gemini_key_reset)) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    checking = true
                    scope.launch {
                        result = onSave(text)
                        checking = false
                        if (result == KeyCheck.Works) onClose()
                    }
                },
                enabled = text.isNotEmpty() && !checking,
            ) { Text(stringResource(if (checking) R.string.gemini_key_checking else R.string.gemini_key_save)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
