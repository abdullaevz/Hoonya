package app.honya.browser.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.honya.browser.R

/** Rows of one group touch each other, and only the outer corners of the group are round. */
private fun groupShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 24.dp else 6.dp
    val bottom = if (index == count - 1) 24.dp else 6.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
internal fun Group(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }

@Composable
internal fun SectionTitle(text: String) = Text(
    text,
    Modifier.padding(start = 8.dp, end = 8.dp, top = 24.dp, bottom = 10.dp).semantics { heading() },
    color = MaterialTheme.colorScheme.onBackground,
    style = MaterialTheme.typography.titleMedium,
)

/** Small print under a group or a row of buttons. */
@Composable
internal fun Hint(text: String, isError: Boolean = false) = Text(
    text,
    Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodyMedium,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ActionRow(title: String, note: String?, index: Int, count: Int, onClick: () -> Unit) {
    val shape = groupShape(index, count)
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.shapes(shape = shape),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        supportingContent = note?.let { { Text(it, style = MaterialTheme.typography.bodyMedium) } },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(title, style = MaterialTheme.typography.bodyLarge) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SwitchRow(title: String, note: String?, checked: Boolean, index: Int, count: Int, onChange: (Boolean) -> Unit) {
    val shape = groupShape(index, count)
    SegmentedListItem(
        shapes = ListItemDefaults.shapes(shape = shape),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        supportingContent = note?.let { { Text(it, style = MaterialTheme.typography.bodyMedium) } },
        verticalAlignment = Alignment.CenterVertically,
        trailingContent = {
            Switch(
                checked, onCheckedChange = null,
                thumbContent = if (checked) { { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp)) } } else null,
            )
        },
        modifier = Modifier.fillMaxWidth().clip(shape).toggleable(checked, role = Role.Switch, onValueChange = onChange),
    ) { Text(title, style = MaterialTheme.typography.bodyLarge) }
}

/** A few short choices side by side. The chosen one becomes a pill. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> ConnectedChoice(choices: List<T>, selected: T, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        choices.forEachIndexed { i, choice ->
            val text = label(choice)
            ToggleButton(
                checked = choice == selected,
                onCheckedChange = { onPick(choice) },
                // Longer words get more room, like in a sentence.
                modifier = Modifier.weight(text.length + 4f).heightIn(min = 52.dp).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    choices.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
            ) { Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/** A button that becomes a pill once it is chosen. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val SoftShapes = ToggleButtonShapes(RoundedCornerShape(16.dp), RoundedCornerShape(10.dp), RoundedCornerShape(26.dp))

/** An icon on a wavy coin. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Badge(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.size(52.dp).background(colors.tertiaryContainer, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), colors.onTertiaryContainer)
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
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onClose, containerColor = colors.surfaceContainerLow) {
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup().padding(start = 8.dp, end = 8.dp, bottom = 12.dp)) {
            Text(
                title,
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).semantics { heading() },
                color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge,
            )
            choices.forEach { choice ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .selectable(choice == selected, role = Role.RadioButton) {
                            onPick(choice)
                            onClose()
                        }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(choice == selected, onClick = null)
                    Column(Modifier.weight(1f)) {
                        Text(label(choice), color = colors.onSurface, style = MaterialTheme.typography.bodyLarge)
                        note?.invoke(choice)?.let { Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}
