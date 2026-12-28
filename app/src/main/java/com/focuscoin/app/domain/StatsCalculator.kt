package com.focuscoin.app.domain

import com.focuscoin.app.data.Session
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Focus-time statistics. An active session counts up to `now`. Sessions crossing midnight are split. */
object StatsCalculator {
    const val WINDOW_DAYS = 7

    /** One entry per day, oldest first, the last entry being today. */
    fun dailyTotals(sessions: List<Session>, now: Long, zone: ZoneId, days: Int = WINDOW_DAYS): List<DayTotal> {
        val today = LocalDate.ofInstant(Instant.ofEpochMilli(now), zone)
        return (days - 1 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val to = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            DayTotal(date, sessions.sumOf { overlap(it, now, from, to) })
        }
    }

    fun todayMs(sessions: List<Session>, now: Long, zone: ZoneId): Long =
        dailyTotals(sessions, now, zone, 1).first().focusMs

    /** Total focus time over the last [days] days ending today. */
    fun windowMs(sessions: List<Session>, now: Long, zone: ZoneId, days: Int = WINDOW_DAYS): Long =
        dailyTotals(sessions, now, zone, days).sumOf { it.focusMs }

    /** Sessions that overlap the last [days] days. */
    fun sessionCount(sessions: List<Session>, now: Long, zone: ZoneId, days: Int = WINDOW_DAYS): Int {
        val today = LocalDate.ofInstant(Instant.ofEpochMilli(now), zone)
        val from = today.minusDays((days - 1).toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        return sessions.count { (it.endedAt ?: now) > from }
    }

    private fun overlap(s: Session, now: Long, from: Long, to: Long): Long {
        val end = minOf(s.endedAt ?: now, now)
        val lo = maxOf(s.startedAt, from)
        val hi = minOf(end, to)
        return (hi - lo).coerceAtLeast(0)
    }
}
