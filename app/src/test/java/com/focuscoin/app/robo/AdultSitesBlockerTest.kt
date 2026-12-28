package com.focuscoin.app.robo

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.focuscoin.app.data.AdultSiteList
import com.focuscoin.app.domain.WriteResult
import android.content.Intent
import com.focuscoin.app.ui.tap.TapOutcomeExtras
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * SPEC 14.1 and 14.2 through the real service, overlay, container and shipped assets: a profile that
 * blocks adult sites and nothing else. Only the debug test domain is used; no real list entry appears.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [ShadowViewIdNodeInfo::class])
class AdultSitesBlockerTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val h = BlockerHarness()
    private val container get() = h.container
    private val focus = RoboSupport.FOCUS
    private var night = 0L
    private val testDomain = "focuscoin-adult-test.example"
    private val focusApp = "com.focus.app"

    @Before
    fun nightBlocksOnlyAdultSites() {
        ShadowViewIdNodeInfo.resetLookups()
        RoboSupport.installLauncherApps(focusApp)
        runBlocking {
            // Focus blocks one app and no websites, so only Night's switch makes the address bar readable.
            for (d in container.blockedSiteRepository.domainsOf(focus)) container.blockedSiteRepository.remove(focus, d)
            container.blockedAppRepository.add(focus, focusApp)
            night = container.coinRepository.addToNewProfile("04AABBCCDDEEFF", "Night coin", false, "Night").coin!!.profileId
        }
        h.connect()
    }

    @After
    fun releaseService() {
        h.service.onDestroy()
        h.idle()
    }

    private fun lockNight() {
        runBlocking {
            assertEquals(WriteResult.OK, container.profileRepository.setBlockAdult(night, true))
            container.sessionRepository.start(night, null)
        }
        RoboSupport.pumpUntil(what = "adult list loaded") { container.adultSiteList.matcher.value != null }
        h.idle()
    }

    @Test
    fun theListIsNotLoadedUntilASwitchIsOn() {
        assertNull(container.adultSiteList.matcher.value)
        lockNight()
        val matcher = container.adultSiteList.matcher.value!!
        // Debug builds hold the shipped list plus the test domain.
        assertEquals(container.adultDomainCount + 1, matcher.size)
    }

    @Test
    fun anAdultOnlyProfileCoversTheTestDomainAndItsSubdomainsInChrome() {
        lockNight()
        assertTrue(container.activeBlocks.value.single().adult)
        h.windowsChange(h.chrome(testDomain))
        assertEquals(1, h.overlayCount())
        assertTrue("the address bar was read", ShadowViewIdNodeInfo.lookups > 0)
        rule.waitForIdle()
        // The block screen draws the name and " is locked" as two texts (BlockScreen), so check both.
        rule.onNodeWithText(testDomain).assertExists()
        rule.onNodeWithText(" is locked", substring = true).assertExists()
        h.windowsChange(h.chrome("example.com"))
        assertEquals(0, h.overlayCount())
        h.windowsChange(h.chrome("https://m.$testDomain/page"))
        assertEquals(1, h.overlayCount())
        RoboSupport.pumpUntil(what = "one attempt on Night") { container.sessionRepository.activeFor(night)?.blockedAttempts == 1 }
    }

    @Test
    fun theAddressBarIsNotReadWhileOnlyAProfileWithoutWebsitesOrAdultSitesIsLocked() {
        runBlocking {
            container.profileRepository.setBlockAdult(night, true)
            container.sessionRepository.start(focus, null)
        }
        h.idle()
        h.windowsChange(h.chrome(testDomain))
        h.advance(2_000)
        assertEquals("Night is idle; Focus has no websites", 0, ShadowViewIdNodeInfo.lookups)
        assertEquals(0, h.overlayCount())
    }

    @Test
    fun whileLockedTheSwitchCannotBeTurnedOffSoTheSiteStaysCovered() {
        lockNight()
        h.windowsChange(h.chrome(testDomain))
        assertEquals(1, h.overlayCount())
        runBlocking { assertEquals(WriteResult.SESSION_ACTIVE, container.profileRepository.setBlockAdult(night, false)) }
        h.idle()
        h.windowsChange(h.chrome(testDomain))
        assertEquals(1, h.overlayCount())
    }

    @Test
    fun theTapResultIntentCarriesTheAdultFlag() {
        val outcome = com.focuscoin.app.domain.TapOutcome.Locked("Night", 0, 0, adult = true)
        assertEquals(outcome, TapOutcomeExtras.read(TapOutcomeExtras.write(Intent(), outcome)))
    }

    @Test
    fun theDebugAssetIsPresentInDebugBuilds() {
        assertNotNull(AdultSiteList.assetOpener(RoboSupport.app)(AdultSiteList.DEBUG_ASSET)?.use { it.readBytes() })
    }
}
