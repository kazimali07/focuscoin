package com.focuscoin.app.ui.pin

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuscoin.app.R
import com.focuscoin.app.appContainer
import com.focuscoin.app.nfc.NfcStatus
import com.focuscoin.app.ui.common.fcViewModel

/**
 * What `MainActivity` shows instead of every other screen while the app is locked (SPEC 14.5 P2):
 * "Enter your PIN", and from "Forgot PIN?" the coin reset (P5). On the right PIN, or once a new PIN is
 * confirmed after a coin, it unlocks the app; after a reset [onMessage] gets "PIN changed".
 */
@Composable
fun PinGate(onMessage: (Int) -> Unit) {
    val context = LocalContext.current
    val container = remember(context) { context.appContainer }
    val vm = fcViewModel(key = "pin-gate") { app, c, _ -> PinFlowViewModel(app, c, gate = true) }
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.done) {
        val done = state.done ?: return@LaunchedEffect
        if (done == PinDone.RESET) onMessage(R.string.pin_snackbar_changed)
        container.appLock.unlock()
        vm.consumeDone()
    }

    // Back from the reset screen or a new PIN returns to "Enter your PIN"; on that screen Back leaves the app.
    BackHandler(enabled = state.step != PinStep.ENTER) { vm.back() }

    val resetting = state.step == PinStep.RESET
    // P5: the reset screen receives coin taps ahead of TapHandler, like the add-coin scanner.
    LifecycleResumeEffect(vm, resetting) {
        vm.refreshNfc()
        val handle = if (resetting) container.nfcRouter.registerScanner(vm::onScanned) else null
        onPauseOrDispose { handle?.close() }
    }

    if (resetting) {
        ResetPinScreen(
            state.resetUi(),
            ResetCallbacks(
                onCancel = { vm.back() },
                onOpenNfcSettings = { context.startActivity(NfcStatus.settingsIntent()) },
            ),
        )
    } else {
        PinScreen(state.pinUi(), PinCallbacks(onDigit = vm::digit, onDelete = vm::delete, onForgot = vm::forgot))
    }
}

/** Snackbar text for a finished Settings flow (SPEC 14.7). */
@StringRes
fun PinDone.message(): Int = when (this) {
    PinDone.SET -> R.string.pin_snackbar_set
    PinDone.TURNED_OFF -> R.string.pin_snackbar_off
    PinDone.CHANGED, PinDone.RESET, PinDone.UNLOCKED -> R.string.pin_snackbar_changed
}
