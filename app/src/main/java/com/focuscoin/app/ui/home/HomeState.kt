package com.focuscoin.app.ui.home

import com.focuscoin.app.domain.DayTotal
import com.focuscoin.app.ui.apps.AppEntry

enum class HomeAlert { SERVICE_OFF, NFC_OFF, NO_COINS, NOTHING_TO_BLOCK }

/**
 * One profile as Home shows it (SPEC 13.5): a ProfileCard multi-profile, the hero single-profile.
 * [apps] and [sites] count its block list; [startedAtMs] is its session start while [locked].
 */
data class ProfileCardState(
    val id: Long,
    val name: String,
    val locked: Boolean = false,
    val startedAtMs: Long = 0L,
    val apps: Int = 0,
    val sites: Int = 0,
    val hasCoin: Boolean = true,
    val allowEmergency: Boolean = true,
    /** "Block adult sites" is on (SPEC 14.4). */
    val adult: Boolean = false,
) {
    /** Nothing to block: no apps, no websites and the adult switch off (SPEC 14.4). */
    val listEmpty: Boolean get() = apps == 0 && sites == 0 && !adult
}

data class HomeUiState(
    /** Every profile in profile order; exactly one single-profile. */
    val profiles: List<ProfileCardState> = emptyList(),
    val nowMs: Long = 0L,
    /** Blocked apps over all profiles, for the blocked-apps row. */
    val blockedCount: Int = 0,
    /** Up to five blocked apps, alphabetical, for the icon stack. */
    val blockedIcons: List<AppEntry> = emptyList(),
    val alerts: List<HomeAlert> = emptyList(),
    /** The profile the "Nothing to block" alert names: the first with a coin and an empty block list. */
    val nothingToBlock: ProfileCardState? = null,
    val todayMs: Long = 0L,
    val weekMs: Long = 0L,
    /** Seven days, oldest first, ending today. */
    val days: List<DayTotal> = emptyList(),
) {
    val multiProfile: Boolean get() = profiles.size >= 2

    /** "Any locked" (R1). */
    val locked: Boolean get() = profiles.any { it.locked }

    /** The profile the single-profile hero describes. */
    val single: ProfileCardState? get() = profiles.firstOrNull()

    fun elapsedMs(profile: ProfileCardState): Long = (nowMs - profile.startedAtMs).coerceAtLeast(0)
}

data class HomeCallbacks(
    val onOpenSettings: () -> Unit,
    val onAlertAction: (HomeAlert) -> Unit,
    /** Opens Emergency unlock (SPEC 6.9) with that profile as its candidate. */
    val onEmergencyUnlock: (profileId: Long) -> Unit,
    /** Opens the Apps tab, with that profile selected when not null. */
    val onOpenApps: (profileId: Long?) -> Unit,
)
