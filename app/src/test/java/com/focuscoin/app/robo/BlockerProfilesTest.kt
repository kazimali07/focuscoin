package com.focuscoin.app.robo

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.navigation.Routes
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * SPEC 13.2 R7 and 13.4 through the real service, overlay and container with two profiles: Focus blocks
 * apps (no websites), Night blocks one shared app and websites.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [ShadowViewIdNodeInfo::class])
class BlockerProfilesTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val h = BlockerHarness()
    private val container get() = h.container
    private val focus = RoboSupport.FOCUS
    private var night = 0L

    private val focusApp = "com.focus.app"
    private val nightApp = "com.night.app"
    private val shared = "com.shared.app"

    @Before
    fun twoProfiles() {
        ShadowViewIdNodeInfo.resetLookups()
        RoboSupport.installLauncherApps(focusApp, nightApp, shared)
        runBlocking {
            // Focus keeps no websites, so only Night's list makes the address bar readable.
            for (d in container.blockedSiteRepository.domainsOf(focus)) container.blockedSiteRepository.remove(focus, d)
            container.blockedAppRepository.add(focus, focusApp)
            container.blockedAppRepository.add(focus, shared)
            night = container.coinRepository.addToNewProfile("04AABBCCDDEEFF", "Night coin", false, "Night").coin!!.profileId
            container.blockedAppRepository.add(night, nightApp)
            container.blockedAppRepository.add(night, shared)
            container.blockedSiteRepository.add(night, "example.com")
        }
        h.connect()
    }

    @After
    fun releaseService() {
        h.service.onDestroy()
        h.idle()
    }

    private fun start(profileId: Long) {
        runBlocking { container.sessionRepository.start(profileId, null) }
        h.idle()
    }

    private fun end(profileId: Long) {
        runBlocking { container.sessionRepository.end(profileId, EndReason.COIN, null) }
        h.idle()
    }

    private fun attempts(profileId: Long) = container.sessionRepository.activeFor(profileId)?.blockedAttempts ?: -1

    private fun awaitAttempts(focusCount: Int, nightCount: Int) {
        RoboSupport.pumpUntil(what = "attempts $focusCount/$nightCount") { attempts(focus) == focusCount && attempts(night) == nightCount }
        Thread.sleep(150)
        h.idle()
        assertEquals(focusCount to nightCount, attempts(focus) to attempts(night))
    }

    @Test
    fun r7_onlyTheLockedProfilesListIsCovered() {
        start(night)
        h.windowsChange(h.app(focusApp))
        assertEquals("Focus is idle", 0, h.overlayCount())
        h.windowsChange(h.app(nightApp))
        assertEquals(1, h.overlayCount())
        assertEquals(listOf(night), container.activeBlocks.value.map { it.profileId })
    }

    @Test
    fun r7_aSharedAppCountsOneAttemptOnEachBlockingProfilesSession() {
        start(focus)
        start(night)
        h.windowsChange(h.app(shared))
        assertEquals(1, h.overlayCount())
        awaitAttempts(1, 1)
        h.windowsChange(h.app("com.launcher"))
        h.advance(5_000)
        h.windowsChange(h.app(nightApp))
        awaitAttempts(1, 2)
    }

    @Test
    fun r7_unlockingOneProfileKeepsTheOtherProfilesBlockAndDropsItsOwn() {
        start(focus)
        start(night)
        h.windowsChange(h.app(focusApp))
        assertEquals(1, h.overlayCount())
        end(focus)
        assertEquals("Focus's app is no longer blocked", 0, h.overlayCount())
        h.windowsChange(h.app(shared))
        assertEquals("Night still blocks the shared app", 1, h.overlayCount())
        end(night)
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun r7_theAddressBarIsReadOnlyWhileALockedProfileHasWebsites() {
        start(focus)
        h.windowsChange(h.chrome("example.com"))
        h.advance(2_000)
        assertEquals("Focus has no websites", 0, ShadowViewIdNodeInfo.lookups)
        assertEquals(0, h.overlayCount())
        start(night)
        h.windowsChange(h.chrome("example.com"))
        assertTrue(ShadowViewIdNodeInfo.lookups > 0)
        assertEquals(1, h.overlayCount())
        awaitAttempts(0, 1)
    }

    @Test
    fun r7_aBlockListChangeOfALockedProfileIsEvaluatedAtOnce() {
        start(night)
        h.windowsChange(h.app(focusApp))
        assertEquals(0, h.overlayCount())
        runBlocking { container.blockedAppRepository.add(night, focusApp) }
        h.idle()
        assertEquals(1, h.overlayCount())
    }

    @Test
    fun emergencyFromTheBlockScreenCarriesEveryBlockingProfileAsCandidates() {
        start(focus)
        start(night)
        h.windowsChange(h.app(shared))
        rule.waitForIdle()
        rule.onNodeWithText("Emergency unlock").performClick()
        rule.waitForIdle()
        h.idle()
        val started = shadowOf(RoboSupport.app).nextStartedActivity
        assertEquals(Routes.EMERGENCY, started.getStringExtra(MainActivity.EXTRA_ROUTE))
        assertArrayEquals(longArrayOf(focus, night), started.getLongArrayExtra(MainActivity.EXTRA_PROFILE_IDS))
    }

    // ---- SPEC 13.5 block screen ----

    @Test
    fun theBlockScreenNamesOneBlockingProfileAndAsksForItsCoin() {
        start(focus)
        start(night)
        h.windowsChange(h.app(nightApp))
        rule.waitForIdle()
        rule.onNodeWithText("Night · 00:00:0", substring = true).assertExists()
        rule.onNodeWithText("Tap your Night coin to unlock").assertExists()
        rule.onNodeWithText("Emergency unlock").assertExists()
    }

    @Test
    fun theBlockScreenNamesEveryBlockingProfileForASharedApp() {
        start(focus)
        start(night)
        h.windowsChange(h.app(shared))
        rule.waitForIdle()
        rule.onNodeWithText("Focus and Night · ", substring = true).assertExists()
        rule.onNodeWithText("Tap the coin for each profile to unlock").assertExists()
    }

    @Test
    fun noEmergencyButtonWhenNoBlockingProfileAllowsIt() {
        runBlocking { container.profileRepository.setAllowEmergency(night, false) }
        start(night)
        h.windowsChange(h.app(nightApp))
        rule.waitForIdle()
        rule.onNodeWithText("Tap your Night coin to unlock").assertExists()
        rule.onNodeWithText("Emergency unlock").assertDoesNotExist()
        // A shared app is offered emergency unlock again once a blocking profile allows it.
        start(focus)
        h.windowsChange(h.app(shared))
        rule.waitForIdle()
        rule.onNodeWithText("Emergency unlock").assertExists()
    }

    @Test
    fun theBlockScreenTimerRunsFromTheEarliestBlockingStart() {
        start(night)
        Thread.sleep(2_100)
        start(focus)
        h.windowsChange(h.app(shared))
        rule.waitForIdle()
        // Night started over two seconds before Focus, so the shared app's timer is past 00:00:01.
        // Multi-profile the line names the blocking profiles instead of "Focus session" (SPEC 13.5).
        val line = rule.onNodeWithText("Focus and Night · ", substring = true).fetchSemanticsNode().config
            .let { it[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString() }
        assertTrue(line, !line.endsWith("00:00:00") && !line.endsWith("00:00:01"))
    }
}
