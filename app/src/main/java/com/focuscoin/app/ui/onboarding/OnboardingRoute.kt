package com.focuscoin.app.ui.onboarding

import android.content.Intent
import android.net.Uri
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
import com.focuscoin.app.ui.apps.AppsCallbacks
import com.focuscoin.app.ui.coins.rememberAddCoinCallbacks
import com.focuscoin.app.ui.coins.rememberAddCoinViewModel
import com.focuscoin.app.ui.common.fcViewModel
import com.focuscoin.app.ui.common.rememberNotificationRequester

@Composable
fun OnboardingRoute(onFinished: () -> Unit) {
    val context = LocalContext.current
    val vm = fcViewModel { app, container, saved -> OnboardingViewModel(app, container, saved) }
    val onboarding by vm.state.collectAsStateWithLifecycle()

    // The add-coin flow only listens for tags while step 3 is showing.
    // The coin goes to the first profile, so the profile group is not shown (SPEC 13.5).
    val addCoinVm = rememberAddCoinViewModel(listening = onboarding.step == 3, inOnboarding = true)
    val addCoin by addCoinVm.state.collectAsStateWithLifecycle()
    LaunchedEffect(addCoin.finished) {
        if (addCoin.finished) {
            addCoinVm.reset()
            vm.next()
        }
    }
    LaunchedEffect(onboarding.finished) { if (onboarding.finished) onFinished() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    BackHandler(enabled = onboarding.step > 1) { vm.back() }

    val requestNotifications = rememberNotificationRequester(onResult = vm::refresh)
    val addCoinCallbacks = rememberAddCoinCallbacks(addCoinVm, onClose = vm::next)
    val callbacks = remember(vm, addCoinCallbacks, requestNotifications) {
        OnboardingCallbacks(
            onNext = vm::next,
            onBack = { vm.back() },
            onOpenAccessibility = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            onToggleHelp = vm::toggleHelp,
            onOpenAppInfo = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
            onAllowNotifications = requestNotifications,
            onTurnOnNfc = { context.startActivity(NfcStatus.settingsIntent()) },
            onFinish = vm::finish,
            addCoin = addCoinCallbacks,
            apps = AppsCallbacks(vm::onQueryChange, vm::onToggle),
        )
    }
    OnboardingScreen(onboarding.copy(addCoin = addCoin), callbacks)
}
