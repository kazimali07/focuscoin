package com.focuscoin.app.robo

import android.accessibilityservice.AccessibilityService
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.navigation.Routes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The Compose content of the overlay window, found through the compose test rule's root registry. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BlockOverlayTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val h = BlockerHarness()
    private val blocked = "com.blocked.app"

    /** Releases any overlay so its composition does not outlive the test and keep later compose tests busy. */
    @After
    fun releaseService() {
        h.service.onDestroy()
        h.idle()
    }

    private fun showOverBlockedApp() {
        RoboSupport.installLauncherApps(blocked)
        h.connect()
        h.lock(blocked)
        h.windowsChange(h.app(blocked))
        rule.waitForIdle()
        assertEquals(1, h.overlayCount())
    }

    @Test
    fun overlayRendersTheBlockScreenForTheBlockedApp() {
        showOverBlockedApp()
        rule.onNodeWithText(" is locked", substring = true).assertExists()
        rule.onNodeWithText(blocked).assertExists()
        rule.onNodeWithText("Tap a coin to unlock").assertExists()
    }

    @Test
    fun primaryButtonHidesOverlayAndGoesHome() {
        showOverBlockedApp()
        rule.onNodeWithText("Back to home screen").performClick()
        rule.waitForIdle()
        h.idle()
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), h.globalActions())
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun emergencyButtonOpensEmergencyRouteAndOverlayStaysUntilOurWindowIsInFront() {
        showOverBlockedApp()
        rule.onNodeWithText("Emergency unlock").performClick()
        rule.waitForIdle()
        h.idle()
        val started = shadowOf(RoboSupport.app).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component!!.className)
        assertEquals(Routes.EMERGENCY, started.getStringExtra(MainActivity.EXTRA_ROUTE))
        assertTrue(h.globalActions().isEmpty())
        assertEquals(1, h.overlayCount())
        h.windowsChange(h.app(RoboSupport.app.packageName))
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun sessionTimerTicks() {
        showOverBlockedApp()
        val first = rule.onNodeWithText("Focus session", substring = true).fetchSemanticsNode().config
            .let { it[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString() }
        Thread.sleep(2100)
        rule.mainClock.advanceTimeBy(2000)
        h.advance(2000)
        rule.waitForIdle()
        val later = rule.onNodeWithText("Focus session", substring = true).fetchSemanticsNode().config
            .let { it[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString() }
        assertNotEquals(first, later)
    }
}
