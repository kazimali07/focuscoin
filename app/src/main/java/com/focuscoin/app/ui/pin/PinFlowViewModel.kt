package com.focuscoin.app.ui.pin

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.data.PinStore
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.nfc.ScannedTag
import com.focuscoin.app.ui.common.SystemStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why the PIN screen is showing (SPEC 14.7). */
enum class PinPurpose {
    /** The app is locked (P2); "Forgot PIN?" leads to the coin reset (P5). */
    UNLOCK,

    /** Settings "Set PIN". */
    SET,

    /** Settings "Change": current PIN, then a new one. */
    CHANGE,

    /** Settings "Turn off": current PIN, then the PIN is removed. */
    TURN_OFF,
}

enum class PinStep { ENTER, CURRENT, CHOOSE, CONFIRM, RESET }

/** How a flow ended; the screen turns it into navigation and a snackbar. */
enum class PinDone { UNLOCKED, SET, CHANGED, TURNED_OFF, RESET }

data class PinFlowState(
    val purpose: PinPurpose,
    val step: PinStep,
    val active: Boolean,
    val digits: Int = 0,
    val wrong: Boolean = false,
    val mismatch: Boolean = false,
    val waitSeconds: Int = 0,
    val unregistered: Boolean = false,
    val nfc: NfcState = NfcState.ON,
    val busy: Boolean = false,
    val done: PinDone? = null,
) {
    fun pinUi(): PinUiState = PinUiState(
        title = when (step) {
            PinStep.ENTER -> PinTitle.ENTER
            PinStep.CURRENT -> PinTitle.CURRENT
            PinStep.CHOOSE -> PinTitle.CHOOSE
            PinStep.CONFIRM, PinStep.RESET -> PinTitle.CONFIRM
        },
        digits = digits,
        wrong = wrong,
        mismatch = mismatch,
        waitSeconds = waitSeconds,
        showForgot = purpose == PinPurpose.UNLOCK && step == PinStep.ENTER,
        showClose = purpose != PinPurpose.UNLOCK,
        busy = busy,
    )

    fun resetUi(): ResetUiState = ResetUiState(nfc = nfc, unregistered = unregistered)
}

/**
 * Every PIN entry (SPEC 14.5, 14.7). The gate instance ([PinPurpose.UNLOCK]) is always active and starts
 * over each time the app locks; it reports [PinDone.UNLOCKED] or [PinDone.RESET] and the gate screen then
 * calls `AppLock.unlock()`; the Settings instance is started with [start] and closes on [cancel] or
 * when it is done. Typed digits live only in memory here and are dropped as soon as they are used.
 */
