package com.focuscoin.app.ui.coins

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuscoin.app.nfc.NfcStatus
import com.focuscoin.app.ui.common.fcViewModel

/**
 * Full-screen add-coin flow. It stays available while profiles are LOCKED: a coin can go to an IDLE
 * profile or to a new one (R6, SPEC 13.5). After a save into a new profile [onSavedToNewProfile] gets
 * its id; otherwise the flow ends with [onClose].
 */
@Composable
fun AddCoinRoute(onClose: () -> Unit, onSavedToNewProfile: (profileId: Long) -> Unit) {
    val vm = rememberAddCoinViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val callbacks = rememberAddCoinCallbacks(vm, onClose)
    LaunchedEffect(state.finished) {
        if (state.finished) {
            val newProfile = state.savedNewProfileId
            if (newProfile != null) onSavedToNewProfile(newProfile) else onClose()
        }
    }
    AddCoinScreen(state, callbacks)
}

/** [inOnboarding] hides the profile group and saves to the first profile (SPEC 13.5). */
@Composable
fun rememberAddCoinViewModel(listening: Boolean = true, inOnboarding: Boolean = false): AddCoinViewModel {
    val vm = fcViewModel { app, container, saved -> AddCoinViewModel(app, container, saved, inOnboarding) }
    // Receive scanned tags while this screen is resumed (taps then never reach the tap handler).
    LifecycleResumeEffect(vm, listening) {
        val handle = if (listening) vm.registerScanner() else null
        onPauseOrDispose { handle?.close() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshNfc() }
    return vm
}

@Composable
fun rememberAddCoinCallbacks(vm: AddCoinViewModel, onClose: () -> Unit): AddCoinCallbacks {
    val context = LocalContext.current
    return remember(vm, onClose) {
        AddCoinCallbacks(
            onSetupChange = vm::onSetupChange,
            onNameChange = vm::onNameChange,
            onSave = vm::save,
            onClose = onClose,
            onTurnOnNfc = { context.startActivity(NfcStatus.settingsIntent()) },
            onSelectProfile = vm::onSelectProfile,
            onNewProfileNameChange = vm::onNewProfileNameChange,
        )
    }
}
