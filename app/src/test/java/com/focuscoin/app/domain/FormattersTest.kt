package com.focuscoin.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class FormattersTest {
    private val min = 60_000L
    private val hour = 60 * min

    @Test
    fun durationFollowsSpecExamples() {
        assertEquals("2h 28m", Formatters.duration(2 * hour + 28 * min))
        assertEquals("45m", Formatters.duration(45 * min))
        assertEquals("<1m", Formatters.duration(59_999))
        assertEquals("<1m", Formatters.duration(1))
        assertEquals("0m", Formatters.duration(0))
    }

    @Test
    fun durationBoundaries() {
        assertEquals("1m", Formatters.duration(min))
        assertEquals("1h 0m", Formatters.duration(hour))
        assertEquals("0m", Formatters.duration(-5))
    }

    @Test
    fun timerIsHhMmSs() {
        assertEquals("00:00:00", Formatters.timer(0))
        assertEquals("00:00:59", Formatters.timer(59_999))
        assertEquals("01:01:01", Formatters.timer(hour + min + 1000))
        assertEquals("100:00:00", Formatters.timer(100 * hour))
        assertEquals("00:00:00", Formatters.timer(-1000))
    }

    @Test
    fun shortDateAndClockTime() {
        val zone = ZoneId.of("UTC")
        val at = LocalDateTime.of(2025, 11, 27, 15, 5).atZone(zone).toInstant().toEpochMilli()
        assertEquals("27 Nov", Formatters.shortDate(at, zone, Locale.ENGLISH))
        assertEquals("15:05", Formatters.clockTime(at, zone, true, Locale.ENGLISH))
        assertEquals("3:05 PM", Formatters.clockTime(at, zone, false, Locale.ENGLISH).uppercase())
    }

    @Test
    fun relativeAgo() {
        assertEquals("just now", Formatters.relativeAgo(1000, 1500))
        assertEquals("5m ago", Formatters.relativeAgo(0, 5 * min))
        assertEquals("3h ago", Formatters.relativeAgo(0, 3 * hour))
        assertEquals("2d ago", Formatters.relativeAgo(0, 48 * hour))
    }
}
