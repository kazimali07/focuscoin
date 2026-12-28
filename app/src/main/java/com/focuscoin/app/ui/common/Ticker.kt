package com.focuscoin.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import com.focuscoin.app.domain.Clock
import kotlinx.coroutines.delay

/** Current epoch millis from [clock], refreshed every [intervalMs]. Use for elapsed = now - startedAt. */
@Composable
fun rememberNowMillis(clock: Clock, intervalMs: Long = 1000): State<Long> =
    produceState(clock.now(), clock, intervalMs) {
        while (true) {
            value = clock.now()
            delay(intervalMs)
        }
    }
