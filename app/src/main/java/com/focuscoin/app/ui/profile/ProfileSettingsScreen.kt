package com.focuscoin.app.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.focuscoin.app.R
import com.focuscoin.app.domain.Profiles
import com.focuscoin.app.ui.components.BackTopBar
import com.focuscoin.app.ui.components.FcCard
import com.focuscoin.app.ui.components.FcSelectAllTextField
import com.focuscoin.app.ui.components.FcSwitch
import com.focuscoin.app.ui.components.FullScreen
import com.focuscoin.app.ui.components.TextButton
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcShapes
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

/** Profile settings (SPEC 13.5): name, the emergency switch and delete. Full screen, back arrow, no bottom bar. */
@Composable
fun ProfileSettingsScreen(state: ProfileSettingsUiState, callbacks: ProfileSettingsCallbacks) {
    FullScreen(header = { BackTopBar(stringResource(R.string.profile_settings_title), callbacks.onBack) }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpace.md)) {
            NameCard(state.name, callbacks.onStartRename)
            EmergencyCard(state, callbacks.onAllowEmergencyChange)
        }
        Spacer(Modifier.height(FcSpace.sectionGap))
        TextButton(
            stringResource(R.string.profile_delete),
            callbacks.onDeleteRequest,
            enabled = state.deleteEnabled,
            color = FcColors.danger,
        )
        val reason = when {
            state.locked -> R.string.profile_delete_locked
            state.onlyProfile -> R.string.profile_delete_only
            else -> null
        }
        if (reason != null) {
            Text(
                stringResource(reason),
                Modifier.padding(horizontal = FcSpace.md),
                style = FcType.bodySmall,
                color = FcColors.textSecondary,
            )
        }
        Spacer(Modifier.height(FcSpace.lg))
    }

    if (state.renaming) {
        RenameDialog(
            initial = state.name,
            duplicateName = state.duplicateName,
            onTextChange = callbacks.onRenameTextChange,
            onConfirm = callbacks.onRename,
            onDismiss = callbacks.onRenameDismiss,
        )
    }
    if (state.confirmingDelete) {
        DeleteDialog(state.name, callbacks.onDeleteConfirm, callbacks.onDeleteDismiss)
    }
}

@Composable
private fun NameCard(name: String, onRename: () -> Unit) {
    FcCard(
        Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = FcSpace.cardPadding, top = FcSpace.md, bottom = FcSpace.md, end = FcSpace.xs,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpace.md)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.profile_name_row), style = FcType.label, color = FcColors.textSecondary, maxLines = 1)
                Text(name, style = FcType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(stringResource(R.string.profile_rename), onRename, color = FcColors.coin)
        }
    }
}

@Composable
private fun EmergencyCard(state: ProfileSettingsUiState, onChange: (Boolean) -> Unit) {
    FcCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FcSize.touchTarget)
                .toggleable(
                    value = state.allowEmergency,
                    enabled = state.switchEnabled,
                    role = Role.Switch,
                    onValueChange = onChange,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FcSpace.md),
        ) {
            Text(
                stringResource(R.string.profile_emergency_switch),
                Modifier.weight(1f),
                style = FcType.bodyStrong,
                color = if (state.switchEnabled) FcColors.textPrimary else FcColors.textSecondary,
            )
            FcSwitch(state.allowEmergency, null, enabled = state.switchEnabled)
        }
        Spacer(Modifier.height(FcSpace.xs))
        Text(
            stringResource(
                when {
                    !state.switchEnabled -> R.string.profile_emergency_locked
                    state.allowEmergency -> R.string.profile_emergency_on
                    else -> R.string.profile_emergency_off
                },
            ),
            style = FcType.bodySmall,
            color = FcColors.textSecondary,
        )
    }
}

/** Behaves like the coin rename dialog: focused, whole name selected, max 20 characters. */
@Composable
private fun RenameDialog(
    initial: String,
    duplicateName: String?,
    onTextChange: () -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val valid = Profiles.cleanName(text) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FcColors.surface,
        shape = FcShapes.card,
        title = { Text(stringResource(R.string.profile_rename), style = FcType.title) },
        text = {
            FcSelectAllTextField(
                value = text,
                onValueChange = { text = it.take(Profiles.MAX_NAME_LENGTH); onTextChange() },
                label = stringResource(R.string.profile_name_label),
                supporting = duplicateName?.let { stringResource(R.string.profile_name_duplicate, it) },
                isError = duplicateName != null,
                onDone = { if (valid) onConfirm(text) },
            )
        },
        confirmButton = {
            TextButton(stringResource(R.string.action_save), { onConfirm(text) }, enabled = valid, color = FcColors.coin)
        },
        dismissButton = { TextButton(stringResource(R.string.action_cancel), onDismiss) },
    )
}

@Composable
private fun DeleteDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FcColors.surface,
        shape = FcShapes.card,
        title = {
            Text(stringResource(R.string.profile_delete_title, name), style = FcType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        text = { Text(stringResource(R.string.profile_delete_body), style = FcType.body, color = FcColors.textSecondary) },
        confirmButton = { TextButton(stringResource(R.string.coin_delete), onConfirm, color = FcColors.danger) },
        dismissButton = { TextButton(stringResource(R.string.action_cancel), onDismiss) },
    )
}
