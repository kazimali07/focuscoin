package com.focuscoin.app.robo

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import com.focuscoin.app.debug.DebugActivity
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.Websites
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.common.ProfileText
import com.focuscoin.app.ui.navigation.Routes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** SPEC 13.2 R10, the 13.4 formatters from strings.xml and the 13.6 debug hooks, on the real container. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfilesCoreTest {
    private val container get() = RoboSupport.container
    private val manager get() = RoboSupport.app.getSystemService(NotificationManager::class.java)

    @Before
    fun grant() {
        shadowOf(RoboSupport.app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun addNight(): Long = runBlocking {
        container.coinRepository.addToNewProfile("04AABBCCDDEEFF", "Night coin", false, "Night").coin!!.profileId
    }

    private fun notification(): Notification? = shadowOf(manager).getNotification(1)
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    // ---- Formatters with the real strings ----

    @Test
    fun formattersUseTheWordsFromStringsXml() {
        val text = ProfileText(RoboSupport.app)
        assertEquals("4 apps", text.blockList(4, 0))
        assertEquals("4 apps, 2 websites", text.blockList(4, 2))
        assertEquals("1 website", text.blockList(0, 1))
        assertEquals("1 app, 1 website blocked", text.blockCount(1, 1))
        assertEquals("Focus", text.profileNames(listOf("Focus")))
        assertEquals("Focus and Night", text.profileNames(listOf("Focus", "Night")))
        assertEquals("Focus, Night and Work", text.profileNames(listOf("Focus", "Night", "Work")))
    }

    // ---- R10 ----
    // These call refresh() themselves. Each first stops AppContainer.start's collector, which also calls
    // refresh() on Dispatchers.Default and could otherwise post text from an older state after the test's
    // own refresh, or re-post after its cancel.

    @Test
    fun r10_singleProfileKeepsTheV11Text() {
        RoboSupport.stopBackgroundWork()
        runBlocking { container.sessionRepository.start(RoboSupport.FOCUS, null) }
        container.sessionNotification.refresh()
        val posted = notification()!!
        assertEquals("Tap a coin to unlock", posted.text())
        assertEquals("Focus session active", posted.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals(container.activeBlocks.value.single().startedAt, posted.`when`)
    }

    @Test
    fun r10_multiProfileNamesTheLockedProfilesAndCountsFromTheEarliestStart() {
        RoboSupport.stopBackgroundWork()
        val night = addNight()
        val nightStart = runBlocking { container.sessionRepository.start(night, null)!! }.startedAt
        container.sessionNotification.refresh()
        assertEquals("Night locked. Tap a coin to unlock.", notification()!!.text())

        Thread.sleep(5)
        runBlocking { container.sessionRepository.start(RoboSupport.FOCUS, null) }
        container.sessionNotification.refresh()
        val both = notification()!!
        assertEquals("Focus and Night locked. Tap a coin to unlock.", both.text())
        assertEquals(nightStart, both.`when`)
        assertTrue(both.flags and Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test
    fun r10_multiProfileWithOnlyFocusLockedStillNamesIt() {
        RoboSupport.stopBackgroundWork()
        addNight()
        runBlocking { container.sessionRepository.start(RoboSupport.FOCUS, null) }
        container.sessionNotification.refresh()
        assertEquals("Focus locked. Tap a coin to unlock.", notification()!!.text())
    }

    @Test
    fun r10_staysWhileOneProfileIsLockedAndIsRemovedWhenNoneIs() {
        RoboSupport.stopBackgroundWork()
        val night = addNight()
        runBlocking {
            container.sessionRepository.start(RoboSupport.FOCUS, null)
            container.sessionRepository.start(night, null)
            container.sessionRepository.end(RoboSupport.FOCUS, EndReason.COIN, null)
        }
        container.sessionNotification.refresh()
        assertEquals("Night locked. Tap a coin to unlock.", notification()!!.text())
        runBlocking { container.sessionRepository.end(night, EndReason.COIN, null) }
        container.sessionNotification.refresh()
        assertNull(notification())
    }

    // ---- Debug hooks (SPEC 13.6) ----

    private fun debug(cmd: String, route: String? = null, profileId: Long? = null) {
        val intent = Intent(RoboSupport.app, DebugActivity::class.java).putExtra("cmd", cmd)
        if (route != null) intent.putExtra("route", route)
        if (profileId != null) intent.putExtra("profileId", profileId)
        val controller = Robolectric.buildActivity(DebugActivity::class.java, intent).create()
        RoboSupport.pumpUntil(what = "debug $cmd to finish") { controller.get().isFinishing }
    }

    @Test
    fun seedPutsEverythingInFocusAndSeed2AddsNight() {
        debug("seed")
        assertEquals(listOf("Focus"), container.profileRepository.profiles.value.map { it.name })
        val sessions = runBlocking { container.sessionRepository.sessions.first() }
        assertTrue(sessions.all { it.profileId == RoboSupport.FOCUS && it.profileName == "Focus" })
        assertTrue(runBlocking { container.coinRepository.coins.first() }.all { it.profileId == RoboSupport.FOCUS })

        debug("seed2")
        val profiles = container.profileRepository.profiles.value
        assertEquals(listOf("Focus", "Night"), profiles.map { it.name })
        val night = profiles.last()
        assertFalse(night.allowEmergency)
        val nightCoin = runBlocking { container.coinRepository.findByUid("04AABBCCDDEEFF") }!!
        assertEquals("Night coin" to night.id, nightCoin.name to nightCoin.profileId)
        assertEquals(setOf("example.com", "example.org"), container.blockedSiteRepository.domainsOf(night.id))
        assertTrue(container.blockedAppRepository.packagesOf(night.id).isEmpty())
        assertEquals(Websites.DEFAULT_SITES.toSet(), container.blockedSiteRepository.domainsOf(RoboSupport.FOCUS))
        assertEquals(9, runBlocking { container.sessionRepository.sessions.first() }.size)
    }

    @Test
    fun resetReturnsToOneEmptyFocusProfileWithTheDefaultSites() {
        debug("seed2")
        debug("reset")
        val profiles = container.profileRepository.profiles.value
        assertEquals(listOf(RoboSupport.FOCUS to "Focus"), profiles.map { it.id to it.name })
        assertTrue(profiles.single().allowEmergency)
        assertEquals(mapOf(RoboSupport.FOCUS to Websites.DEFAULT_SITES.toSet()), container.blockedSiteRepository.domainsByProfile.value)
        assertTrue(container.blockedAppRepository.packagesByProfile.value.isEmpty())
        assertTrue(runBlocking { container.coinRepository.coins.first() }.isEmpty())
        assertTrue(container.activeBlocks.value.isEmpty())
    }

    @Test
    fun routePassesAProfileIdForAppsAndWebsites() {
        debug("seed2")
        debug("route", Routes.WEBSITES, profileId = 2)
        val websites = shadowOf(RoboSupport.app).nextStartedActivity
        assertEquals(Routes.WEBSITES, websites.getStringExtra(MainActivity.EXTRA_ROUTE))
        assertArrayEquals(longArrayOf(2), websites.getLongArrayExtra(MainActivity.EXTRA_PROFILE_IDS))
        debug("route", Routes.APPS)
        val apps = shadowOf(RoboSupport.app).nextStartedActivity
        assertEquals(Routes.APPS, apps.getStringExtra(MainActivity.EXTRA_ROUTE))
        assertNull("optional for apps", apps.getLongArrayExtra(MainActivity.EXTRA_PROFILE_IDS))
    }

    @Test
    fun routeRefusesAnUnknownProfileIdAndAProfileIdOnRoutesThatTakeNone() {
        debug("route", Routes.WEBSITES, profileId = 9)
        assertNull(shadowOf(RoboSupport.app).nextStartedActivity)
        debug("route", Routes.COINS, profileId = 1)
        assertNull(shadowOf(RoboSupport.app).nextStartedActivity)
    }
}
