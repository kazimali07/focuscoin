package com.focuscoin.app.ui.profile

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.domain.Profiles
import com.focuscoin.app.domain.WriteResult
import com.focuscoin.app.ui.navigation.Routes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Profile settings for the route's `profile/{profileId}` argument (SPEC 13.5). Which dialog is open is
 * kept in [saved], so it survives process recreation. Every guard is also enforced by the repository.
 */
class ProfileSettingsViewModel(private val container: AppContainer, private val saved: SavedStateHandle) : ViewModel() {
    val profileId: Long = saved.get<Long>(Routes.ARG_PROFILE_ID) ?: 0L

    private val renaming = saved.getStateFlow(KEY_RENAMING, false)
    private val confirmingDelete = saved.getStateFlow(KEY_DELETING, false)
    private val duplicateName = MutableStateFlow<String?>(null)
    /** IDLE, RUNNING while a delete is in flight, DONE once it succeeded. */
    private val deletePhase = MutableStateFlow(DeletePhase.IDLE)
    private var lastName = container.profileRepository.find(profileId)?.name.orEmpty()

    private enum class DeletePhase { IDLE, RUNNING, DONE }

    private data class Dialogs(val renaming: Boolean, val duplicate: String?, val deleting: Boolean, val phase: DeletePhase)

    private val dialogs = combine(renaming, duplicateName, confirmingDelete, deletePhase) { r, d, c, x -> Dialogs(r, d, c, x) }

    val state: StateFlow<ProfileSettingsUiState> = combine(
        container.profileRepository.profiles,
        container.sessionRepository.lockedFlow(profileId),
        dialogs,
    ) { profiles, locked, d ->
        val profile = profiles.firstOrNull { it.id == profileId }
        if (profile != null) lastName = profile.name
        ProfileSettingsUiState(
            // A profile that vanishes during this screen's own delete is not "gone for another reason".
            found = profile != null || d.phase != DeletePhase.IDLE,
            name = lastName,
            allowEmergency = profile?.allowEmergency ?: true,
            locked = locked,
            onlyProfile = profiles.size <= 1,
            renaming = d.renaming && profile != null,
            duplicateName = d.duplicate,
            confirmingDelete = d.deleting && profile != null,
            deleted = d.phase == DeletePhase.DONE,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial())

    private fun initial(): ProfileSettingsUiState {
        val profile = container.profileRepository.find(profileId)
        return ProfileSettingsUiState(
            found = profile != null,
            name = profile?.name.orEmpty(),
            allowEmergency = profile?.allowEmergency ?: true,
            locked = container.sessionRepository.isLocked(profileId),
            onlyProfile = !container.profileRepository.isMultiProfile,
            renaming = renaming.value && profile != null,
            confirmingDelete = confirmingDelete.value && profile != null,
        )
    }

    fun startRename() {
        duplicateName.value = null
        saved[KEY_RENAMING] = true
    }

    /** Editing the name clears a previous duplicate error. */
    fun onRenameTextChange() {
        duplicateName.value = null
    }

    fun dismissRename() {
        duplicateName.value = null
        saved[KEY_RENAMING] = false
    }

    /** Saves [name]; a name taken by another profile keeps the dialog open with the error. */
    fun rename(name: String) {
        if (Profiles.cleanName(name) == null) return
        viewModelScope.launch {
            when (container.profileRepository.rename(profileId, name)) {
                WriteResult.OK -> dismissRename()
                WriteResult.DUPLICATE_PROFILE_NAME -> {
                    val taken = container.profileRepository.profiles.value
                        .firstOrNull { it.id != profileId && Profiles.sameName(it.name, name) }?.name
                    duplicateName.value = taken ?: Profiles.cleanName(name)
                }
                WriteResult.NOT_FOUND -> dismissRename()
                else -> Unit
            }
        }
    }

    /** Turning the switch on is refused while the profile is LOCKED (R6, R14). */
    fun setAllowEmergency(allow: Boolean) {
        viewModelScope.launch { container.profileRepository.setAllowEmergency(profileId, allow) }
    }

    fun requestDelete() {
        if (state.value.deleteEnabled) saved[KEY_DELETING] = true
    }

    fun dismissDelete() {
        saved[KEY_DELETING] = false
    }

    fun confirmDelete() {
        if (deletePhase.value != DeletePhase.IDLE) return
        deletePhase.value = DeletePhase.RUNNING
        viewModelScope.launch {
            val result = container.profileRepository.delete(profileId)
            saved[KEY_DELETING] = false
            deletePhase.value = if (result == WriteResult.OK) DeletePhase.DONE else DeletePhase.IDLE
        }
    }

    private companion object {
        const val KEY_RENAMING = "renaming"
        const val KEY_DELETING = "confirmingDelete"
    }
}
