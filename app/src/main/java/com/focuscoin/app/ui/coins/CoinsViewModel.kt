package com.focuscoin.app.ui.coins

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Coins tab (SPEC 6.4, 13.5): coins grouped by profile; delete disabled for coins of a LOCKED profile. */
class CoinsViewModel(@Suppress("UNUSED_PARAMETER") app: Application, private val container: AppContainer) : ViewModel() {
    val state: StateFlow<CoinsUiState> = combine(
        container.coinRepository.coins,
        container.profileRepository.profiles,
        container.activeBlocks,
    ) { coins, profiles, active ->
        val locked = active.map { it.profileId }.toSet()
        CoinsUiState(
            sections = profiles.mapNotNull { profile ->
                val own = coins.filter { it.profileId == profile.id }
                if (own.isEmpty()) null
                else CoinSection(
                    profileId = profile.id,
                    profileName = profile.name,
                    coins = own.map {
                        CoinItem(it.id, it.name, it.createdAt, it.lastUsedAt, it.launchRecordWritten, deleteEnabled = profile.id !in locked)
                    },
                )
            },
            multiProfile = profiles.size >= 2,
            anyLocked = active.isNotEmpty(),
            nowMs = container.clock.now(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoinsUiState())

    fun rename(id: Long, name: String) {
        viewModelScope.launch { container.coinRepository.rename(id, name) }
    }

    /** Refused by the repository while the coin's profile is LOCKED (R6). */
    fun delete(id: Long) {
        viewModelScope.launch { container.coinRepository.delete(id) }
    }
}
