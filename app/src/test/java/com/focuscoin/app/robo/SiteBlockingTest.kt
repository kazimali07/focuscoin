package com.focuscoin.app.robo

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.provider.Browser
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** R13 / SPEC 12.4â€“12.6 through the real service, overlay and container (default website list). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [ShadowViewIdNodeInfo::class])
class SiteBlockingTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val h = BlockerHarness()
    private val chrome = BlockerHarness.CHROME
    private val own get() = RoboSupport.app.packageName

    @Before
    fun resetLookups() = ShadowViewIdNodeInfo.resetLookups()

    /** Releases any overlay so its composition does not outlive the test and keep the next one busy. */
    @After
    fun releaseService() {
        h.service.onDestroy()
        h.idle()
        shadowOf(RoboSupport.app).checkActivities(false)
    }

    /** LOCKED with no blocked apps and the default sites; Chrome in front on YouTube; overlay up. */
    private fun lockedOnBlockedSite() {
        h.connect()
        h.lock()
        h.windowsChange(h.chrome("m.youtube.com/watch?v=1"))
        rule.waitForIdle()
        assertEquals(1, h.overlayCount())
    }

    private fun pressBack() {
        val root = h.overlays().single()
        root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        h.idle()
    }

    private fun assertBlankPageRequested() {
        val started = shadowOf(RoboSupport.app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals("about:blank", started.dataString)
        assertEquals(chrome, started.`package`)
        assertTrue("new task", started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertEquals("reuses one tab", own, started.getStringExtra(Browser.EXTRA_APPLICATION_ID))
        assertTrue("always a new tab", started.getBooleanExtra(Browser.EXTRA_CREATE_NEW_TAB, false))
    }

    // ---- The rule ----

    @Test
    fun blockedSiteInChromeIsCoveredWithNoBlockedAppsAndCountsOnce() {
        lockedOnBlockedSite()
        h.awaitAttempts(1)
        rule.onNodeWithText("youtube.com").assertExists()
        rule.onNodeWithText(" is locked", substring = true).assertExists()
        rule.onNodeWithText("Leave this site").assertExists()
        rule.onNodeWithText("Emergency unlock").assertExists()
        rule.onNodeWithText("Tap a coin to unlock").assertExists()
    }

    @Test
    fun unblockedSitesSearchTextAndBrowserPagesAreNotCovered() {
        h.connect()
        h.lock()
        listOf("example.com", "notyoutube.com", "youtube cats", "chrome://newtab", "about:blank").forEach {
            h.windowsChange(h.chrome(it))
            assertEquals(it, 0, h.overlayCount())
        }
        h.awaitAttempts(0)
    }

    @Test
    fun typingABlockedSiteIsNotCoveredUntilThePageShows() {
        h.connect()
        h.lock()
        h.windowsChange(h.chrome("example.com"))
        h.windowsChange(h.chrome("youtube.com", focused = true))
        assertEquals("editing keeps the last host", 0, h.overlayCount())
        h.windowsChange(h.chrome("youtube.com"))
        assertEquals(1, h.overlayCount())
    }

    @Test
    fun missingAddressBarKeepsTheSiteCovered() {
        lockedOnBlockedSite()
        h.windowsChange(h.chrome(null))
        assertEquals("full-screen video on the blocked site", 1, h.overlayCount())
        h.advance(3000)
        assertEquals(1, h.overlayCount())
    }

    @Test
    fun navigationInsideChromeIsPickedUpByTheHeartbeat() {
        h.connect()
        h.lock()
        h.windowsChange(h.chrome("example.com"))
        h.setWindows(h.chrome("youtube.com/shorts"))
        h.advance(999)
        assertEquals(0, h.overlayCount())
        h.advance(1)
        assertEquals(1, h.overlayCount())
        h.setWindows(h.chrome("example.com"))
        h.advance(1000)
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun websiteListChangeIsEvaluatedAtOnce() {
        h.connect()
        h.lock()
        h.windowsChange(h.chrome("reddit.com/r/all"))
        assertEquals(0, h.overlayCount())
        runBlocking { h.container.blockedSiteRepository.add(RoboSupport.FOCUS, "reddit.com") }
        h.idle()
        assertEquals(1, h.overlayCount())
    }

    @Test
    fun chromeOnTheAppListIsCoveredAsAnApp() {
        RoboSupport.installLauncherApps(chrome)
        h.connect()
        h.lock(chrome)
        h.windowsChange(h.chrome("youtube.com"))
        rule.waitForIdle()
        assertEquals(1, h.overlayCount())
        rule.onNodeWithText("Back to home screen").assertExists()
        pressBack()
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), h.globalActions())
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun siteInChromeBelowAnotherAppIsCovered() {
        h.connect()
        h.lock()
        h.windowsChange(h.app("com.other"), h.chrome("instagram.com"))
        assertEquals(1, h.overlayCount())
    }

    // ---- Reading only while LOCKED with a non-empty website list ----

    @Test
    fun addressBarIsReadOnlyWhileLockedAndWithAWebsiteList() {
        h.connect()
        h.windowsChange(h.chrome("youtube.com"))
        h.advance(2000)
        assertEquals("idle: not read", 0, ShadowViewIdNodeInfo.lookups)

        h.setSites()
        h.lock("com.blocked.app")
        h.windowsChange(h.chrome("youtube.com"))
        h.advance(2000)
        assertEquals(0, h.overlayCount())
        assertEquals("empty website list: not read", 0, ShadowViewIdNodeInfo.lookups)

        runBlocking { h.container.blockedSiteRepository.add(RoboSupport.FOCUS, "youtube.com") }
        h.idle()
        assertTrue(ShadowViewIdNodeInfo.lookups > 0)
        assertEquals(1, h.overlayCount())
    }

    @Test
    fun hostsAreForgottenWhenTheSessionEnds() {
        lockedOnBlockedSite()
        h.setWindows(h.chrome(null))
        h.unlock()
        assertEquals(0, h.overlayCount())
        h.lock()
        assertEquals("no address bar and no remembered host", 0, h.overlayCount())
    }

    // ---- Attempts, keyed by domain ----

    @Test
    fun attemptsAreCountedPerDomainWithTheSameGrace() {
        lockedOnBlockedSite()
        h.awaitAttempts(1)
        h.windowsChange(h.chrome("example.com"))
        h.windowsChange(h.chrome("www.youtube.com"))
        assertEquals(1, h.overlayCount())
        h.awaitAttempts(1) // same domain again within 5 s
        h.windowsChange(h.chrome("example.com"))
        h.windowsChange(h.chrome("instagram.com"))
        assertEquals(1, h.overlayCount())
        h.awaitAttempts(2) // another domain counts
        h.windowsChange(h.chrome("example.com"))
        h.advance(5000)
        h.windowsChange(h.chrome("instagram.com"))
        h.awaitAttempts(3) // same domain after the grace counts
    }

    // ---- Leave this site ----

    @Test
    fun leaveThisSiteOpensABlankPageAndTheOverlayGoesOnceTheAddressBarChanges() {
        lockedOnBlockedSite()
        rule.onNodeWithText("Leave this site").performClick()
        rule.waitForIdle()
        h.idle()
        assertBlankPageRequested()
        assertTrue("does not go home", h.globalActions().isEmpty())
        assertEquals("not hidden by hand", 1, h.overlayCount())
        // Chrome loads the blank page: the next heartbeat reads it and the rule hides the overlay.
        h.setWindows(h.chrome("about:blank"))
        h.advance(1000)
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun backKeyOverASiteLeavesTheSite() {
        lockedOnBlockedSite()
        pressBack()
        assertBlankPageRequested()
        assertTrue(h.globalActions().isEmpty())
        assertEquals(1, h.overlayCount())
    }

    @Test
    fun leaveThisSiteFallsBackToHomeWhenChromeCannotBeStarted() {
        shadowOf(RoboSupport.app).checkActivities(true) // no activity resolves, so startActivity throws
        lockedOnBlockedSite()
        pressBack()
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), h.globalActions())
        assertEquals(0, h.overlayCount())
        assertNull(shadowOf(RoboSupport.app).nextStartedActivity)
    }

    @Test
    fun overlayShowsTheNewTargetWhenChromeMovesToAnotherBlockedSite() {
        lockedOnBlockedSite()
        h.windowsChange(h.chrome("instagram.com"))
        rule.waitForIdle()
        assertEquals(1, h.overlayCount())
        rule.onNodeWithText("instagram.com").assertExists()
        assertNotEquals(0, h.attempts())
    }
}
