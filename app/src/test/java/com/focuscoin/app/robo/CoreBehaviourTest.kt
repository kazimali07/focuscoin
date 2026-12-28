package com.focuscoin.app.robo

import android.content.Intent
import android.nfc.NfcAdapter
import com.focuscoin.app.AppContainer
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.SetupProblem
import com.focuscoin.app.domain.TapOutcome
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.navigation.Routes
import com.focuscoin.app.ui.tap.TapActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoreBehaviourTest {
    private val container get() = RoboSupport.container

    private fun setup() = runBlocking {
        container.coinRepository.add("04A1B2C3D4E5F6", "Desk coin", true, RoboSupport.FOCUS)
        container.blockedAppRepository.add(RoboSupport.FOCUS, "com.blocked.app")
        RoboSupport.enableService()
    }

    @Test
    fun displayOnlyOutcomeExtraNeverChangesState() {
        setup()
        for (outcome in listOf(
            TapOutcome.Locked("Focus", 3, 0),
            TapOutcome.Unlocked("Focus", 1000),
            TapOutcome.UnknownCoin(false),
            TapOutcome.NeedsSetup(SetupProblem.NOTHING_TO_BLOCK, RoboSupport.FOCUS, "Focus"),
        )) {
            val intent = TapActivity.displayIntent(RoboSupport.app, outcome)
            val controller = Robolectric.buildActivity(TapActivity::class.java, intent).create().start().resume()
            assertFalse("still showing $outcome", controller.get().isFinishing)
            assertNull(container.sessionRepository.activeFor(RoboSupport.FOCUS))
            assertTrue(runBlocking { container.database.sessionDao().observeAll().first() }.isEmpty())
        }
    }

    @Test
    fun displayOnlyUnlockedOutcomeDoesNotEndARunningSession() {
        setup()
        runBlocking { container.sessionRepository.start(RoboSupport.FOCUS, null) }
        val intent = TapActivity.displayIntent(RoboSupport.app, TapOutcome.Unlocked("Focus", 5))
        Robolectric.buildActivity(TapActivity::class.java, intent).create().start().resume()
        assertNotNull(container.sessionRepository.activeFor(RoboSupport.FOCUS))
    }

    @Test
    fun nfcIntentWithoutTagNeverChangesStateAndFinishes() {
        setup()
        for (action in listOf(NfcAdapter.ACTION_NDEF_DISCOVERED, NfcAdapter.ACTION_TECH_DISCOVERED, NfcAdapter.ACTION_TAG_DISCOVERED)) {
            val intent = Intent(RoboSupport.app, TapActivity::class.java).setAction(action)
            val controller = Robolectric.buildActivity(TapActivity::class.java, intent).create().start().resume()
            assertTrue(controller.get().isFinishing)
            assertNull(container.sessionRepository.activeFor(RoboSupport.FOCUS))
        }
    }

    @Test
    fun plainLaunchOfTapActivityFinishes() {
        val controller = Robolectric.buildActivity(TapActivity::class.java).create().start().resume()
        assertTrue(controller.get().isFinishing)
    }

    @Test
    fun activeSessionSurvivesContainerRebuild() {
        setup()
        val started = runBlocking { container.sessionRepository.start(RoboSupport.FOCUS, 1L)!! }
        val rebuilt = AppContainer(RoboSupport.app)
        val restored = rebuilt.sessionRepository.activeFor(RoboSupport.FOCUS)
        assertNotNull(restored)
        assertEquals(started.startedAt, restored!!.startedAt)
        assertEquals(started.id, restored.id)
        assertEquals(setOf("com.blocked.app"), rebuilt.blockedAppRepository.blockedPackages.value)
    }

    @Test
    fun emergencyUnlockEndToEnd() = runBlocking {
        setup()
        container.sessionRepository.start(RoboSupport.FOCUS, null)
        assertEquals(3, container.sessionRepository.emergencyStatus.first().left)
        assertTrue(container.sessionRepository.emergencyUnlock(RoboSupport.FOCUS))
        assertNull(container.sessionRepository.activeFor(RoboSupport.FOCUS))
        val ended = container.database.sessionDao().observeAll().first().single()
        assertEquals(EndReason.EMERGENCY, ended.endReason)
        assertNotNull(ended.endedAt)
        val status = container.sessionRepository.emergencyStatus.first()
        assertEquals(1, status.used)
        assertEquals(2, status.left)
    }

    @Test
    fun mainActivityReceivesDebugRouteExtra() {
        val intent = Intent(RoboSupport.app, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, Routes.HISTORY)
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent).create().start().resume()
        assertFalse(controller.get().isFinishing)
    }
}
