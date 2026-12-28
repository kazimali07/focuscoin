package com.focuscoin.app.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuscoin.app.nfc.NfcStatus
import com.focuscoin.app.ui.common.fcViewModel
import com.focuscoin.app.ui.common.rememberNotificationRequester
import com.focuscoin.app.ui.pin.PinCallbacks
import com.focuscoin.app.ui.pin.PinFlowViewModel
import com.focuscoin.app.ui.pin.PinPurpose
import com.focuscoin.app.ui.pin.PinScreen
import com.focuscoin.app.ui.pin.message

/** Settings, and the App PIN flows of SPEC 14.7 shown in its place; [onMessage] shows a snackbar. */
@Composable
fun SettingsRoute(onBack: () -> Unit, onMessage: (Int) -> Unit = {}) {
    val context = LocalContext.current
    val vm = fcViewModel { app, container, _ -> SettingsViewModel(app, container) }
    val pinVm = fcViewModel(key = "pin-settings") { app, container, _ -> PinFlowViewModel(app, container, gate = false) }
    val state by vm.state.collectAsStateWithLifecycle()
    val pin by pinVm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    val requestNotifications = rememberNotificationRequester(onResult = vm::refresh)

    LaunchedEffect(pin.done) {
        val done = pin.done ?: return@LaunchedEffect
        onMessage(done.message())
        pinVm.consumeDone()
    }

    if (pin.active) {
        BackHandler { pinVm.back() }
        PinScreen(pin.pinUi(), PinCallbacks(onDigit = pinVm::digit, onDelete = pinVm::delete, onClose = pinVm::cancel))
        return
    }

    val callbacks = remember(vm, pinVm, onBack, requestNotifications) {
        SettingsCallbacks(
            onBack = onBack,
            onOpenAccessibility = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            onTurnOnNfc = { context.startActivity(NfcStatus.settingsIntent()) },
            onAllowNotifications = requestNotifications,
            onSetPin = { pinVm.start(PinPurpose.SET) },
            onChangePin = { pinVm.start(PinPurpose.CHANGE) },
            onTurnOffPin = { pinVm.start(PinPurpose.TURN_OFF) },
        )
    }
    SettingsScreen(state, callbacks)
}
