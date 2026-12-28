package com.focuscoin.app.ui.websites

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.data.AddSiteResult
import com.focuscoin.app.ui.navigation.Routes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Blocked websites of one profile, the route's `websites/{profileId}` argument (SPEC 13.5). Without
 * an argument it acts on the first profile. Multi-profile, the profile name is shown above the title.
 */
class WebsitesViewModel(private val container: AppContainer, private val saved: SavedStateHandle) : ViewModel() {
    private val input = saved.getStateFlow(KEY_INPUT, "")
    private val error = MutableStateFlow<WebsiteInputError?>(null)
    private val repository get() = container.blockedSiteRepository

    /** The profile this screen edits. */
    val profileId: Long = saved.get<Long>(Routes.ARG_PROFILE_ID) ?: container.profileRepository.first()?.id ?: 0L

    private fun label(): String? =
        if (container.profileRepository.isMultiProfile) container.profileRepository.find(profileId)?.name else null

    private fun current() = WebsitesUiState(
        sites = repository.domainsOf(profileId).sorted(),
        locked = container.sessionRepository.isLocked(profileId),
        input = input.value,
        error = error.value,
        profileLabel = label(),
        blockAdult = container.profileRepository.find(profileId)?.blockAdult ?: false,
        adultCount = container.adultDomainCount,
    )

    private data class ProfileState(val domains: Set<String>, val locked: Boolean, val label: String?, val blockAdult: Boolean)

    private val profileState = combine(
        repository.domainsFlow(profileId),
        container.sessionRepository.lockedFlow(profileId),
        container.profileRepository.profiles,
    ) { domains, locked, profiles ->
        val profile = profiles.firstOrNull { it.id == profileId }
        ProfileState(domains, locked, if (profiles.size >= 2) profile?.name else null, profile?.blockAdult ?: false)
    }

    val state: StateFlow<WebsitesUiState> = combine(profileState, input, error) { p, text, err ->
        WebsitesUiState(
            sites = p.domains.sorted(),
            locked = p.locked,
            input = text,
            error = err,
            profileLabel = p.label,
            blockAdult = p.blockAdult,
            adultCount = container.adultDomainCount,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), current())

    /** SPEC 14.1: turning the switch off is refused by the repository while the profile is LOCKED. */
    fun setBlockAdult(on: Boolean) {
        viewModelScope.launch { container.profileRepository.setBlockAdult(profileId, on) }
    }

    /** Editing the field clears a previous error. */
    fun onInputChange(value: String) {
        saved[KEY_INPUT] = value
        error.value = null
    }

    fun add() {
        val text = input.value
        if (text.isBlank()) return
        viewModelScope.launch {
            when (val result = repository.add(profileId, text)) {
                is AddSiteResult.Added -> {
                    saved[KEY_INPUT] = ""
                    error.value = null
                }
                AddSiteResult.Invalid -> error.value = WebsiteInputError.Invalid
                is AddSiteResult.Duplicate -> error.value = WebsiteInputError.Duplicate(result.domain)
                // The profile was deleted while this screen was open; nothing to add it to.
                AddSiteResult.NoProfile -> Unit
            }
        }
    }

    /** Refused by the repository while the profile is LOCKED (R14). */
    fun remove(domain: String) {
        viewModelScope.launch { repository.remove(profileId, domain) }
    }

    private companion object {
        const val KEY_INPUT = "input"
    }
}
