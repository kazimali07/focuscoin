package com.focuscoin.app.ui.coins

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuscoin.app.ui.common.fcViewModel

@Composable
fun CoinsRoute(onAddCoin: () -> Unit) {
    val vm = fcViewModel { app, container, _ -> CoinsViewModel(app, container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val callbacks = remember(vm, onAddCoin) { CoinsCallbacks(onAddCoin, vm::rename, vm::delete) }
    CoinsScreen(state, callbacks)
}
