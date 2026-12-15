package app.liferpg.core.design.component

import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.modifier.neonBorder
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.LrStrokes

/**
 * Text field: 48 dp, surface-2, 1 dp outline, bottom-right cut 10. Focus = 2 dp focus-ring + cyan caret;
 * error = danger border + helper text with an icon. Label sits above the field (never clipped).
 */
@Composable
fun LrTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    helper: String? = null,
    error: String? = null,
    leadingIcon: LrIcon? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    /** Applied to the editable field itself (e.g. a FocusRequester for autofocus). */
    fieldModifier: Modifier = Modifier,
) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = LrShapes.input
    val (borderColor, borderWidth) = when {
        error != null -> c.danger to LrStrokes.focus
        focused -> c.focusRing to LrStrokes.focus
        else -> androidx.compose.ui.graphics.Color.Transparent to 0.dp
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
        if (label != null) Text(label, style = t.bodySmall, color = c.textMuted)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = t.body.copy(color = if (enabled) c.text else c.textFaint),
            cursorBrush = SolidColor(c.secondary),
            interactionSource = interaction,
            // sentences by default (names, notes, titles start with a capital); callers can override
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences).merge(keyboardOptions),
            keyboardActions = keyboardActions,
            modifier = Modifier.fillMaxWidth().then(fieldModifier),
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = LrSpacing.touchMin)
                        .clip(shape)
                        .background(c.surface2)
                        .then(if (borderWidth > 0.dp) Modifier.neonBorder(shape, borderWidth, borderColor) else Modifier)
                        .padding(horizontal = LrSpacing.s12, vertical = LrSpacing.s12),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8),
                ) {
                    if (leadingIcon != null) app.liferpg.core.design.icon.LrIcon(leadingIcon, null, tint = c.textMuted)
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder != null) Text(placeholder, style = t.body, color = c.textMuted, maxLines = 1)
                        inner()
                    }
                }
            },
        )
        when {
            error != null -> Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s4), verticalAlignment = Alignment.CenterVertically) {
                app.liferpg.core.design.icon.LrIcon(LrIcon.Info, null, tint = c.danger, size = 16.dp)
                Text(error, style = t.bodySmall, color = c.danger)
            }
            helper != null -> Text(helper, style = t.bodySmall, color = c.textMuted)
        }
    }
}

/** Search field: [LrTextField] with a leading 24 dp search icon. */
@Composable
fun LrSearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) =
    LrTextField(
        value, onValueChange, modifier, placeholder = placeholder, leadingIcon = LrIcon.Search,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = androidx.compose.ui.text.input.ImeAction.Search),
    )

/**
 * Focus requester for a form's first field (use with `Modifier.focusRequester`): when [enabled] (a new habit / task …) the field takes
 * focus and the keyboard opens once, so the user can type the name straight away.
 */
@Composable
fun rememberAutoFocus(enabled: Boolean): androidx.compose.ui.focus.FocusRequester {
    val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    val done = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    if (enabled && !done.value) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(150)
            runCatching { focus.requestFocus() }
            keyboard?.show()
            done.value = true
        }
    }
    return focus
}
