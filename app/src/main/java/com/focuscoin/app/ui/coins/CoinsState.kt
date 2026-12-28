package com.focuscoin.app.ui.coins

import com.focuscoin.app.data.CoinRepository

/** [deleteEnabled] is false while the coin's profile is LOCKED (R6). */
data class CoinItem(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val lastUsedAt: Long?,
    val launchRecordWritten: Boolean,
    val deleteEnabled: Boolean = true,
)

/** The coins of one profile, under a header with [profileName] when multi-profile (SPEC 13.5). */
data class CoinSection(val profileId: Long, val profileName: String, val coins: List<CoinItem>)

/**
 * Coins tab. [sections] are in profile order; a profile without coins has none. [anyLocked] shows the
 * session notice. "Add coin" is always enabled: a coin can always go to a new profile (SPEC 13.5).
 */
data class CoinsUiState(
    val sections: List<CoinSection> = emptyList(),
    val multiProfile: Boolean = false,
    val anyLocked: Boolean = false,
    val nowMs: Long = 0L,
) {
    val coins: List<CoinItem> get() = sections.flatMap { it.coins }
}

data class CoinsCallbacks(
    val onAddCoin: () -> Unit,
    val onRename: (id: Long, name: String) -> Unit,
    val onDelete: (id: Long) -> Unit,
)

/** Coin name rules shared by the rename dialog and the add-coin flow. */
object CoinName {
    const val MAX_LENGTH = CoinRepository.MAX_NAME_LENGTH
    fun isValid(name: String): Boolean = CoinRepository.cleanName(name) != null
}
