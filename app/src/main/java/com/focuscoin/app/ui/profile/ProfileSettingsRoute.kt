package com.focuscoin.app.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuscoin.app.ui.common.fcViewModel

/** [onDeleted] runs after this profile was deleted here; [onBack] also runs if the profile is gone for another reason. */
@Composable
fun ProfileSettingsRoute(onBack: () -> Unit, onDeleted: () -> Unit) {
    val vm = fcViewModel { _, container, saved -> ProfileSettingsViewModel(container, saved) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.deleted, state.found) {
        when {
            state.deleted -> onDeleted()
            !state.found -> onBack()
        }
    }
    val callbacks = remember(vm, onBack) {
        ProfileSettingsCallbacks(
            onBack = onBack,
            onStartRename = vm::startRename,
            onRenameTextChange = vm::onRenameTextChange,
            onRename = vm::rename,
            onRenameDismiss = vm::dismissRename,
            onAllowEmergencyChange = vm::setAllowEmergency,
            onDeleteRequest = vm::requestDelete,
            onDeleteConfirm = vm::confirmDelete,
            onDeleteDismiss = vm::dismissDelete,
        )
    }
    if (state.found || state.deleted) ProfileSettingsScreen(state, callbacks)
}
