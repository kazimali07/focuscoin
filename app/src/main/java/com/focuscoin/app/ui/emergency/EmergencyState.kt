package com.focuscoin.app.ui.emergency

import java.time.LocalDate

enum class EmergencyPhase { READY, COUNTING, DONE, NONE }

/** A LOCKED profile the screen was opened for (SPEC 13.5). [allowEmergency] false shows "Emergency unlock is off". */
data class EmergencyCandidate(val id: Long, val name: String, val startedAtMs: Long, val allowEmergency: Boolean)

data class EmergencyUiState(
    val phase: EmergencyPhase = EmergencyPhase.READY,
    val secondsLeft: Int = 60,
    val countdownSeconds: Int = 60,
    val allowanceLeft: Int = 3,
    val allowance: Int = 3,
    val resetDate: LocalDate = LocalDate.now(),
    /** True when the screen should close (unlocked, or a coin ended the session meanwhile). */
    val finished: Boolean = false,
    /** The candidates that are still LOCKED, in the order given; a candidate that unlocks drops out. */
    val candidates: List<EmergencyCandidate> = emptyList(),
    /** The profile an unlock ends: the chosen candidate, or the first that allows emergency unlock. */
    val selectedId: Long? = null,
    val multiProfile: Boolean = false,
    val nowMs: Long = 0L,
) {
    val selected: EmergencyCandidate? get() = candidates.firstOrNull { it.id == selectedId }

    /** Two or more candidates: the "Which profile?" group. */
    val choosing: Boolean get() = candidates.size >= 2

    /** The radio rows are disabled once the wait starts. */
    val choiceEnabled: Boolean get() = phase == EmergencyPhase.READY

    fun elapsedMs(candidate: EmergencyCandidate): Long = (nowMs - candidate.startedAtMs).coerceAtLeast(0)
}

data class EmergencyCallbacks(
    val onClose: () -> Unit,
    val onStart: () -> Unit,
    val onConfirm: () -> Unit,
    val onKeepLocked: () -> Unit,
    val onSelect: (profileId: Long) -> Unit = {},
)
