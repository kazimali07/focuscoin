package com.focuscoin.app.domain

import com.focuscoin.app.data.Session
import java.time.LocalDate
import java.time.ZoneId

/** R8: 3 emergency unlocks per calendar month in device-local time, for the whole phone. */
object EmergencyPolicy {
    const val MONTHLY_ALLOWANCE = 3
    const val COUNTDOWN_SECONDS = 60

    fun status(sessions: List<Session>, now: Long, zone: ZoneId): EmergencyStatus {
        val today = LocalDate.ofInstant(java.time.Instant.ofEpochMilli(now), zone)
        val monthStart = today.withDayOfMonth(1)
        val nextMonth = monthStart.plusMonths(1)
        val from = monthStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = nextMonth.atStartOfDay(zone).toInstant().toEpochMilli()
        val used = sessions.count {
            val end = it.endedAt
            it.endReason == EndReason.EMERGENCY && end != null && end >= from && end < to
        }
        return EmergencyStatus(used, (MONTHLY_ALLOWANCE - used).coerceAtLeast(0), nextMonth)
    }

    /**
     * SPEC 13.2 R8: an emergency unlock may end a profile's session only while that profile is LOCKED,
     * allows emergency unlock, and the phone has allowance left this month.
     */
    fun canUnlock(locked: Boolean, allowEmergency: Boolean, status: EmergencyStatus): Boolean =
        locked && allowEmergency && status.available

    /**
     * SPEC 13.5 block screen: "Emergency unlock" is offered when at least one of the [candidates]
     * (the blocking profiles) allows it.
     */
    fun offered(candidates: List<ActiveBlock>): Boolean = candidates.any { it.allowEmergency }

    /**
     * The profile an emergency unlock would end without a chooser: the first of [candidates] (in profile
     * order) that is still active and allows emergency unlock, or null if none does.
     */
    fun firstUnlockable(candidates: List<Long>, active: List<ActiveBlock>): Long? =
        candidates.firstOrNull { id -> active.any { it.profileId == id && it.allowEmergency } }
}
