package com.focuscoin.app.ui.home

import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuscoin.app.nfc.NfcStatus
import com.focuscoin.app.ui.common.fcViewModel

/** [onOpenApps] opens the Apps tab, selecting the given profile when not null; [onEmergencyUnlock] takes the candidate profiles. */
@Composable
fun HomeRoute(
    onOpenSettings: () -> Unit,
    onAddCoin: () -> Unit,
    onOpenApps: (profileId: Long?) -> Unit,
    onEmergencyUnlock: (candidates: List<Long>) -> Unit,
) {
    val context = LocalContext.current
    val vm = fcViewModel { app, container, _ -> HomeViewModel(app, container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val current by rememberUpdatedState(state)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    val callbacks = remember(vm, onOpenSettings, onAddCoin, onOpenApps, onEmergencyUnlock) {
        HomeCallbacks(
            onOpenSettings = onOpenSettings,
            onAlertAction = { alert ->
                when (alert) {
                    HomeAlert.SERVICE_OFF -> context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    HomeAlert.NFC_OFF -> context.startActivity(NfcStatus.settingsIntent())
                    HomeAlert.NO_COINS -> onAddCoin()
                    // SPEC 13.5: opens the Apps tab on the profile the alert names.
                    HomeAlert.NOTHING_TO_BLOCK -> onOpenApps(current.nothingToBlock?.id)
                }
            },
            onEmergencyUnlock = { profileId -> onEmergencyUnlock(listOf(profileId)) },
            onOpenApps = onOpenApps,
        )
    }
    HomeScreen(state, callbacks)
}
