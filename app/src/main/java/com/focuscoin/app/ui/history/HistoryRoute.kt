package com.focuscoin.app.ui.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuscoin.app.ui.common.fcViewModel

@Composable
fun HistoryRoute() {
    val vm = fcViewModel { app, container, _ -> HistoryViewModel(app, container) }
    val state by vm.state.collectAsStateWithLifecycle()
    HistoryScreen(state)
}
