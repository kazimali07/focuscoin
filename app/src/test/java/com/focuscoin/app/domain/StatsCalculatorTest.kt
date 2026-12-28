package com.focuscoin.app.domain

import com.focuscoin.app.data.Session
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class StatsCalculatorTest {
    private val zone = ZoneId.of("UTC")
    private val hour = 3_600_000L

    private fun ms(d: Int, h: Int, min: Int = 0): Long =
        LocalDateTime.of(2025, 3, d, h, min).atZone(zone).toInstant().toEpochMilli()

    private fun session(start: Long, end: Long?) = Session(startedAt = start, endedAt = end, profileId = 1, profileName = "Focus")

    @Test
    fun returnsSevenDaysOldestFirstEndingToday() {
        val totals = StatsCalculator.dailyTotals(emptyList(), ms(15, 10), zone)
        assertEquals(7, totals.size)
        assertEquals(LocalDate.of(2025, 3, 9), totals.first().date)
        assertEquals(LocalDate.of(2025, 3, 15), totals.last().date)
        assertEquals(0L, totals.sumOf { it.focusMs })
    }

    @Test
    fun sessionAcrossMidnightIsSplitBetweenTheTwoDays() {
        val s = session(ms(14, 22), ms(15, 2))
        val totals = StatsCalculator.dailyTotals(listOf(s), ms(15, 12), zone)
        assertEquals(2 * hour, totals[5].focusMs)
        assertEquals(2 * hour, totals[6].focusMs)
        assertEquals(4 * hour, StatsCalculator.windowMs(listOf(s), ms(15, 12), zone))
    }

    @Test
    fun sessionStartingExactlyAtMidnightBelongsToThatDay() {
        val s = session(ms(15, 0), ms(15, 1))
        val totals = StatsCalculator.dailyTotals(listOf(s), ms(15, 12), zone)
        assertEquals(0L, totals[5].focusMs)
        assertEquals(hour, totals[6].focusMs)
    }

    @Test
    fun windowExcludesTimeBeforeTheSevenDays() {
        // Window starts 9 March 00:00. This session runs 8 March 22:00 to 9 March 03:00.
        val s = session(ms(8, 22), ms(9, 3))
        val now = ms(15, 12)
        assertEquals(3 * hour, StatsCalculator.windowMs(listOf(s), now, zone))
        assertEquals(3 * hour, StatsCalculator.dailyTotals(listOf(s), now, zone).first().focusMs)
    }

    @Test
    fun sessionEntirelyOutsideWindowIsIgnored() {
        val s = session(ms(1, 8), ms(1, 10))
        assertEquals(0L, StatsCalculator.windowMs(listOf(s), ms(15, 12), zone))
        assertEquals(0, StatsCalculator.sessionCount(listOf(s), ms(15, 12), zone))
    }

    @Test
    fun activeSessionCountsUpToNow() {
        val s = session(ms(15, 8), null)
        assertEquals(2 * hour + 30 * 60_000, StatsCalculator.todayMs(listOf(s), ms(15, 10, 30), zone))
    }

    @Test
    fun todayAndWindowTotals() {
        val list = listOf(session(ms(15, 8), ms(15, 9)), session(ms(13, 8), ms(13, 11)))
        val now = ms(15, 12)
        assertEquals(hour, StatsCalculator.todayMs(list, now, zone))
        assertEquals(4 * hour, StatsCalculator.windowMs(list, now, zone))
        assertEquals(2, StatsCalculator.sessionCount(list, now, zone))
    }

    @Test
    fun localMidnightIsUsedNotUtc() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        // 14 Mar 23:00 UTC = 15 Mar 08:00 Tokyo; ends 15 Mar 01:00 UTC = 10:00 Tokyo. Wholly on the 15th locally.
        val start = LocalDateTime.of(2025, 3, 14, 23, 0).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val end = LocalDateTime.of(2025, 3, 15, 1, 0).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val now = LocalDateTime.of(2025, 3, 15, 5, 0).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val totals = StatsCalculator.dailyTotals(listOf(session(start, end)), now, tokyo)
        assertEquals(2 * hour, totals.last().focusMs)
        assertEquals(0L, totals[5].focusMs)
    }
}
