/*
 * Purpose: a whole-number field the owner can type into, with - and +
 * buttons beside it for small changes. The owner forms use it for a
 * campsite's max occupancy and a lottery's number of winners and
 * waiting-list capacity (US 02.01.01, 02.04.05, 02.04.07).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 30, 2026. Sashreek Addanki
 * reviewed it. The same day it helped stop a limited value from replacing
 * the digits while the owner is still typing.
 */
package com.lambda.campsite.view.components

import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * A number field with a number keyboard, and - and + buttons for one-step
 * changes.
 *
 * Every typed number goes to [onValueChange] as soon as it's a number, so
 * the controller limits it the same way it limits a tap. While the field has
 * focus it keeps what the owner typed, even a number the controller raised
 * to its minimum, so typing "30" with a minimum of 12 isn't cut off at "3".
 * Once they leave the field, or tap - or +, it shows [value] again.
 *
 * @param label the field's name, read by TalkBack with the number.
 * @param value the number the controller holds.
 * @param onValueChange called with each typed number and each - or + step.
 * @param decreaseLabel what TalkBack reads for the - button.
 * @param increaseLabel what TalkBack reads for the + button.
 * @param enabled `false` while the form is saving.
 * @param decreaseEnabled `false` shows a lock instead of the - button, for a
 * value that can't go lower (US 02.04.06).
 * @param lockedLabel what TalkBack reads for the lock.
 * @param errorText shown under the field, in the error colour, when not `null`.
 * @param maxDigits the most digits the field takes.
 */
@Composable
fun NumberStepperField(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    decreaseLabel: String,
    increaseLabel: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    decreaseEnabled: Boolean = true,
    lockedLabel: String? = null,
    errorText: String? = null,
    maxDigits: Int = 5,
) {
    val focusManager = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf(value.toString()) }
    var focused by remember { mutableStateOf(false) }
    // A - or + tap shows the new value. While the owner types, their digits stay.
    LaunchedEffect(value, focused) {
        if (!focused && text.toIntOrNull() != value) text = value.toString()
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { typed ->
                text = typed.filter(Char::isDigit).take(maxDigits)
                text.toIntOrNull()?.let(onValueChange)
            },
            label = { Text(label) },
            isError = errorText != null,
            supportingText = errorText?.let { { Text(it) } },
            enabled = enabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.weight(1f)
                .onFocusChanged { focused = it.isFocused }
                // TalkBack reads the new number after each - or + tap (US 04.07.01).
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (decreaseEnabled) {
            FilledTonalIconButton(onClick = { focusManager.clearFocus(); onValueChange(value - 1) }, enabled = enabled) {
                Icon(Icons.Default.Remove, contentDescription = decreaseLabel)
            }
        } else {
            Icon(Icons.Default.Lock, contentDescription = lockedLabel, modifier = Modifier.size(40.dp))
        }
        FilledTonalIconButton(onClick = { focusManager.clearFocus(); onValueChange(value + 1) }, enabled = enabled) {
            Icon(Icons.Default.Add, contentDescription = increaseLabel)
        }
    }
}
