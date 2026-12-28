package com.focuscoin.app.ui.apps

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.data.Profile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Apps tab (SPEC 13.5): shows one profile at a time, the selected profile. It is the first profile by
 * default and is kept in [saved], so it survives process recreation; a deleted selection falls back to
 * the first profile. Search and the app list act on the selected profile.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppsViewModel(
    @Suppress("UNUSED_PARAMETER") app: Application,
    private val container: AppContainer,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val catalog = AppCatalog(container, viewModelScope)
    private val query = MutableStateFlow("")
    private val selectedId = saved.getStateFlow(KEY_SELECTED, NONE)

    /** The selected profile, or the first one when nothing (or a deleted profile) is selected. */
    private val selected: Flow<Profile> =
        combine(container.profileRepository.profiles, selectedId) { profiles, id ->
            profiles.firstOrNull { it.id == id } ?: profiles.first()
        }.distinctUntilChanged()

    private data class ProfileState(
        val profile: Profile,
        val blocked: Set<String>,
        val locked: Boolean,
        val siteCount: Int,
    )

    private val profileState = selected.flatMapLatest { profile ->
        combine(
            container.blockedAppRepository.packagesFlow(profile.id),
            container.sessionRepository.lockedFlow(profile.id),
            container.blockedSiteRepository.domainsFlow(profile.id),
        ) { blocked, locked, domains -> ProfileState(profile, blocked, locked, domains.size) }
    }

    val state: StateFlow<AppsUiState> = combine(
        catalog.entries, query, profileState, container.profileRepository.profiles,
    ) { entries, q, p, profiles ->
        AppCatalog.buildState(entries, q, p.blocked, locked = p.locked).copy(
            blockedSiteCount = p.siteCount,
            blockAdult = p.profile.blockAdult,
            profiles = profiles.map { ProfileChoice(it.id, it.name) },
            selectedProfileId = p.profile.id,
            selectedProfileName = p.profile.name,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppsUiState())

    /** Selects [profileId] if it exists; otherwise the selection stays. */
    fun select(profileId: Long) {
        if (container.profileRepository.find(profileId) != null) saved[KEY_SELECTED] = profileId
    }

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun onToggle(packageName: String, checked: Boolean) {
        val profileId = currentProfileId() ?: return
        viewModelScope.launch {
            if (checked) container.blockedAppRepository.add(profileId, packageName)
            else container.blockedAppRepository.remove(profileId, packageName)
        }
    }

    /** The profile the tab acts on right now. */
    fun currentProfileId(): Long? {
        val profiles = container.profileRepository.profiles.value
        return (profiles.firstOrNull { it.id == selectedId.value } ?: profiles.firstOrNull())?.id
    }

    private companion object {
        const val KEY_SELECTED = "selectedProfileId"
        const val NONE = -1L
    }
}
