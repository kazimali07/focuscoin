package com.focuscoin.app.ui.emergency

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuscoin.app.ui.common.fcViewModel
import com.focuscoin.app.ui.navigation.Routes

/**
 * The emergency screen. Inside the navigation graph the candidates come from the route. While the app
 * is locked (SPEC 14.5 P3) it is shown outside the graph: [pass] then gives the candidates and a key that
 * is new for each request, so every request gets a fresh screen.
 */
@Composable
fun EmergencyRoute(onClose: () -> Unit, pass: EmergencyPass? = null) {
    val vm = if (pass == null) {
        fcViewModel { app, container, saved ->
            EmergencyViewModel(app, container, Routes.parseCandidates(saved.get<String>(Routes.ARG_CANDIDATES)), saved)
        }
    } else {
        fcViewModel(key = "emergency-pass-${pass.key}") { app, container, saved ->
            EmergencyViewModel(app, container, pass.candidates, saved)
        }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    // R8: the wait restarts if the screen stops being resumed.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.reset() }
    LaunchedEffect(state.finished) { if (state.finished) onClose() }
    val callbacks = remember(vm, onClose) {
        EmergencyCallbacks(
            onClose = onClose,
            onStart = vm::start,
            onConfirm = vm::confirm,
            onKeepLocked = { if (vm.keepLocked()) onClose() },
            onSelect = vm::select,
        )
    }
    EmergencyScreen(state, callbacks)
}

/** An Emergency unlock request that arrived while the app was locked (SPEC 14.5 P3). */
data class EmergencyPass(val candidates: List<Long>, val key: Long)
