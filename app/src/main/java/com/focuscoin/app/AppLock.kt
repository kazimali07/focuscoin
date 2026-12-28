package com.focuscoin.app

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Whether the app's screens are behind the PIN (SPEC 14.5 P2, P7; 14.6).
 *
 * Locked at construction (process start) exactly when [pinSet] is true. [unlock] after a right PIN or a
 * coin reset; [relock] when the app leaves the foreground ([observe] wires it to `ON_STOP` of the process
 * lifecycle). Setting a PIN does not lock; removing it unlocks.
 */
class AppLock(private val pinSet: StateFlow<Boolean>, scope: CoroutineScope) {
    private val _locked = MutableStateFlow(pinSet.value)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    init {
        scope.launch { pinSet.collect { set -> if (!set) _locked.value = false } }
    }

    fun unlock() {
        _locked.value = false
    }

    /** The app left the foreground: lock again if a PIN is set. */
    fun relock() {
        if (pinSet.value) _locked.value = true
    }

    /** Relocks on every `ON_STOP` of [lifecycle] (the process lifecycle in the app). Main thread. */
    fun observe(lifecycle: Lifecycle) {
        lifecycle.addObserver(LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) relock() })
    }
}
