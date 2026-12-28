package com.focuscoin.app.domain

import com.focuscoin.app.data.TestWorld
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC 14.1: R2 with an adult-only profile, the switch guard (R6/R14) and `ActiveBlock.adult`. */
class AdultSitesRulesTest {
    private val world = TestWorld()
    private val handler = TapHandler(world.coins, world.profiles, world.sessions, world.apps, world.sites, world.clock, { true }, MutableStateFlow(true))
    private val nightCoin = "04AABBCCDDEEFF"

    @Test
    fun r2_anAdultOnlyProfileLocksAndSaysSo() = runTest {
        val night = world.addProfile("Night", nightCoin)
        assertEquals(WriteResult.OK, world.profiles.setBlockAdult(night, true))
        assertEquals(TapOutcome.Locked("Night", 0, 0, adult = true), handler.handle(nightCoin))
        assertTrue(world.sessions.isLocked(night))
        val block = world.tracker.activeBlocks.value.single()
        assertTrue(block.adult)
        assertTrue(block.apps.isEmpty() && block.domains.isEmpty())
    }

    @Test
    fun r2_withTheSwitchOffAnEmptyProfileStillNeedsSetup() = runTest {
        val night = world.addProfile("Night", nightCoin)
        assertEquals(TapOutcome.NeedsSetup(SetupProblem.NOTHING_TO_BLOCK, night, "Night"), handler.handle(nightCoin))
        assertTrue(world.sessionDao.all().isEmpty())
    }

    @Test
    fun r2_aProfileWithAppsAndTheSwitchReportsBoth() = runTest {
        world.coins.add("04A1B2C3D4E5F6", "Desk coin", false, world.focus)
        world.apps.add(world.focus, "com.example.one")
        world.sites.add(world.focus, "example.com")
        world.profiles.setBlockAdult(world.focus, true)
        assertEquals(TapOutcome.Locked("Focus", 1, 1, adult = true), handler.handle("04A1B2C3D4E5F6"))
    }

    @Test
    fun guard_whileLockedTheSwitchCanBeTurnedOnButNotOff() = runTest {
        world.apps.add(world.focus, "com.example.one")
        world.sessions.start(world.focus, null)
        assertEquals(WriteResult.OK, world.profiles.setBlockAdult(world.focus, true))
        assertTrue(world.profiles.find(world.focus)!!.blockAdult)
        assertTrue("the active block follows at once", world.tracker.activeBlocks.value.single().adult)
        assertEquals(WriteResult.SESSION_ACTIVE, world.profiles.setBlockAdult(world.focus, false))
        assertTrue(world.profiles.find(world.focus)!!.blockAdult)
        assertTrue(world.profileDao.findById(world.focus)!!.blockAdult)
    }

    @Test
    fun guard_anotherProfilesLockDoesNotMatterAndIdleTurnsOff() = runTest {
        val night = world.addProfile("Night", nightCoin)
        world.profiles.setBlockAdult(night, true)
        world.apps.add(world.focus, "com.example.one")
        world.sessions.start(world.focus, null)
        assertEquals(WriteResult.OK, world.profiles.setBlockAdult(night, false))
        assertFalse(world.profiles.find(night)!!.blockAdult)
        world.sessions.end(world.focus, EndReason.COIN, null)
        world.profiles.setBlockAdult(world.focus, true)
        assertEquals(WriteResult.OK, world.profiles.setBlockAdult(world.focus, false))
    }

    @Test
    fun guard_aMissingProfileIsNotFound() = runTest {
        assertEquals(WriteResult.NOT_FOUND, world.profiles.setBlockAdult(99, true))
    }
}
