package com.focuscoin.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC 13.4 formatters, EmergencyPolicy with allowEmergency, and the profile name rules. */
class ProfileFormattingTest {
    /** The English words of strings.xml (checked against the real resources in robo.ProfileTextTest). */
    private val words = ListWords(
        apps = { n -> if (n == 1) "$n app" else "$n apps" },
        websites = { n -> if (n == 1) "$n website" else "$n websites" },
        both = "%1\$s, %2\$s",
        blocked = "%1\$s blocked",
        separator = ", ",
        lastPair = "%1\$s and %2\$s",
        withAdult = "%1\$s, adult sites",
        adultOnly = "Adult sites",
    )

    @Test
    fun blockListFollowsTheSpecExamples() {
        assertEquals("4 apps", Formatters.blockList(4, 0, words))
        assertEquals("4 apps, 2 websites", Formatters.blockList(4, 2, words))
        assertEquals("1 website", Formatters.blockList(0, 1, words))
        assertEquals("1 app, 1 website", Formatters.blockList(1, 1, words))
        assertEquals("", Formatters.blockList(0, 0, words))
    }

    @Test
    fun blockCountAddsBlocked() {
        assertEquals("4 apps blocked", Formatters.blockCount(4, 0, words))
        assertEquals("4 apps, 2 websites blocked", Formatters.blockCount(4, 2, words))
        assertEquals("1 website blocked", Formatters.blockCount(0, 1, words))
    }

    @Test
    fun profileNamesFollowTheSpecExamples() {
        assertEquals("Focus", Formatters.profileNames(listOf("Focus"), words))
        assertEquals("Focus and Night", Formatters.profileNames(listOf("Focus", "Night"), words))
        assertEquals("Focus, Night and Work", Formatters.profileNames(listOf("Focus", "Night", "Work"), words))
        assertEquals("A, B, C and D", Formatters.profileNames(listOf("A", "B", "C", "D"), words))
        assertEquals("", Formatters.profileNames(emptyList(), words))
    }

    private val left = EmergencyStatus(used = 0, left = 3, resetDate = LocalDate.of(2027, 1, 1))
    private val none = EmergencyStatus(used = 3, left = 0, resetDate = LocalDate.of(2027, 1, 1))

    @Test
    fun emergencyUnlockNeedsTheProfilesSwitchOn() {
        assertTrue(EmergencyPolicy.canUnlock(locked = true, allowEmergency = true, status = left))
        assertFalse(EmergencyPolicy.canUnlock(locked = true, allowEmergency = false, status = left))
    }

    @Test
    fun emergencyUnlockNeedsALockedProfileAndAllowanceLeft() {
        assertFalse(EmergencyPolicy.canUnlock(locked = false, allowEmergency = true, status = left))
        assertFalse(EmergencyPolicy.canUnlock(locked = true, allowEmergency = true, status = none))
    }

    private fun block(id: Long, allow: Boolean) = ActiveBlock(id, "P$id", setOf("a"), emptySet(), allow, 0)

    @Test
    fun emergencyIsOfferedWhenAtLeastOneBlockingProfileAllowsIt() {
        assertTrue(EmergencyPolicy.offered(listOf(block(1, false), block(2, true))))
        assertTrue(EmergencyPolicy.offered(listOf(block(1, true))))
        assertFalse(EmergencyPolicy.offered(listOf(block(1, false), block(2, false))))
        assertFalse(EmergencyPolicy.offered(emptyList()))
    }

    @Test
    fun firstUnlockableCandidateIsTheFirstLockedOneThatAllowsIt() {
        val active = listOf(block(1, false), block(2, true), block(3, true))
        assertEquals(2L, EmergencyPolicy.firstUnlockable(listOf(1, 2, 3), active))
        assertEquals(3L, EmergencyPolicy.firstUnlockable(listOf(3, 2), active))
        assertNull("candidate 4 is not locked", EmergencyPolicy.firstUnlockable(listOf(1, 4), active))
        assertNull(EmergencyPolicy.firstUnlockable(emptyList(), active))
    }

    @Test
    fun profileNamesAreTrimmedNonBlankAtMostTwentyAndCompareIgnoringCase() {
        assertEquals("Night", Profiles.cleanName("  Night "))
        assertNull(Profiles.cleanName("   "))
        assertNull(Profiles.cleanName("x".repeat(21)))
        assertEquals("x".repeat(20), Profiles.cleanName("x".repeat(20)))
        assertTrue(Profiles.sameName("Focus", " fOCUS "))
        assertFalse(Profiles.sameName("Focus", "Focus 2"))
        assertEquals("Focus", Profiles.FIRST_NAME)
        assertEquals(1L, Profiles.FIRST_ID)
    }
}
