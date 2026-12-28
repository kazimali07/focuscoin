package com.focuscoin.app.ui.history

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.data.Session
import com.focuscoin.app.domain.EmergencyPolicy
import com.focuscoin.app.domain.StatsCalculator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate

class HistoryViewModel(@Suppress("UNUSED_PARAMETER") app: Application, private val container: AppContainer) : ViewModel() {
    private val ticker = flow {
        while (true) {
            emit(container.clock.now())
            delay(TICK_MS)
        }
    }

    val state: StateFlow<HistoryUiState> = combine(
        container.sessionRepository.sessions,
        container.sessionRepository.emergencyStatus,
        container.profileRepository.profiles,
        ticker,
    ) { sessions, emergency, profiles, now ->
        val zone = container.clock.zone()
        val today = LocalDate.ofInstant(Instant.ofEpochMilli(now), zone)
        val groups = sessions
            .groupBy { LocalDate.ofInstant(Instant.ofEpochMilli(it.startedAt), zone) }
            .toSortedMap(compareByDescending { it })
            .map { (date, list) ->
                HistoryGroup(
                    kind = when (date) {
                        today -> DayKind.TODAY
                        today.minusDays(1) -> DayKind.YESTERDAY
                        else -> DayKind.DATE
                    },
                    dayStartMs = date.atStartOfDay(zone).toInstant().toEpochMilli(),
                    rows = list.sortedByDescending { it.startedAt }.map { it.toRow(now) },
                )
            }
        HistoryUiState(
            weekMs = StatsCalculator.windowMs(sessions, now, zone),
            sessionCount = StatsCalculator.sessionCount(sessions, now, zone),
            emergencyUsed = emergency.used,
            emergencyAllowance = EmergencyPolicy.MONTHLY_ALLOWANCE,
            groups = groups,
            showProfile = profiles.size >= 2 || sessions.map { it.profileName }.distinct().size > 1,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    private fun Session.toRow(now: Long) = HistoryRow(
        id = id,
        startMs = startedAt,
        endMs = endedAt,
        durationMs = ((endedAt ?: now) - startedAt).coerceAtLeast(0),
        reason = endReason,
        blockedAttempts = blockedAttempts,
        profileName = profileName,
    )

    private companion object {
        const val TICK_MS = 1_000L
    }
}
