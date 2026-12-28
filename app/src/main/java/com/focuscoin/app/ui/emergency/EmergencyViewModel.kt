package com.focuscoin.app.ui.emergency

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.domain.ActiveBlock
import com.focuscoin.app.domain.EmergencyPolicy
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * R8 and SPEC 13.5: a 60-second wait, then an explicit confirm, ending exactly one profile's session.
 * The wait resets whenever the screen stops being resumed.
 *
 * [candidates] are the profile ids the screen was opened for, in profile order (the blocking profiles,
 * a ProfileCard's profile, or the only profile); empty means every LOCKED profile. A candidate that is
 * no longer LOCKED drops out; once no candidate that allows emergency unlock is left the screen closes.
 * The chosen candidate is kept in [saved]. A coin that unlocks the chosen profile during the wait uses
 * no allowance and returns to the choice while another candidate is left.
 */
class EmergencyViewModel(
    @Suppress("UNUSED_PARAMETER") app: Application,
    private val container: AppContainer,
    private val candidates: List<Long> = emptyList(),
    private val saved: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private class Countdown(val counting: Boolean, val secondsLeft: Int)

    private val countdown = MutableStateFlow(Countdown(counting = false, secondsLeft = EmergencyPolicy.COUNTDOWN_SECONDS))
    private val done = MutableStateFlow(false)
    private val closed = MutableStateFlow(false)
    private val chosen = saved.getStateFlow(KEY_CHOSEN, NONE)
    private var job: Job? = null

    /** The profile the running (or finished) wait is for. */
    private var waitingFor: Long? = null
    private var hadTarget = target(container.activeBlocks.value, chosen.value) != null

    private val ticker = flow {
        while (true) {
            emit(container.clock.now())
            delay(CLOCK_MS)
        }
    }

    /** The candidates that are LOCKED now, in the given order. */
    private fun live(active: List<ActiveBlock>): List<ActiveBlock> {
        val ids = candidates.ifEmpty { active.map { it.profileId } }
        return ids.mapNotNull { id -> active.firstOrNull { it.profileId == id } }
    }

    /** The profile an unlock would end now: the chosen candidate if it still qualifies, else the first that does. */
    private fun target(active: List<ActiveBlock>, choice: Long): Long? {
        val live = live(active)
        return live.firstOrNull { it.profileId == choice && it.allowEmergency }?.profileId
            ?: EmergencyPolicy.firstUnlockable(live.map { it.profileId }, active)
    }

    init {
        viewModelScope.launch {
            container.activeBlocks.collect { active ->
                val target = target(active, chosen.value)
                if (target != null) hadTarget = true
                else if (hadTarget) closed.value = true
                // A coin ended the profile being waited for: no allowance used, back to the choice.
                val waited = waitingFor
                if (waited != null && live(active).none { it.profileId == waited }) {
                    reset()
                    saved[KEY_CHOSEN] = NONE
                }
            }
        }
    }

    private data class Timing(val countdown: Countdown, val done: Boolean, val closed: Boolean, val now: Long)

    private val timing = combine(countdown, done, closed, ticker) { cd, d, c, now -> Timing(cd, d, c, now) }

    val state: StateFlow<EmergencyUiState> = combine(
        container.sessionRepository.emergencyStatus,
        timing,
        container.activeBlocks,
        chosen,
        container.profileRepository.profiles,
    ) { status, t, active, choice, profiles ->
        EmergencyUiState(
            phase = when {
                !status.available -> EmergencyPhase.NONE
                t.done -> EmergencyPhase.DONE
                t.countdown.counting -> EmergencyPhase.COUNTING
                else -> EmergencyPhase.READY
            },
            secondsLeft = t.countdown.secondsLeft,
            countdownSeconds = EmergencyPolicy.COUNTDOWN_SECONDS,
            allowanceLeft = status.left,
            allowance = EmergencyPolicy.MONTHLY_ALLOWANCE,
            resetDate = status.resetDate,
            finished = t.closed,
            candidates = live(active).map { EmergencyCandidate(it.profileId, it.profileName, it.startedAt, it.allowEmergency) },
            selectedId = target(active, choice),
            multiProfile = profiles.size >= 2,
            nowMs = t.now,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EmergencyUiState())

    /** Chooses the candidate to end; only before the wait starts, and only one that allows emergency unlock. */
    fun select(profileId: Long) {
        if (job?.isActive == true || done.value) return
        val ok = live(container.activeBlocks.value).any { it.profileId == profileId && it.allowEmergency }
        if (ok) saved[KEY_CHOSEN] = profileId
    }

    fun start() {
        if (job?.isActive == true) return
        val target = target(container.activeBlocks.value, chosen.value) ?: return
        waitingFor = target
        // Pin the choice so the wait and the unlock are for the same profile.
        saved[KEY_CHOSEN] = target
        done.value = false
        val startedAt = container.clock.now()
        countdown.value = Countdown(true, EmergencyPolicy.COUNTDOWN_SECONDS)
        job = viewModelScope.launch {
            while (true) {
                val elapsed = container.clock.now() - startedAt
                val left = EmergencyPolicy.COUNTDOWN_SECONDS - (elapsed / 1000).toInt()
                if (left <= 0) {
                    countdown.value = Countdown(false, 0)
                    done.value = true
                    return@launch
                }
                countdown.value = Countdown(true, left)
                delay(TICK_MS)
            }
        }
    }

    /** The screen stopped being resumed: the wait restarts. */
    fun reset() {
        job?.cancel()
        job = null
        waitingFor = null
        done.value = false
        countdown.value = Countdown(false, EmergencyPolicy.COUNTDOWN_SECONDS)
    }

    /**
     * "Keep session locked": resets the wait. Returns true when the screen should close (one
     * candidate, as in v1.1); with two or more it returns to the choice (SPEC 13.5).
     */
    fun keepLocked(): Boolean {
        reset()
        return live(container.activeBlocks.value).size < 2
    }

    fun confirm() {
        if (!done.value) return
        val target = waitingFor ?: target(container.activeBlocks.value, chosen.value)
        viewModelScope.launch {
            target?.let { container.sessionRepository.emergencyUnlock(it) }
            closed.value = true
        }
    }

    private companion object {
        const val TICK_MS = 250L
        const val CLOCK_MS = 1_000L
        const val KEY_CHOSEN = "chosenProfileId"
        const val NONE = -1L
    }
}
