package com.focuscoin.app.domain

import com.focuscoin.app.data.TestWorld
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TapHandlerTest {
    private val world = TestWorld()
    private var serviceOn = true
    private val connected = MutableStateFlow(true)
    private val handler = TapHandler(world.coins, world.profiles, world.sessions, world.apps, world.sites, world.clock, { serviceOn }, connected)

    private suspend fun registerCoins() {
        world.coins.add("04A1B2C3D4E5F6", "Desk coin", true, world.focus)
        world.coins.add("04112233445566", "Bag coin", false, world.focus)
    }

    private suspend fun blockOneApp() {
        world.apps.add(world.focus, "com.example.one")
    }

    @Test
    fun r2_registeredCoinLocksWhenServiceOnAndAppsExist() = runTest {
        registerCoins(); blockOneApp()
        val outcome = handler.handle("04A1B2C3D4E5F6")
        assertEquals(TapOutcome.Locked("Focus", 1, 0), outcome)
        val active = world.sessions.activeFor(world.focus)
        assertNotNull(active)
        assertEquals(world.clock.now(), active!!.startedAt)
        assertEquals(world.coins.findByUid("04A1B2C3D4E5F6")!!.id, active.startCoinId)
    }

    @Test
    fun r2_noAppsGivesNeedsSetupAndNoStateChange() = runTest {
        registerCoins()
        assertEquals(TapOutcome.NeedsSetup(SetupProblem.NOTHING_TO_BLOCK, world.focus, "Focus"), handler.handle("04A1B2C3D4E5F6"))
        assertNull(world.sessions.activeFor(world.focus))
        assertTrue(world.sessionDao.all().isEmpty())
    }

    @Test
    fun r2_serviceOffGivesNeedsSetupAndIsCheckedFirst() = runTest {
        registerCoins()
        serviceOn = false
        assertEquals(TapOutcome.NeedsSetup(SetupProblem.SERVICE_OFF, world.focus, "Focus"), handler.handle("04A1B2C3D4E5F6"))
        assertNull(world.sessions.activeFor(world.focus))
    }

    @Test
    fun r2_enabledButNotConnectedGivesServiceOffAfterWait() = runTest {
        registerCoins(); blockOneApp()
        connected.value = false
        assertEquals(TapOutcome.NeedsSetup(SetupProblem.SERVICE_OFF, world.focus, "Focus"), handler.handle("04A1B2C3D4E5F6"))
        assertEquals(TapHandler.CONNECT_WAIT_MS, testScheduler.currentTime)
        assertNull(world.sessions.activeFor(world.focus))
    }

    @Test
    fun r2_enabledAndConnectedLocksWithoutWaiting() = runTest {
        registerCoins(); blockOneApp()
        assertEquals(TapOutcome.Locked("Focus", 1, 0), handler.handle("04A1B2C3D4E5F6"))
        assertEquals(0L, testScheduler.currentTime)
    }

    @Test
    fun r2_connectionArrivingDuringWaitLocks() = runTest {
        registerCoins(); blockOneApp()
        connected.value = false
        launch { kotlinx.coroutines.delay(500); connected.value = true }
        assertEquals(TapOutcome.Locked("Focus", 1, 0), handler.handle("04A1B2C3D4E5F6"))
        assertEquals(500L, testScheduler.currentTime)
    }

    @Test
    fun r3_anyRegisteredCoinUnlocksWithDuration() = runTest {
        registerCoins(); blockOneApp()
        handler.handle("04A1B2C3D4E5F6")
        world.clock.advance(90 * 60_000L)
        val outcome = handler.handle("04112233445566")
        assertEquals(TapOutcome.Unlocked("Focus", 90 * 60_000L), outcome)
        assertNull(world.sessions.activeFor(world.focus))
        val ended = world.sessionDao.all().single()
        assertEquals(EndReason.COIN, ended.endReason)
        assertEquals(world.coins.findByUid("04112233445566")!!.id, ended.endCoinId)
    }

    @Test
    fun r4_unknownTagNeverChangesState() = runTest {
        registerCoins(); blockOneApp()
        assertEquals(TapOutcome.UnknownCoin(whileLocked = false), handler.handle("DEADBEEF"))
        assertNull(world.sessions.activeFor(world.focus))

        handler.handle("04A1B2C3D4E5F6")
        world.clock.advance(10_000)
        assertEquals(TapOutcome.UnknownCoin(whileLocked = true), handler.handle("DEADBEEF"))
        assertNotNull(world.sessions.activeFor(world.focus))
    }

    @Test
    fun r5_tapJustUnderThreeSecondsIsIgnored() = runTest {
        registerCoins(); blockOneApp()
        handler.handle("04A1B2C3D4E5F6")
        world.clock.advance(2999)
        assertEquals(TapOutcome.Ignored, handler.handle("04A1B2C3D4E5F6"))
        assertNotNull(world.sessions.activeFor(world.focus))
    }

    @Test
    fun r5_tapAtExactlyThreeSecondsIsAccepted() = runTest {
        registerCoins(); blockOneApp()
        handler.handle("04A1B2C3D4E5F6")
        world.clock.advance(3000)
        assertTrue(handler.handle("04A1B2C3D4E5F6") is TapOutcome.Unlocked)
        assertNull(world.sessions.activeFor(world.focus))
    }

    @Test
    fun r5_unknownTagInsideDebounceWindowIsIgnored() = runTest {
        registerCoins(); blockOneApp()
        handler.handle("04A1B2C3D4E5F6")
        world.clock.advance(500)
        assertEquals(TapOutcome.Ignored, handler.handle("DEADBEEF"))
    }

    @Test
    fun r5_rejectedTapsDoNotStartTheDebounceWindow() = runTest {
        registerCoins()
        handler.handle("04A1B2C3D4E5F6") // NOTHING_TO_BLOCK, no state change
        blockOneApp()
        world.clock.advance(100)
        assertTrue(handler.handle("04A1B2C3D4E5F6") is TapOutcome.Locked)
    }

    @Test
    fun usedCoinGetsLastUsedAt() = runTest {
        registerCoins(); blockOneApp()
        handler.handle("04A1B2C3D4E5F6")
        assertEquals(world.clock.now(), world.coins.findByUid("04A1B2C3D4E5F6")!!.lastUsedAt)
    }
}
