package com.focuscoin.app.domain

import com.focuscoin.app.data.Session
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class EmergencyPolicyTest {
    private val zone = ZoneId.of("Europe/London")

    private fun ms(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0): Long =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

    private fun emergency(endedAt: Long) =
        Session(startedAt = endedAt - 60_000, endedAt = endedAt, endReason = EndReason.EMERGENCY, profileId = 1, profileName = "Focus")

    @Test
    fun noSessionsMeansFullAllowance() {
        val s = EmergencyPolicy.status(emptyList(), ms(2025, 3, 15), zone)
        assertEquals(0, s.used)
        assertEquals(3, s.left)
        assertTrue(s.available)
    }

    @Test
    fun onlyEmergencyEndsCount() {
        val coin = Session(startedAt = 1, endedAt = ms(2025, 3, 10), endReason = EndReason.COIN, profileId = 1, profileName = "Focus")
        val active = Session(startedAt = ms(2025, 3, 14), profileId = 1, profileName = "Focus")
        val s = EmergencyPolicy.status(listOf(coin, active, emergency(ms(2025, 3, 11))), ms(2025, 3, 15), zone)
        assertEquals(1, s.used)
        assertEquals(2, s.left)
    }

    @Test
    fun threeUsedMeansNoneLeft() {
        val list = listOf(emergency(ms(2025, 3, 1, 0, 0)), emergency(ms(2025, 3, 10)), emergency(ms(2025, 3, 20)))
        val s = EmergencyPolicy.status(list, ms(2025, 3, 25), zone)
        assertEquals(0, s.left)
        assertFalse(s.available)
    }

    @Test
    fun monthStartIsInclusiveAndPreviousMonthIsExcluded() {
        val now = ms(2025, 3, 15)
        val atStart = emergency(ms(2025, 3, 1, 0, 0))
        val justBefore = emergency(ms(2025, 3, 1, 0, 0) - 1)
        assertEquals(1, EmergencyPolicy.status(listOf(atStart, justBefore), now, zone).used)
    }

    @Test
    fun nextMonthStartIsExcluded() {
        val now = ms(2025, 3, 15)
        val lastMoment = emergency(ms(2025, 4, 1, 0, 0) - 1)
        val nextMonth = emergency(ms(2025, 4, 1, 0, 0))
        assertEquals(1, EmergencyPolicy.status(listOf(lastMoment, nextMonth), now, zone).used)
    }

    @Test
    fun allowanceResetsInNewMonth() {
        val list = listOf(emergency(ms(2025, 3, 5)), emergency(ms(2025, 3, 6)), emergency(ms(2025, 3, 7)))
        assertEquals(3, EmergencyPolicy.status(list, ms(2025, 4, 1, 0, 0), zone).left)
    }

    @Test
    fun resetDateIsFirstOfNextMonthIncludingYearEnd() {
        assertEquals(LocalDate.of(2025, 4, 1), EmergencyPolicy.status(emptyList(), ms(2025, 3, 31, 23, 59), zone).resetDate)
        assertEquals(LocalDate.of(2026, 1, 1), EmergencyPolicy.status(emptyList(), ms(2025, 12, 31, 23, 59), zone).resetDate)
    }

    @Test
    fun monthBoundaryUsesDeviceLocalTimeNotUtc() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        // 2025-03-31 16:00 UTC is 2025-04-01 01:00 in Tokyo.
        val instant = LocalDateTime.of(2025, 3, 31, 16, 0).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val s = EmergencyPolicy.status(listOf(emergency(instant)), instant, tokyo)
        assertEquals(1, s.used)
        assertEquals(LocalDate.of(2025, 5, 1), s.resetDate)
    }
}
