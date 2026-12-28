package com.focuscoin.app.ui.settings

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.ui.common.SystemStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

class SettingsViewModel(private val app: Application, container: AppContainer) : ViewModel() {
    private val system = SystemStatus(app)
    private val readings = MutableStateFlow(Readings(system.nfc(), system.notificationsGranted()))

    private data class Readings(val nfc: NfcState, val notifications: Boolean)

    private val version: String = try {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
    } catch (_: Exception) {
        ""
    }

    val state: StateFlow<SettingsUiState> = combine(
        container.serviceEnabled,
        readings,
        container.sessionRepository.emergencyStatus,
        container.pinStore.isSet,
    ) { serviceOn, r, emergency, pinSet ->
        SettingsUiState(
            pinSet = pinSet,
            serviceOn = serviceOn,
            nfc = r.nfc,
            notificationsGranted = r.notifications,
            emergencyLeft = emergency.left,
            emergencyAllowance = com.focuscoin.app.domain.EmergencyPolicy.MONTHLY_ALLOWANCE,
            resetDate = emergency.resetDate,
            versionName = version,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsUiState(versionName = version, pinSet = container.pinStore.isSet.value),
    )

    /** Re-read NFC and notification permission; call on resume. */
    fun refresh() {
        readings.value = Readings(system.nfc(), system.notificationsGranted())
    }
}