class PinFlowViewModel(
    app: Application,
    private val container: AppContainer,
    gate: Boolean,
) : ViewModel() {
    private val system = SystemStatus(app)
    private val pinStore: PinStore get() = container.pinStore
    private val entry = StringBuilder()
    private var chosen: String? = null
    private var countdown: Job? = null

    private val _state = MutableStateFlow(
        if (gate) initial(PinPurpose.UNLOCK, active = true)
        else PinFlowState(purpose = PinPurpose.SET, step = PinStep.CHOOSE, active = false),
    )
    val state: StateFlow<PinFlowState> = _state.asStateFlow()

    init {
        if (gate) {
            // Each new lock starts at "Enter your PIN" with nothing typed.
            viewModelScope.launch { container.appLock.locked.collect { if (it) start(PinPurpose.UNLOCK) } }
        }
    }

    private fun initial(purpose: PinPurpose, active: Boolean) = PinFlowState(
        purpose = purpose,
        step = when (purpose) {
            PinPurpose.UNLOCK -> PinStep.ENTER
            PinPurpose.SET -> PinStep.CHOOSE
            PinPurpose.CHANGE, PinPurpose.TURN_OFF -> PinStep.CURRENT
        },
        active = active,
        nfc = system.nfc(),
    )

    fun start(purpose: PinPurpose) {
        entry.clear()
        chosen = null
        countdown?.cancel()
        _state.value = initial(purpose, active = true)
        startCountdownIfWaiting()
    }

    /** Settings: leave the flow without changing anything. */
    fun cancel() {
        entry.clear()
        chosen = null
        countdown?.cancel()
        _state.update { it.copy(active = false, digits = 0, done = null) }
    }

    /** The screen handled [PinFlowState.done]. */
    fun consumeDone() {
        _state.update { it.copy(done = null, active = it.purpose == PinPurpose.UNLOCK) }
    }

    fun digit(d: Int) {
        val s = _state.value
        if (!s.active || s.busy || s.waitSeconds > 0 || s.step == PinStep.RESET || d !in 0..9) return
        if (entry.length >= PinStore.PIN_LENGTH) return
        entry.append(('0' + d))
        _state.update { it.copy(digits = entry.length, wrong = false, mismatch = if (entry.length == 1) false else it.mismatch) }
        if (entry.length == PinStore.PIN_LENGTH) submit()
    }

    fun delete() {
        val s = _state.value
        if (s.busy || s.waitSeconds > 0 || entry.isEmpty()) return
        entry.setLength(entry.length - 1)
        _state.update { it.copy(digits = entry.length) }
    }

    /** "Forgot PIN?" (gate only). */
    fun forgot() {
        if (_state.value.purpose != PinPurpose.UNLOCK) return
        entry.clear()
        _state.update { it.copy(step = PinStep.RESET, digits = 0, wrong = false, unregistered = false, nfc = system.nfc()) }
    }

    /**
     * Back inside the flow. On the gate: from the reset screen or a new PIN back to "Enter your PIN"; false on
     * "Enter your PIN" itself (Back then leaves the app). In Settings: always closes the flow.
     */
    fun back(): Boolean {
        val s = _state.value
        if (s.purpose != PinPurpose.UNLOCK) {
            cancel()
            return true
        }
        if (s.step == PinStep.ENTER) return false
        start(PinPurpose.UNLOCK)
        return true
    }

    fun refreshNfc() {
        _state.update { it.copy(nfc = system.nfc()) }
    }

    /**
     * A tag while the reset screen holds the scanner (P5). The tap never reaches TapHandler: no profile
     * changes and no session is written. A registered coin opens "Choose a PIN"; any other tag only shows
     * "That coin isn't registered."
     */
    fun onScanned(tag: ScannedTag) {
        if (_state.value.step != PinStep.RESET) return
        viewModelScope.launch {
            val coin = container.coinRepository.findByUid(tag.uidHex)
            if (_state.value.step != PinStep.RESET) return@launch
            if (coin != null) {
                container.nfcRouter.hold(tag.tag)
                entry.clear()
                chosen = null
                // A P4 wait limits checking the old PIN, not choosing a new one after a coin.
                countdown?.cancel()
                _state.update {
                    it.copy(step = PinStep.CHOOSE, digits = 0, unregistered = false, wrong = false, mismatch = false, waitSeconds = 0)
                }
            } else {
                _state.update { it.copy(unregistered = true) }
            }
        }
    }

    private fun submit() {
        val pin = entry.toString()
        entry.clear()
        when (_state.value.step) {
            PinStep.ENTER, PinStep.CURRENT -> check(pin)
            PinStep.CHOOSE -> {
                chosen = pin
                _state.update { it.copy(step = PinStep.CONFIRM, digits = 0, mismatch = false) }
            }
            PinStep.CONFIRM -> confirm(pin)
            PinStep.RESET -> Unit
        }
    }

    private fun check(pin: String) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            when (val result = pinStore.verify(pin)) {
                PinStore.Result.Ok -> when (_state.value.purpose) {
                    PinPurpose.UNLOCK -> finish(PinDone.UNLOCKED)
                    PinPurpose.CHANGE -> _state.update { it.copy(busy = false, step = PinStep.CHOOSE, digits = 0) }
                    PinPurpose.TURN_OFF -> {
                        pinStore.clear()
                        finish(PinDone.TURNED_OFF)
                    }
                    PinPurpose.SET -> finish(null)
                }
                PinStore.Result.Wrong -> _state.update { it.copy(busy = false, digits = 0, wrong = true) }
                is PinStore.Result.Wait -> {
                    _state.update { it.copy(busy = false, digits = 0, wrong = false) }
                    startCountdown(result.untilMillis)
                }
            }
        }
    }

    private fun confirm(pin: String) {
        val first = chosen
        chosen = null
        if (first != pin) {
            // P1 copy: back to "Choose a PIN" with "Those didn't match. Try again."
            _state.update { it.copy(step = PinStep.CHOOSE, digits = 0, mismatch = true) }
            return
        }
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            when (_state.value.purpose) {
                PinPurpose.SET -> finish(if (pinStore.set(pin)) PinDone.SET else null)
                PinPurpose.CHANGE -> finish(if (pinStore.replace(pin)) PinDone.CHANGED else null)
                // P5: the old PIN stayed valid until now; the coin reset also clears the wrong count.
                PinPurpose.UNLOCK -> finish(if (pinStore.replace(pin)) PinDone.RESET else null)
                PinPurpose.TURN_OFF -> finish(null)
            }
        }
    }

    /**
     * Ends the flow with [done] for the screen to act on (the gate unlocks the app; Settings shows its
     * snackbar). null ends a Settings flow silently; the gate then starts over.
     */
    private fun finish(done: PinDone?) {
        countdown?.cancel()
        val gate = _state.value.purpose == PinPurpose.UNLOCK
        if (gate && done == null) {
            start(PinPurpose.UNLOCK)
            return
        }
        _state.update {
            it.copy(busy = false, digits = 0, wrong = false, mismatch = false, waitSeconds = 0, done = done, active = gate || done != null)
        }
    }

    private fun startCountdownIfWaiting() {
        pinStore.waitingUntil()?.let(::startCountdown)
    }

    /** P4: keypad disabled with "Try again in {n} s", counting down by the container clock. */
    private fun startCountdown(until: Long) {
        countdown?.cancel()
        countdown = viewModelScope.launch {
            while (true) {
                val left = until - container.clock.now()
                if (left <= 0) {
                    _state.update { it.copy(waitSeconds = 0) }
                    break
                }
                _state.update { it.copy(waitSeconds = ((left + 999) / 1000).toInt()) }
                delay((left - 1) % 1000 + 1)
            }
        }
    }

    override fun onCleared() {
        entry.clear()
        chosen = null
    }
}
