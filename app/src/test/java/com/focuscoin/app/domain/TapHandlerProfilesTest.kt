package com.focuscoin.app.domain

import com.focuscoin.app.data.Profile
import com.focuscoin.app.data.TestWorld
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC 13.2 R2, R3, R4 and R5 per profile, with two profiles and their own coins. */
class TapHandlerProfilesTest {
    private val world = TestWorld()
    private var serviceOn = true
    private val handler = TapHandler(world.coins, world.profiles, world.sessions, world.apps, world.sites, world.clock, { serviceOn }, MutableStateFlow(true))

    private val desk = "04A1B2C3D4E5F6"
    private val bag = "04112233445566"
    private val nightCoin = "04AABBCCDDEEFF"
    private var night = 0L

    /** Focus: Desk and Bag coins, one app. Night: its own coin, two websites, no apps. */
    private suspend fun twoProfiles() {
        world.coins.add(desk, "Desk coin", false, world.focus)
        world.coins.add(bag, "Bag coin", false, world.focus)
        world.apps.add(world.focus, "com.example.one")
        night = world.addProfile("Night", nightCoin)
        world.sites.add(night, "example.com")
        world.sites.add(night, "example.org")
    }

    @Test
    fun r2_aWebsitesOnlyProfileLocksAndReportsItsCounts() = runTest {
        twoProfiles()
        assertEquals(TapOutcome.Locked("Night", 0, 2), handler.handle(nightCoin))
        assertTrue(world.sessions.isLocked(night))
        assertFalse(world.sessions.isLocked(world.focus))
    }

    @Test
    fun r2_aProfileWithNothingToBlockNeedsSetupEvenWhenAnotherProfileHasApps() = runTest {
        twoProfiles()
        val empty = world.addProfile("Work", "04EE")
        assertEquals(TapOutcome.NeedsSetup(SetupProblem.NOTHING_TO_BLOCK, empty, "Work"), handler.handle("04EE"))
        assertTrue(world.sessionDao.all().isEmpty())
    }

    /** A profile from v1.3 may still have the retired switch stored as on; it blocks nothing, so it does not count. */
    @Test
    fun r2_theRetiredSwitchDoesNotCountAsSomethingToBlock() = runTest {
        val old = world.profileDao.insert(Profile(name = "Old", createdAt = 1L, retiredSwitch = true))
        world.profiles.load()
        assertEquals(WriteResult.OK, world.coins.add("04EE", "Old coin", false, old).result)
        assertEquals(TapOutcome.NeedsSetup(SetupProblem.NOTHING_TO_BLOCK, old, "Old"), handler.handle("04EE"))
        assertTrue(world.sessionDao.all().isEmpty())
    }

    @Test
    fun r2_serviceOffIsCheckedFirstAndNamesTheTappedProfile() = runTest {
        twoProfiles()
        world.addProfile("Work", "04EE")
        serviceOn = false
        assertEquals(TapOutcome.NeedsSetup(SetupProblem.SERVICE_OFF, night, "Night"), handler.handle(nightCoin))
        assertEquals(TapOutcome.NeedsSetup(SetupProblem.SERVICE_OFF, 3L, "Work"), handler.handle("04EE"))
        assertTrue(world.sessionDao.all().isEmpty())
    }

    @Test
    fun r3_aCoinUnlocksOnlyItsOwnProfile() = runTest {
        twoProfiles()
        handler.handle(desk)
        handler.handle(nightCoin)
        world.clock.advance(10 * 60_000L)
        assertEquals(TapOutcome.Unlocked("Night", 10 * 60_000L), handler.handle(nightCoin))
        assertTrue(world.sessions.isLocked(world.focus))
        assertFalse(world.sessions.isLocked(night))
        val nightSession = world.sessionDao.all().single { it.profileId == night }
        assertEquals(EndReason.COIN, nightSession.endReason)
        assertNull(world.sessionDao.all().single { it.profileId == world.focus }.endedAt)
    }

    @Test
    fun r3_anyCoinOfTheSameProfileUnlocksItAndNeverTheOtherProfile() = runTest {
        twoProfiles()
        handler.handle(desk)
        world.clock.advance(4_000)
        // Night's coin locks Night; it does not unlock Focus.
        assertEquals(TapOutcome.Locked("Night", 0, 2), handler.handle(nightCoin))
        assertTrue(world.sessions.isLocked(world.focus))
        assertEquals(TapOutcome.Unlocked("Focus", 4_000), handler.handle(bag))
        assertTrue(world.sessions.isLocked(night))
    }

    @Test
    fun r4_unknownCoinReportsWhileLockedWhenOnlyTheSecondProfileIsLocked() = runTest {
        twoProfiles()
        handler.handle(nightCoin)
        world.clock.advance(5_000)
        assertEquals(TapOutcome.UnknownCoin(whileLocked = true), handler.handle("DEADBEEF"))
        assertEquals(1, world.sessionDao.all().size)
    }

    @Test
    fun r5_anotherProfilesCoinInsideTheWindowIsAccepted() = runTest {
        twoProfiles()
        handler.handle(desk)
        world.clock.advance(500)
        assertEquals(TapOutcome.Locked("Night", 0, 2), handler.handle(nightCoin))
        world.clock.advance(500)
        assertEquals(TapOutcome.Ignored, handler.handle(desk))
        assertEquals(TapOutcome.Ignored, handler.handle(nightCoin))
        assertTrue(world.sessions.isLocked(world.focus) && world.sessions.isLocked(night))
    }

    @Test
    fun r5_debounceIsMeasuredFromThatProfilesOwnLastChange() = runTest {
        twoProfiles()
        handler.handle(desk) // Focus at t = 0
        world.clock.advance(2_000)
        handler.handle(nightCoin) // Night at t = 2000
        world.clock.advance(1_000) // t = 3000
        assertTrue("Focus window is over", handler.handle(bag) is TapOutcome.Unlocked)
        assertEquals("Night window still open", TapOutcome.Ignored, handler.handle(nightCoin))
        world.clock.advance(2_000) // t = 5000
        assertTrue(handler.handle(nightCoin) is TapOutcome.Unlocked)
    }

    @Test
    fun twoProfilesLockAndUnlockIndependentlyInAnyOrder() = runTest {
        twoProfiles()
        assertEquals(TapOutcome.Locked("Focus", 1, 0), handler.handle(desk))
        world.clock.advance(3_000)
        assertEquals(TapOutcome.Locked("Night", 0, 2), handler.handle(nightCoin))
        world.clock.advance(3_000)
        assertEquals(TapOutcome.Unlocked("Focus", 6_000), handler.handle(desk))
        world.clock.advance(3_000)
        assertEquals(TapOutcome.Locked("Focus", 1, 0), handler.handle(bag))
        world.clock.advance(3_000)
        assertEquals(TapOutcome.Unlocked("Night", 9_000), handler.handle(nightCoin))
        world.clock.advance(3_000)
        assertEquals(TapOutcome.Unlocked("Focus", 6_000), handler.handle(desk))
        assertTrue(world.sessions.activeSessions.value.isEmpty())
        assertEquals(mapOf(world.focus to 2, night to 1), world.sessionDao.all().groupingBy { it.profileId }.eachCount())
    }

    @Test
    fun clearDebounceForgetsEveryProfile() = runTest {
        twoProfiles()
        handler.handle(desk)
        handler.handle(nightCoin)
        handler.clearDebounce()
        assertTrue(handler.handle(desk) is TapOutcome.Unlocked)
        assertTrue(handler.handle(nightCoin) is TapOutcome.Unlocked)
    }
}
