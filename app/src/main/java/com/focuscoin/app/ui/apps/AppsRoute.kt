package com.focuscoin.app.ui.apps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuscoin.app.ui.common.fcViewModel

/**
 * [requestedProfileId] asks the tab to select that profile (Home card, tap result, after a delete or a
 * new profile); [onRequestHandled] clears the request once applied. The Websites and Profile settings
 * rows open their routes for the selected profile.
 */
@Composable
fun AppsRoute(
    requestedProfileId: Long?,
    onRequestHandled: () -> Unit,
    onOpenWebsites: (profileId: Long) -> Unit,
    onOpenProfileSettings: (profileId: Long) -> Unit,
) {
    val vm = fcViewModel { app, container, saved -> AppsViewModel(app, container, saved) }
    val state by vm.state.collectAsStateWithLifecycle()
    val handled by rememberUpdatedState(onRequestHandled)
    LaunchedEffect(requestedProfileId) {
        if (requestedProfileId != null) {
            vm.select(requestedProfileId)
            handled()
        }
    }
    val callbacks = remember(vm, onOpenWebsites, onOpenProfileSettings) {
        AppsCallbacks(
            onQueryChange = vm::onQueryChange,
            onToggle = vm::onToggle,
            onOpenWebsites = { vm.currentProfileId()?.let(onOpenWebsites) },
            onOpenProfileSettings = { vm.currentProfileId()?.let(onOpenProfileSettings) },
            onSelectProfile = vm::select,
        )
    }
    AppsScreen(state, callbacks)
}
