package com.focuscoin.app.robo

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.focuscoin.app.blocker.BlockOverlay
import com.focuscoin.app.blocker.BlockerAccessibilityService
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.WriteResult
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowWindowManagerImpl

/** Drives a real [BlockerAccessibilityService] with shadow windows and the shadow window manager. */
class BlockerHarness {
    val container get() = RoboSupport.container
    val service: BlockerAccessibilityService = Robolectric.setupService(BlockerAccessibilityService::class.java)
    private val shadowService get() = shadowOf(service)
    private val windowManager get() = Shadow.extract<ShadowWindowManagerImpl>(service.getSystemService(Context.WINDOW_SERVICE) as WindowManager)

    /** Calls the protected onServiceConnected, as the system does once the service is bound. */
    fun connect() {
        BlockerAccessibilityService::class.java.getDeclaredMethod("onServiceConnected").apply { isAccessible = true }.invoke(service)
        idle()
    }

    fun lock(vararg blocked: String) {
        runBlocking {
            blocked.forEach { container.blockedAppRepository.add(RoboSupport.FOCUS, it) }
            container.sessionRepository.start(RoboSupport.FOCUS, null)
        }
        idle()
    }

    fun unlock() {
        runBlocking { container.sessionRepository.end(RoboSupport.FOCUS, EndReason.COIN, null) }
        idle()
    }

    /** Sets what getWindows() returns, top-most first, without sending an event. */
    fun setWindows(vararg windows: AccessibilityWindowInfo) = shadowService.setWindows(windows.toList())

    /** Sets the window list and sends the event the system would send for the change. */
    fun windowsChange(vararg windows: AccessibilityWindowInfo) {
        setWindows(*windows)
        service.onAccessibilityEvent(AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOWS_CHANGED))
        idle()
    }

    fun app(pkg: String?) = RoboSupport.window(pkg)

    /**
     * A Chrome window. [urlBar] is the address-bar text (null: no address bar, as in full-screen video);
     * [focused] means the user is typing in it. The address bar sits one level below the root, so it is
     * found by view id, not by position. Needs [ShadowViewIdNodeInfo] in the test's shadows.
     */
    fun chrome(urlBar: String?, focused: Boolean = false, windowId: Int = CHROME_WINDOW_ID): AccessibilityWindowInfo {
        val window = AccessibilityWindowInfo.obtain()
        shadowOf(window).setType(AccessibilityWindowInfo.TYPE_APPLICATION)
        shadowOf(window).setId(windowId)
        val root = AccessibilityNodeInfo.obtain().apply { packageName = CHROME }
        val toolbar = AccessibilityNodeInfo.obtain().apply { packageName = CHROME; viewIdResourceName = "$CHROME:id/toolbar" }
        if (urlBar != null) {
            val bar = AccessibilityNodeInfo.obtain().apply {
                packageName = CHROME
                viewIdResourceName = "$CHROME:id/url_bar"
                text = urlBar
                isFocused = focused
            }
            shadowOf(toolbar).addChild(bar)
        }
        shadowOf(root).addChild(toolbar)
        shadowOf(window).setRoot(root)
        return window
    }

    fun setSites(vararg domains: String) = runBlocking {
        val repo = container.blockedSiteRepository
        repo.blockedDomains.value.forEach { check(repo.remove(RoboSupport.FOCUS, it) == WriteResult.OK) }
        domains.forEach { repo.add(RoboSupport.FOCUS, it) }
        idle()
    }

    /** Root views of block overlay windows currently added to the window manager. */
    fun overlays(): List<View> = windowManager.views.filter {
        (it.layoutParams as? WindowManager.LayoutParams)?.title == BlockOverlay.WINDOW_TITLE
    }

    fun overlayCount() = overlays().size

    fun overlayParams(): WindowManager.LayoutParams = overlays().single().layoutParams as WindowManager.LayoutParams

    fun globalActions(): List<Int> = shadowService.globalActionsPerformed

    fun attempts(): Int = container.sessionRepository.activeFor(RoboSupport.FOCUS)?.blockedAttempts ?: -1

    /** Waits for attempt writes on the container's background scope to land. */
    fun awaitAttempts(expected: Int) {
        RoboSupport.pumpUntil(what = "$expected attempts") { attempts() == expected }
        Thread.sleep(150)
        idle()
        check(attempts() == expected) { "expected $expected attempts, got ${attempts()}" }
    }

    fun idle() = shadowOf(Looper.getMainLooper()).idle()

    fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    companion object {
        const val CHROME = "com.android.chrome"
        const val CHROME_WINDOW_ID = 7
    }
}
