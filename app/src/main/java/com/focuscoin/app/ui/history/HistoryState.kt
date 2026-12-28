package com.focuscoin.app.ui.history

import com.focuscoin.app.domain.EndReason

enum class DayKind { TODAY, YESTERDAY, DATE }

data class HistoryRow(
    val id: Long,
    val startMs: Long,
    /** Null for the active session. */
    val endMs: Long?,
    val durationMs: Long,
    /** Null for the active session. */
    val reason: EndReason?,
    val blockedAttempts: Int,
    /** The profile name copied into the session (SPEC 13.3). */
    val profileName: String = "",
)

data class HistoryGroup(val kind: DayKind, val dayStartMs: Long, val rows: List<HistoryRow>)

data class HistoryUiState(
    val weekMs: Long = 0L,
    val sessionCount: Int = 0,
    val emergencyUsed: Int = 0,
    val emergencyAllowance: Int = 3,
    val groups: List<HistoryGroup> = emptyList(),
    /** Each row shows its profile chip: multi-profile, or the sessions carry more than one profile name (SPEC 13.5). */
    val showProfile: Boolean = false,
)
