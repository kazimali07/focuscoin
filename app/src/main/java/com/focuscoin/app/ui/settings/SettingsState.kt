package com.focuscoin.app.ui.settings

import com.focuscoin.app.nfc.NfcState
import java.time.LocalDate

data class SettingsUiState(
    val serviceOn: Boolean = false,
    val nfc: NfcState = NfcState.ON,
    val notificationsGranted: Boolean = true,
    val emergencyLeft: Int = 3,
    val emergencyAllowance: Int = 3,
    val resetDate: LocalDate = LocalDate.now(),
    val versionName: String = "",
    /** SPEC 14.7 "App PIN" row: On or Off. */
    val pinSet: Boolean = false,
)

data class SettingsCallbacks(
    val onBack: () -> Unit,
    val onOpenAccessibility: () -> Unit,
    val onTurnOnNfc: () -> Unit,
    val onAllowNotifications: () -> Unit,
    val onSetPin: () -> Unit = {},
    val onChangePin: () -> Unit = {},
    val onTurnOffPin: () -> Unit = {},
)
