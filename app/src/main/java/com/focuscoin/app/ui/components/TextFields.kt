package com.focuscoin.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcShapes
import com.focuscoin.app.ui.theme.FcType

/** Single-line field on surfaceRaised with a coin cursor. [keyboardOptions] defaults to a Done action. */
@Composable
fun FcTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    supporting: String? = null,
    isError: Boolean = false,
    onDone: (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = FcType.body,
        label = label?.let { { Text(it, style = FcType.bodySmall) } },
        placeholder = placeholder?.let { { Text(it, style = FcType.body) } },
        leadingIcon = leading,
        trailingIcon = trailing,
        supportingText = supporting?.let { { Text(it, style = FcType.label) } },
        isError = isError,
        shape = FcShapes.card,
        keyboardOptions = keyboardOptions,
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        colors = fcTextFieldColors(),
    )
}

@Composable
private fun fcTextFieldColors() = TextFieldDefaults.colors(
        focusedTextColor = FcColors.textPrimary,
        unfocusedTextColor = FcColors.textPrimary,
        focusedContainerColor = FcColors.surfaceRaised,
        unfocusedContainerColor = FcColors.surfaceRaised,
        errorContainerColor = FcColors.surfaceRaised,
        focusedIndicatorColor = FcColors.transparent,
        unfocusedIndicatorColor = FcColors.transparent,
        errorIndicatorColor = FcColors.danger,
        cursorColor = FcColors.coin,
        errorCursorColor = FcColors.danger,
        focusedLabelColor = FcColors.textSecondary,
        unfocusedLabelColor = FcColors.textSecondary,
        focusedPlaceholderColor = FcColors.textMuted,
        unfocusedPlaceholderColor = FcColors.textMuted,
        focusedLeadingIconColor = FcColors.textSecondary,
        unfocusedLeadingIconColor = FcColors.textSecondary,
        focusedTrailingIconColor = FcColors.textSecondary,
        unfocusedTrailingIconColor = FcColors.textSecondary,
        focusedSupportingTextColor = FcColors.textMuted,
        unfocusedSupportingTextColor = FcColors.textMuted,
        errorSupportingTextColor = FcColors.danger,
)

/**
 * [FcTextField] that takes focus when shown and selects the whole text, so typing replaces it.
 * Text changes still flow through [value] / [onValueChange] as plain strings.
 */
@Composable
fun FcSelectAllTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    supporting: String? = null,
    isError: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(0, value.length))) }
    if (field.text != value) {
        field = field.copy(text = value, selection = TextRange(value.length))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value = field,
        onValueChange = { field = it; onValueChange(it.text) },
        modifier = modifier.fillMaxWidth().focusRequester(focus),
        singleLine = true,
        textStyle = FcType.body,
        label = label?.let { { Text(it, style = FcType.bodySmall) } },
        supportingText = supporting?.let { { Text(it, style = FcType.label) } },
        isError = isError,
        shape = FcShapes.card,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        colors = fcTextFieldColors(),
    )
}
