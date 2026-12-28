package com.focuscoin.app.blocker

import com.focuscoin.app.domain.Websites

/** A browser whose address bar the service reads (SPEC 12.4). */
data class SupportedBrowser(val packageName: String, val urlBarViewId: String)

object SupportedBrowsers {
    /** Only Chrome is supported. */
    val ALL: List<SupportedBrowser> = listOf(
        SupportedBrowser("com.android.chrome", "com.android.chrome:id/url_bar"),
    )

    fun forPackage(packageName: String?): SupportedBrowser? = ALL.firstOrNull { it.packageName == packageName }
}

/** What one read of a browser window's address bar found (SPEC 12.4). */
sealed interface AddressBar {
    /** The address bar is there and not focused; [text] is what it shows. */
    data class Shown(val text: String) : AddressBar

    /** The address bar is focused: the user is typing in it. */
    data object Editing : AddressBar

    /** No address bar: full-screen video, toolbar scrolled away, tab switcher, browser settings. */
    data object Missing : AddressBar
}

/**
 * The last known host per browser window (SPEC 12.4), with no Android dependencies. [AddressBar.Shown]
 * replaces the stored host with [Websites.hostOf] of its text (possibly null); [AddressBar.Editing] and
 * [AddressBar.Missing] keep it. Windows not read in an update are forgotten. Holds hosts in memory only.
 * Not thread-safe: the service calls it from the main thread only.
 */
class BrowserHostTracker {
    private val hosts = HashMap<Int, String?>()

    /** Applies one evaluation's readings, keyed by accessibility window id; returns the host per window id. */
    fun update(readings: Map<Int, AddressBar>): Map<Int, String?> {
        hosts.keys.retainAll(readings.keys)
        for ((windowId, reading) in readings) {
            when (reading) {
                is AddressBar.Shown -> hosts[windowId] = Websites.hostOf(reading.text)
                AddressBar.Editing, AddressBar.Missing -> if (windowId !in hosts) hosts[windowId] = null
            }
        }
        return HashMap(hosts)
    }

    /** Forget everything; called whenever the state is not LOCKED or the address bar is not read. */
    fun clear() {
        hosts.clear()
    }
}
