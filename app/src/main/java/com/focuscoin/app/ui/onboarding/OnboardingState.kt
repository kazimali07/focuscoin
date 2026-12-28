package com.focuscoin.app.ui.onboarding

import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.ui.apps.AppsCallbacks
import com.focuscoin.app.ui.apps.AppsUiState
import com.focuscoin.app.ui.coins.AddCoinCallbacks
import com.focuscoin.app.ui.coins.AddCoinUiState

const val ONBOARDING_STEPS = 4

data class OnboardingUiState(
    /** 1-based, 1..[ONBOARDING_STEPS]. */
    val step: Int = 1,
    val serviceOn: Boolean = false,
    val notificationsApplicable: Boolean = true,
    val notificationsGranted: Boolean = false,
    val nfc: NfcState = NfcState.ON,
    val helpOpen: Boolean = false,
    val addCoin: AddCoinUiState = AddCoinUiState(),
    val apps: AppsUiState = AppsUiState(),
    val finished: Boolean = false,
)

data class OnboardingCallbacks(
    val onNext: () -> Unit,
    val onBack: () -> Unit,
    val onOpenAccessibility: () -> Unit,
    val onToggleHelp: () -> Unit,
    val onOpenAppInfo: () -> Unit,
    val onAllowNotifications: () -> Unit,
    val onTurnOnNfc: () -> Unit,
    val onFinish: () -> Unit,
    val addCoin: AddCoinCallbacks,
    val apps: AppsCallbacks,
)
