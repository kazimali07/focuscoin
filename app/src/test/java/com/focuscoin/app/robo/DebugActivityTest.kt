package com.focuscoin.app.robo

import android.content.Intent
import com.focuscoin.app.data.Session
import com.focuscoin.app.debug.DebugActivity
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.Websites
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.navigation.Routes
import com.focuscoin.app.ui.tap.TapActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebugActivityTest {
    private val container get() = RoboSupport.container

    @Before
    fun installApps() {
        RoboSupport.installLauncherApps(
            "com.google.android.youtube", "com.android.chrome",
            "com.example.a", "com.example.b", "com.example.c", "com.example.d", "com.example.e",
        )
    }

    private fun debug(cmd: String, vararg extras: Pair<String, String>) {
        val intent = Intent(RoboSupport.app, DebugActivity::class.java).putExtra("cmd", cmd)
        extras.forEach { intent.putExtra(it.first, it.second) }
        val controller = Robolectric.buildActivity(DebugActivity::class.java, intent).create()
        RoboSupport.pumpUntil(what = "debug $cmd to finish") { controller.get().isFinishing }
    }

    private fun sessions(): List<Session> = runBlocking { container.database.sessionDao().observeAll().first() }
    private fun active() = container.sessionRepository.activeFor(RoboSupport.FOCUS)

    @Test
    fun seedProducesSpecSection9Data() {
        debug("seed")
        val coins = runBlocking { container.coinRepository.coins.first() }
        assertEquals(setOf("Desk coin" to "04A1B2C3D4E5F6", "Bag coin" to "04112233445566"), coins.map { it.name to it.uidHex }.toSet())

        val blocked = container.blockedAppRepository.blockedPackages.value
        assertTrue("youtube and chrome blocked", blocked.containsAll(listOf("com.google.android.youtube", "com.android.chrome")))
        assertEquals(6, blocked.size)

        val all = sessions()
        assertEquals(9, all.size)
        assertTrue(all.all { it.endedAt != null })
        assertEquals(1, all.count { it.endReason == EndReason.EMERGENCY })
        assertTrue(all.any { it.blockedAttempts > 0 })
        val now = System.currentTimeMillis()
        assertTrue("within last seven days", all.all { it.startedAt > now - 7L * 24 * 3_600_000 })
        assertNull(active())
        // Prefs.onboardingComplete follows the DataStore through a collector in the container's
        // Dispatchers.Default scope, so it changes shortly after the write returns, not with it.
        RoboSupport.pumpUntil(what = "onboarding complete after seed") { container.prefs.onboardingComplete.value }
        assertEquals(Websites.DEFAULT_SITES.toSet(), container.blockedSiteRepository.blockedDomains.value)
    }

    @Test
    fun tapLocksThenSecondTapAfterDebounceUnlocks() {
        debug("seed")
        RoboSupport.enableService()
        debug("tap", "uid" to "04A1B2C3D4E5F6")
        assertNotNull("locked", active())
        val shown = shadowOf(RoboSupport.app).nextStartedActivity
        assertEquals(TapActivity::class.java.name, shown.component!!.className)

        Thread.sleep(3200)
        debug("tap", "uid" to "04A1B2C3D4E5F6")
        assertNull("unlocked", active())
        assertEquals(EndReason.COIN, sessions().first { it.endedAt != null && it.blockedAttempts == 0 }.let { s -> sessions().maxByOrNull { it.startedAt }!! }.endReason)
    }

    @Test
    fun tapWithinDebounceWindowChangesNothingMore() {
        debug("seed")
        RoboSupport.enableService()
        debug("tap", "uid" to "04A1B2C3D4E5F6")
        debug("tap", "uid" to "04A1B2C3D4E5F6")
        assertNotNull(active())
    }

    @Test
    fun resetReturnsToFirstLaunchState() {
        debug("seed")
        // So the check after reset below sees reset's write, not a value that never turned true.
        RoboSupport.pumpUntil(what = "onboarding complete after seed") { container.prefs.onboardingComplete.value }
        RoboSupport.enableService()
        debug("tap", "uid" to "04A1B2C3D4E5F6")
        assertNotNull(active())
        debug("reset")
        assertNull(active())
        assertTrue(container.blockedAppRepository.blockedPackages.value.isEmpty())
        assertTrue(runBlocking { container.coinRepository.coins.first() }.isEmpty())
        assertTrue(sessions().isEmpty())
        RoboSupport.pumpUntil(what = "onboarding not complete after reset") { !container.prefs.onboardingComplete.value }
    }

    @Test
    fun resetAndSeedPutTheWebsiteListBackToTheDefaults() {
        runBlocking {
            container.blockedSiteRepository.add(RoboSupport.FOCUS, "reddit.com")
            container.blockedSiteRepository.remove(RoboSupport.FOCUS, "youtube.com")
        }
        debug("reset")
        assertEquals(Websites.DEFAULT_SITES.toSet(), container.blockedSiteRepository.blockedDomains.value)
        assertEquals(Websites.DEFAULT_SITES.toSet(), runBlocking { container.database.blockedSiteDao().getAll() }.map { it.domain }.toSet())
        runBlocking { container.blockedSiteRepository.add(RoboSupport.FOCUS, "reddit.com") }
        debug("seed")
        assertEquals(Websites.DEFAULT_SITES.toSet(), container.blockedSiteRepository.blockedDomains.value)
    }

    /** SPEC 14.8: seed leaves Focus's adult switch off, seed2 turns it on for Night, reset turns it off. */
    @Test
    fun seedLeavesAdultSitesOffAndSeed2TurnsThemOnForNight() {
        runBlocking { container.profileRepository.setBlockAdult(RoboSupport.FOCUS, true) }
        debug("seed")
        assertEquals(listOf("Focus" to false), container.profileRepository.profiles.value.map { it.name to it.blockAdult })
        debug("seed2")
        assertEquals(listOf("Focus" to false, "Night" to true), container.profileRepository.profiles.value.map { it.name to it.blockAdult })
        RoboSupport.pumpUntil(what = "adult list loaded after seed2") { container.adultSiteList.matcher.value != null }
        debug("reset")
        assertEquals(listOf("Focus" to false), container.profileRepository.profiles.value.map { it.name to it.blockAdult })
    }

    @Test
    fun routeAcceptsWebsites() {
        debug("route", "route" to "websites")
        val started = shadowOf(RoboSupport.app).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component!!.className)
        assertEquals(Routes.WEBSITES, started.getStringExtra(MainActivity.EXTRA_ROUTE))
    }

    @Test
    fun routeOpensMainActivityWithRoute() {
        debug("route", "route" to "coins")
        val started = shadowOf(RoboSupport.app).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component!!.className)
        assertEquals("coins", started.getStringExtra(MainActivity.EXTRA_ROUTE))
    }
}
