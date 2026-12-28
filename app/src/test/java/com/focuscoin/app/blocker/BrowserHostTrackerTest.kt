package com.focuscoin.app.blocker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserHostTrackerTest {
    private val tracker = BrowserHostTracker()

    private fun shown(text: String) = AddressBar.Shown(text)

    @Test
    fun shownSetsTheHostOfTheText() {
        assertEquals(mapOf(1 to "m.youtube.com"), tracker.update(mapOf(1 to shown("m.youtube.com/watch?v=1"))))
    }

    @Test
    fun shownTextThatIsNotAHostSetsNull() {
        tracker.update(mapOf(1 to shown("youtube.com")))
        assertEquals(mapOf(1 to null), tracker.update(mapOf(1 to shown("cats and dogs"))))
        assertEquals(mapOf(1 to null), tracker.update(mapOf(1 to shown(""))))
    }

    @Test
    fun editingKeepsTheStoredHost() {
        tracker.update(mapOf(1 to shown("example.com")))
        assertEquals("typing does not change the host", mapOf(1 to "example.com"), tracker.update(mapOf(1 to AddressBar.Editing)))
    }

    @Test
    fun missingKeepsTheStoredHost() {
        tracker.update(mapOf(1 to shown("youtube.com")))
        assertEquals("full-screen video keeps the host", mapOf(1 to "youtube.com"), tracker.update(mapOf(1 to AddressBar.Missing)))
        assertEquals(mapOf(1 to "youtube.com"), tracker.update(mapOf(1 to AddressBar.Missing)))
    }

    @Test
    fun editingOrMissingWithNothingStoredIsNull() {
        assertEquals(mapOf(1 to null), tracker.update(mapOf(1 to AddressBar.Missing)))
        assertEquals(mapOf(2 to null), tracker.update(mapOf(2 to AddressBar.Editing)))
    }

    @Test
    fun shownAfterEditingReplacesTheHost() {
        tracker.update(mapOf(1 to shown("example.com")))
        tracker.update(mapOf(1 to AddressBar.Editing))
        assertEquals(mapOf(1 to "youtube.com"), tracker.update(mapOf(1 to shown("youtube.com"))))
    }

    @Test
    fun windowsAreTrackedSeparately() {
        tracker.update(mapOf(1 to shown("youtube.com"), 2 to shown("example.com")))
        assertEquals(
            mapOf(1 to "youtube.com", 2 to "instagram.com"),
            tracker.update(mapOf(1 to AddressBar.Missing, 2 to shown("instagram.com"))),
        )
    }

    @Test
    fun windowsAbsentFromAnUpdateAreDropped() {
        tracker.update(mapOf(1 to shown("youtube.com"), 2 to shown("example.com")))
        assertEquals(mapOf(2 to "example.com"), tracker.update(mapOf(2 to AddressBar.Missing)))
        assertEquals("window 1 was forgotten", mapOf(1 to null), tracker.update(mapOf(1 to AddressBar.Missing)))
    }

    @Test
    fun emptyUpdateDropsEverything() {
        tracker.update(mapOf(1 to shown("youtube.com")))
        assertTrue(tracker.update(emptyMap()).isEmpty())
        assertNull(tracker.update(mapOf(1 to AddressBar.Missing))[1])
    }

    @Test
    fun clearForgetsEverything() {
        tracker.update(mapOf(1 to shown("youtube.com")))
        tracker.clear()
        assertEquals(mapOf(1 to null), tracker.update(mapOf(1 to AddressBar.Missing)))
    }

    @Test
    fun onlyChromeIsSupported() {
        assertEquals(listOf(SupportedBrowser("com.android.chrome", "com.android.chrome:id/url_bar")), SupportedBrowsers.ALL)
        assertEquals(SupportedBrowsers.ALL.single(), SupportedBrowsers.forPackage("com.android.chrome"))
        assertNull(SupportedBrowsers.forPackage("org.mozilla.firefox"))
        assertNull(SupportedBrowsers.forPackage(null))
    }
}
