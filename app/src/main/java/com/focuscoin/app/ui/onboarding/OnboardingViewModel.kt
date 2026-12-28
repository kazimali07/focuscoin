package com.focuscoin.app.ui.onboarding

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.domain.SuggestedApps
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.ui.apps.AppCatalog
import com.focuscoin.app.ui.apps.AppsUiState
import com.focuscoin.app.ui.common.SystemStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * First-launch flow. Nothing is written to the block list until [finish]: ticks live in [selected]
 * and start out as the suggested apps that are installed (plus anything already blocked).
 */
class OnboardingViewModel(
    app: Application,
    private val container: AppContainer,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val system = SystemStatus(app)
    private val catalog = AppCatalog(container, viewModelScope)

    private val step = saved.getStateFlow(KEY_STEP, 1)
    private val helpOpen = saved.getStateFlow(KEY_HELP, false)
    private val query = MutableStateFlow("")
    private val selected = MutableStateFlow<Set<String>?>(null)
    private val readings = MutableStateFlow(Readings(system.nfc(), system.notificationsGranted()))
    private val finished = MutableStateFlow(false)

    private data class Readings(val nfc: NfcState, val notifications: Boolean)

    init {
        viewModelScope.launch {
            catalog.entries.collect { entries ->
                if (entries != null && selected.value == null) {
                    val installed = entries.map { it.packageName }.toSet()
                    val first = container.profileRepository.first()?.id
                    val blocked = first?.let { container.blockedAppRepository.packagesOf(it) }.orEmpty()
                    selected.value = blocked +
                        SuggestedApps.PACKAGES.filter { it in installed }
                }
            }
        }
    }

    private val appsState = combine(catalog.entries, query, selected) { entries, q, picked ->
        // Until the pre-selection is ready the list stays in its loading state.
        if (entries == null || picked == null) AppsUiState(loading = true, query = q)
        else AppCatalog.buildState(entries, q, picked, locked = false)
    }

    private data class Flow1(val step: Int, val help: Boolean, val readings: Readings, val finished: Boolean)

    private val flow1 = combine(step, helpOpen, readings, finished) { s, h, r, f -> Flow1(s, h, r, f) }

    val state: StateFlow<OnboardingUiState> = combine(flow1, container.serviceEnabled, appsState) { f, serviceOn, apps ->
        OnboardingUiState(
            step = f.step,
            serviceOn = serviceOn,
            notificationsApplicable = system.notificationsApplicable,
            notificationsGranted = f.readings.notifications,
            nfc = f.readings.nfc,
            helpOpen = f.help,
            apps = apps,
            finished = f.finished,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnboardingUiState())

    fun next() {
        if (step.value < ONBOARDING_STEPS) saved[KEY_STEP] = step.value + 1
    }

    /** Back one step; returns false when already on the first step. */
    fun back(): Boolean {
        if (step.value <= 1) return false
        saved[KEY_STEP] = step.value - 1
        return true
    }

    fun toggleHelp() {
        saved[KEY_HELP] = !helpOpen.value
    }

    fun refresh() {
        readings.value = Readings(system.nfc(), system.notificationsGranted())
    }

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun onToggle(packageName: String, checked: Boolean) {
        selected.update { current -> (current ?: emptySet()).let { if (checked) it + packageName else it - packageName } }
    }

    /** Writes the ticked apps to the first profile's block list (SPEC 13.5) and marks onboarding complete. */
    fun finish() {
        val picked = selected.value ?: emptySet()
        viewModelScope.launch {
            val blocked = container.blockedAppRepository
            container.profileRepository.first()?.id?.let { profileId ->
                val existing = blocked.packagesOf(profileId)
                picked.filter { it !in existing }.forEach { blocked.add(profileId, it) }
                existing.filter { it !in picked }.forEach { blocked.remove(profileId, it) }
            }
            container.prefs.setOnboardingComplete(true)
            finished.value = true
        }
    }

    private companion object {
        const val KEY_STEP = "step"
        const val KEY_HELP = "helpOpen"
    }
}
