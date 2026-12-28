package com.focuscoin.app.robo

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BlockerServiceTest {
    private val h = BlockerHarness()
    private val blocked = "com.blocked.app"
    private val launcher = "com.launcher"
    private val own get() = RoboSupport.app.packageName

    /** Releases any overlay so its composition does not outlive the test and keep later compose tests busy. */
    @After
    fun releaseService() {
        h.service.onDestroy()
        h.idle()
    }

    /** LOCKED with [blocked] on the list and its window in front, overlay up and counted once. */
    private fun showOverBlockedApp() {
        h.connect()
        h.lock(blocked)
        h.windowsChange(h.app(blocked))
        assertEquals(1, h.overlayCount())
    }

    // ---- The rule, through the service ----

    @Test
    fun overlayShownWhenBlockedAppWindowVisibleWhileLocked() {
        showOverBlockedApp()
        h.awaitAttempts(1)
        val params = h.overlayParams()
        assertEquals(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, params.type)
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, params.width)
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, params.height)
        assertEquals("focusable, for Back", 0, params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        assertEquals("touchable", 0, params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        assertEquals("behind the bars", 0, params.fitInsetsTypes)
        assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS, params.layoutInDisplayCutoutMode)
    }

    @Test
    fun overlayHiddenWhenWindowListChangesToLauncher() {
        showOverBlockedApp()
        h.windowsChange(h.app(launcher))
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun overlayHiddenWhenSessionEnds() {
        showOverBlockedApp()
        h.unlock()
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun overlayShownWhenSessionStartsOverBlockedApp() {
        h.connect()
        runBlocking { h.container.blockedAppRepository.add(RoboSupport.FOCUS, blocked) }
        h.setWindows(h.app(blocked))
        h.idle()
        assertEquals(0, h.overlayCount())
        h.lock()
        assertEquals(1, h.overlayCount())
        h.awaitAttempts(1)
    }

    @Test
    fun overlayShownWhenBlockListGainsTheAppInFront() {
        h.connect()
        h.lock("com.other.blocked")
        h.windowsChange(h.app(blocked))
        assertEquals(0, h.overlayCount())
        runBlocking { h.container.blockedAppRepository.add(RoboSupport.FOCUS, blocked) }
        h.idle()
        assertEquals(1, h.overlayCount())
    }

    @Test
    fun secondWindowOfBlockedAppKeepsOneOverlayAndDoesNotCountAgain() {
        showOverBlockedApp()
        h.awaitAttempts(1)
        h.windowsChange(h.app(blocked), h.app(blocked))
        assertEquals(1, h.overlayCount())
        h.awaitAttempts(1)
    }

    @Test
    fun overlayShownAgainWhenBlockedAppOpensSecondWindowAfterLeaving() {
        showOverBlockedApp()
        h.windowsChange(h.app(launcher))
        assertEquals(0, h.overlayCount())
        // A deep link or trampoline brings a new window of the blocked app over the launcher.
        h.windowsChange(h.app(blocked), h.app(launcher))
        assertEquals(1, h.overlayCount())
        h.awaitAttempts(1)
    }

    @Test
    fun hiddenWhileOwnActivityOnTopAndShownAgainWhenItGoes() {
        showOverBlockedApp()
        h.awaitAttempts(1)
        // TapActivity or MainActivity covers the blocked app, so getWindows() no longer lists it.
        h.windowsChange(h.app(own))
        assertEquals(0, h.overlayCount())
        // TapActivity closes: no event is guaranteed, the heartbeat finds the blocked app again.
        h.setWindows(h.app(blocked))
        h.advance(1000)
        assertEquals(1, h.overlayCount())
        h.awaitAttempts(1) // shown again within 5 s for the same package
    }

    @Test
    fun splitScreenWithBlockedAppBelowStillCovers() {
        h.connect()
        h.lock(blocked)
        h.windowsChange(h.app("com.other"), h.app(blocked))
        assertEquals(1, h.overlayCount())
    }

    @Test
    fun ownPackageIsNeverCoveredEvenIfListed() {
        h.connect()
        h.lock(own)
        h.windowsChange(h.app(own))
        assertEquals(0, h.overlayCount())
        h.awaitAttempts(0)
    }

    @Test
    fun unblockedPictureInPictureAndUnknownWindowsAreNotCovered() {
        h.connect()
        h.lock(blocked)
        h.windowsChange(h.app("com.other"))
        assertEquals(0, h.overlayCount())
        h.windowsChange(RoboSupport.window(blocked, pip = true), h.app(launcher))
        assertEquals("picture-in-picture", 0, h.overlayCount())
        h.windowsChange(RoboSupport.window(blocked, type = AccessibilityWindowInfo.TYPE_SYSTEM))
        assertEquals("not an application window", 0, h.overlayCount())
        h.windowsChange(h.app(null))
        assertEquals("root unavailable", 0, h.overlayCount())
        h.awaitAttempts(0)
    }

    @Test
    fun idleNeverCovers() {
        h.connect()
        runBlocking { h.container.blockedAppRepository.add(RoboSupport.FOCUS, blocked) }
        h.windowsChange(h.app(blocked))
        h.advance(3000)
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun nothingIsShownBeforeTheServiceIsConnected() {
        h.lock(blocked)
        h.windowsChange(h.app(blocked))
        assertEquals(0, h.overlayCount())
    }

    // ---- Heartbeat ----

    @Test
    fun heartbeatReevaluatesWithoutAnyEvent() {
        h.connect()
        h.lock(blocked)
        h.setWindows(h.app(blocked))
        h.advance(999)
        assertEquals(0, h.overlayCount())
        h.advance(1)
        assertEquals(1, h.overlayCount())
        h.setWindows(h.app(launcher))
        h.advance(1000)
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun heartbeatStopsWhenSessionEnds() {
        h.connect()
        h.lock(blocked)
        h.unlock()
        h.advance(5000)
        assertEquals("nothing left scheduled on the main looper", Duration.ZERO, shadowOf(Looper.getMainLooper()).nextScheduledTaskTime)
    }

    @Test
    fun heartbeatDoesNotRunWhileScreenIsOff() {
        h.connect()
        h.lock(blocked)
        RoboSupport.app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        h.idle()
        h.setWindows(h.app(blocked))
        h.advance(5000)
        assertEquals(0, h.overlayCount())
        RoboSupport.app.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        h.idle()
        assertEquals("screen on evaluates at once", 1, h.overlayCount())
        h.setWindows(h.app(launcher))
        h.advance(1000)
        assertEquals("heartbeat running again", 0, h.overlayCount())
    }

    // ---- Actions ----

    @Test
    fun backKeyHidesOverlayAndGoesHome() {
        showOverBlockedApp()
        val root = h.overlays().single()
        root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        h.idle()
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), h.globalActions())
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun overlayConsumesTouchesItsContentDoesNotUse() {
        showOverBlockedApp()
        val root = h.overlays().single()
        val down = android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_DOWN, 1f, 1f, 0)
        assertTrue(root.dispatchTouchEvent(down))
    }

    // ---- Window lifecycle ----

    @Test
    fun showAndHideTwentyTimesLeavesAtMostOneOverlayAndReleasesEachTree() {
        h.connect()
        h.lock(blocked)
        val removed = mutableListOf<android.view.View>()
        repeat(20) {
            h.windowsChange(h.app(blocked))
            assertEquals(1, h.overlayCount())
            val root = h.overlays().single()
            assertEquals(Lifecycle.State.RESUMED, root.findViewTreeLifecycleOwner()!!.lifecycle.currentState)
            h.windowsChange(h.app(blocked)) // repeat event while shown: no second window
            assertEquals(1, h.overlayCount())
            h.windowsChange(h.app(launcher))
            assertEquals(0, h.overlayCount())
            removed += root
        }
        assertEquals(20, removed.toSet().size)
        removed.forEach { root ->
            assertFalse(root.isAttachedToWindow)
            assertEquals(Lifecycle.State.DESTROYED, root.findViewTreeLifecycleOwner()!!.lifecycle.currentState)
            assertFalse("composition disposed", ((root as ViewGroup).getChildAt(0) as ComposeView).hasComposition)
        }
    }

    @Test
    fun overlayRemovedOnUnbindAndOnDestroy() {
        showOverBlockedApp()
        h.service.onUnbind(null)
        assertEquals(0, h.overlayCount())
        h.windowsChange(h.app(blocked))
        assertEquals("disconnected service shows nothing", 0, h.overlayCount())

        h.connect()
        h.windowsChange(h.app(blocked))
        assertEquals(1, h.overlayCount())
        h.service.onDestroy()
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun connectionFlagFollowsServiceLifecycle() {
        h.connect()
        assertEquals(true, h.container.serviceConnected.value)
        h.service.onUnbind(null)
        assertEquals(false, h.container.serviceConnected.value)
        h.connect()
        h.service.onDestroy()
        assertEquals(false, h.container.serviceConnected.value)
    }
}
