package com.focuscoin.app.ui.websites

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuscoin.app.ui.common.fcViewModel

@Composable
fun WebsitesRoute(onBack: () -> Unit) {
    val vm = fcViewModel { _, container, saved -> WebsitesViewModel(container, saved) }
    val state by vm.state.collectAsStateWithLifecycle()
    val callbacks = remember(vm, onBack) { WebsitesCallbacks(onBack, vm::onInputChange, vm::add, vm::remove, vm::setBlockAdult) }
    WebsitesScreen(state, callbacks)
}
