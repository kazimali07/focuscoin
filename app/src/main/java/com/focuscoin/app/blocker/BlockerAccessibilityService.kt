package com.focuscoin.app.blocker

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Browser
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import com.focuscoin.app.appContainer
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.navigation.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * R7 / R13 / SPEC 5, 12, 13, 14: covers what any LOCKED profile blocks with [BlockOverlay]. It reads which
 * package each visible window belongs to and, only while some LOCKED profile has a website or blocks
 * adult sites, the address-bar node of supported browser windows (found by view id, the tree is never
 * walked). Nothing read is persisted and no URL, host or address-bar text is ever logged.
 *
 * The show/hide decision is [BlockDecider.coverTarget], re-evaluated on every event, on session,
 * block-list and website-list changes, and on a 1 s heartbeat while LOCKED and the screen is
 * interactive. All of it runs on the main thread.
 */
class BlockerAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val decider = BlockDecider()
    private val hostTracker = BrowserHostTracker()

    /** Non-null exactly while connected. */
    private var overlay: BlockOverlay? = null
    private var stateJob: Job? = null
    private var interactive = true
    private var heartbeatRunning = false
    private var screenReceiverRegistered = false

    private val heartbeat = object : Runnable {
        override fun run() {
            evaluate()
            if (heartbeatRunning) {
                handler.removeCallbacks(this)
                handler.postDelayed(this, HEARTBEAT_MS)
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> interactive = true
                Intent.ACTION_SCREEN_OFF -> interactive = false
                else -> return
            }
            updateHeartbeat()
            if (interactive) evaluate()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val container = appContainer
        container.setServiceConnected(true)
        container.refreshServiceStatus()
        container.sessionNotification.refresh()
        startBlocking()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = evaluate()

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        appContainer.setServiceConnected(false)
        stopBlocking()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stopBlocking()
        scope.cancel()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
        val container = appContainer
        container.setServiceConnected(false)
        container.refreshServiceStatus()
    }

    private fun startBlocking() {
        if (overlay != null) return
        overlay = BlockOverlay(
            this,
            onBackToHome = ::backToHome,
            onLeaveSite = ::leaveSite,
            onEmergencyUnlock = ::openEmergencyUnlock,
        )
        interactive = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        registerScreenReceiver()
        val container = appContainer
        // Main.immediate: the collector runs its first evaluation synchronously, right here. Any change to
        // the locked profiles or their block lists re-evaluates (SPEC 13.4).
        // SPEC 14.2: also re-evaluated when the adult list becomes available.
        stateJob = scope.launch {
            combine(container.activeBlocks, container.adultSiteList.matcher) { blocks, matcher -> blocks to matcher }.collect {
                updateHeartbeat()
                evaluate()
            }
        }
    }

    private fun stopBlocking() {
        stateJob?.cancel()
        stateJob = null
        val current = overlay ?: return
        overlay = null
        updateHeartbeat()
        unregisterScreenReceiver()
        hostTracker.clear()
        current.release()
    }

    /** SPEC 5 "One rule" with SPEC 12.5 and 13.4. Idempotent: safe to call any number of times. */
    private fun evaluate() {
        val overlay = overlay ?: return
        val container = appContainer
        val active = container.activeBlocks.value
        val locked = active.isNotEmpty()
        // The address bar is read only while some LOCKED profile has at least one website or has
        // "Block adult sites" on (SPEC 13.2 R7, 14.1).
        val readHosts = active.any { it.domains.isNotEmpty() || it.adult }
        if (!readHosts) hostTracker.clear()
        val windows = if (active.any { it.apps.isNotEmpty() || it.domains.isNotEmpty() || it.adult }) readVisibleWindows(readHosts) else emptyList()
        val cover = decider.coverTarget(active, packageName, windows, container.adultSiteList.matcher.value)
        if (cover == null) hideOverlay() else showOverlay(overlay, cover)
        if (!locked) decider.reset()
    }

    private fun showOverlay(overlay: BlockOverlay, cover: Cover) {
        val wasShown = overlay.isShown
        if (!overlay.show(cover) || wasShown) return
        if (decider.onShown(cover.target.key, SystemClock.elapsedRealtime())) {
            // One attempt on the session of every blocking profile (SPEC 13.2 R7).
            val container = appContainer
            val profileIds = cover.profileIds
            container.scope.launch { container.sessionRepository.recordBlockedAttempt(profileIds) }
        }
    }

    private fun hideOverlay() {
        val overlay = overlay ?: return
        val target = overlay.shownTarget ?: return
        overlay.hide()
        decider.onHidden(target.key, SystemClock.elapsedRealtime())
    }

    /** One `getWindows()` entry before hosts are resolved. [addressBar] is set only for a browser window that was read. */
    private class WindowReading(val window: AppWindow, val windowId: Int = 0, val addressBar: AddressBar? = null)

    /**
     * The `getWindows()` list (top-most first, as documented) mapped to [AppWindow]. Only application
     * windows not in picture-in-picture have their root read; a missing root leaves the package unknown.
     * When [readHosts], the address bar of each supported browser window is read and passed through
     * [hostTracker], which supplies [AppWindow.host].
     */
    private fun readVisibleWindows(readHosts: Boolean): List<AppWindow> {
        val infos = try {
            windows
        } catch (e: RuntimeException) {
            Log.w(TAG, "getWindows failed", e)
            return emptyList()
        }
        val readings = try {
            infos.map { readWindow(it, readHosts) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "reading windows failed: ${e.javaClass.simpleName}")
            return emptyList()
        } finally {
            if (Build.VERSION.SDK_INT < 33) {
                @Suppress("DEPRECATION")
                infos.forEach { it.recycle() }
            }
        }
        if (!readHosts) return readings.map { it.window }
        val hosts = hostTracker.update(readings.mapNotNull { r -> r.addressBar?.let { r.windowId to it } }.toMap())
        return readings.map { r -> if (r.addressBar != null) r.window.copy(host = hosts[r.windowId]) else r.window }
    }

    private fun readWindow(w: AccessibilityWindowInfo, readHosts: Boolean): WindowReading {
        val app = w.type == AccessibilityWindowInfo.TYPE_APPLICATION
        val pip = w.isInPictureInPictureMode
        if (!app || pip) return WindowReading(AppWindow(null, isApplication = app, isPictureInPicture = pip))
        val root = w.root ?: return WindowReading(AppWindow(null))
        try {
            val pkg = root.packageName?.toString()
            val browser = if (readHosts) SupportedBrowsers.forPackage(pkg) else null
            return if (browser == null) WindowReading(AppWindow(pkg))
            else WindowReading(AppWindow(pkg), windowId = w.id, addressBar = readAddressBar(root, browser))
        } finally {
            if (Build.VERSION.SDK_INT < 33) {
                @Suppress("DEPRECATION")
                root.recycle()
            }
        }
    }

    /** SPEC 12.4: the first node with the browser's address-bar view id; the node tree is not walked. */
    private fun readAddressBar(root: AccessibilityNodeInfo, browser: SupportedBrowser): AddressBar {
        val nodes = try {
            root.findAccessibilityNodeInfosByViewId(browser.urlBarViewId)
        } catch (e: RuntimeException) {
            Log.w(TAG, "address bar lookup failed: ${e.javaClass.simpleName}")
            return AddressBar.Missing
        }
        try {
            val node = nodes.firstOrNull() ?: return AddressBar.Missing
            return if (node.isFocused) AddressBar.Editing else AddressBar.Shown(node.text?.toString().orEmpty())
        } finally {
            if (Build.VERSION.SDK_INT < 33) {
                @Suppress("DEPRECATION")
                nodes.forEach { it.recycle() }
            }
        }
    }

    /** "Back to home screen" and the Back key (SPEC 5). */
    private fun backToHome() {
        hideOverlay()
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    /**
     * "Leave this site" and the Back key over a site (SPEC 12.6): open a blank page in the same browser,
     * always in a new tab ([Browser.EXTRA_CREATE_NEW_TAB]), because otherwise Chrome reuses an earlier tab
     * and, from an Incognito tab, loads the page in a hidden normal tab, leaving the blocked site on screen.
     * The overlay is not hidden here; the rule hides it once the address bar no longer shows a blocked
     * site. If the browser cannot be started, go home instead.
     */
    private fun leaveSite(site: CoverTarget.Site) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(BLANK_PAGE))
            .setPackage(site.browserPackage)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Browser.EXTRA_APPLICATION_ID, packageName)
            .putExtra(Browser.EXTRA_CREATE_NEW_TAB, true)
        try {
            startActivity(intent)
        } catch (e: RuntimeException) {
            Log.w(TAG, "could not open a blank page: ${e.javaClass.simpleName}")
            backToHome()
        }
    }

    /**
     * Opens the emergency screen with [candidates], the blocking profiles in profile order (SPEC 13.5).
     * Our window then comes to the front, and the rule hides the overlay.
     */
    private fun openEmergencyUnlock(candidates: List<Long>) {
        try {
            startActivity(MainActivity.routeIntent(this, Routes.EMERGENCY, profileIds = candidates))
        } catch (e: RuntimeException) {
            Log.w(TAG, "could not open emergency unlock", e)
        }
    }

    /** The heartbeat runs only while connected, LOCKED and the screen is interactive. */
    private fun updateHeartbeat() {
        val shouldRun = overlay != null && interactive && appContainer.activeBlocks.value.isNotEmpty()
        if (shouldRun == heartbeatRunning) return
        heartbeatRunning = shouldRun
        handler.removeCallbacks(heartbeat)
        if (shouldRun) handler.postDelayed(heartbeat, HEARTBEAT_MS)
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiverRegistered = true
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        screenReceiverRegistered = false
        try {
            unregisterReceiver(screenReceiver)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "screen receiver was not registered", e)
        }
    }

    private companion object {
        const val TAG = "BlockerService"
        const val HEARTBEAT_MS = 1000L
        const val BLANK_PAGE = "about:blank"
    }
}
