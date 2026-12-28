package com.focuscoin.app.ui.common

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.focuscoin.app.AppContainer
import com.focuscoin.app.appContainer
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.nfc.NfcStatus

/** Creates (or restores) a ViewModel that receives the application, its container and saved state. */
@Composable
inline fun <reified VM : ViewModel> fcViewModel(
    crossinline create: (app: Application, container: AppContainer, saved: SavedStateHandle) -> VM,
): VM = viewModel(
    factory = viewModelFactory {
        initializer {
            val app = this[APPLICATION_KEY] as Application
            create(app, app.appContainer, createSavedStateHandle())
        }
    },
)

/** As [fcViewModel], but one instance per [key] in the current store (for several of one type in a store). */
@Composable
inline fun <reified VM : ViewModel> fcViewModel(
    key: String,
    crossinline create: (app: Application, container: AppContainer, saved: SavedStateHandle) -> VM,
): VM = viewModel(
    key = key,
    factory = viewModelFactory {
        initializer {
            val app = this[APPLICATION_KEY] as Application
            create(app, app.appContainer, createSavedStateHandle())
        }
    },
)

/** Point-in-time readings that are not observable; ViewModels re-read them when the screen resumes. */
class SystemStatus(private val app: Application) {
    fun nfc(): NfcState = NfcStatus.state(app)

    val notificationsApplicable: Boolean get() = Build.VERSION.SDK_INT >= 33

    fun notificationsGranted(): Boolean =
        !notificationsApplicable ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}
