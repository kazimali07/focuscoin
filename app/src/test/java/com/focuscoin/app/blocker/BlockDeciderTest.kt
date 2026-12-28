package com.focuscoin.app.blocker

import com.focuscoin.app.domain.ActiveBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockDeciderTest {
    private val decider = BlockDecider()
    private val own = "com.focuscoin.app"
    private val blocked = setOf("com.youtube", "com.facebook", own)

    private val chrome = "com.android.chrome"
    private val sites = setOf("youtube.com", "instagram.com")

    private fun app(pkg: String?) = AppWindow(pkg)
    private fun browser(host: String?, pkg: String = chrome) = AppWindow(pkg, host = host)

    /** One LOCKED profile with these lists, or none when not [locked] (the single-profile v1.1 cases). */
    private fun active(locked: Boolean, apps: Set<String>, domains: Set<String>) =
        if (locked) listOf(ActiveBlock(1, "Focus", apps, domains, allowEmergency = true, startedAt = 0)) else emptyList()

    /** The covered package for an app target, as the v1 tests expect; fails on a site target. */
    private fun target(vararg windows: AppWindow, locked: Boolean = true, list: Set<String> = blocked) =
        when (val t = decider.coverTarget(active(locked, list, emptySet()), own, windows.toList())?.target) {
            null -> null
            is CoverTarget.App -> t.packageName
            is CoverTarget.Site -> throw AssertionError("unexpected site target $t")
        }

    private fun cover(vararg windows: AppWindow, locked: Boolean = true, apps: Set<String> = blocked, domains: Set<String> = sites) =
        decider.coverTarget(active(locked, apps, domains), own, windows.toList())?.target

    // ---- One rule ----

    @Test fun idleNeverCovers() = assertNull(target(app("com.youtube"), locked = false))

    @Test fun lockedCoversBlockedTopWindow() = assertEquals("com.youtube", target(app("com.youtube")))

    @Test fun emptyBlockListNeverCovers() = assertNull(target(app("com.youtube"), list = emptySet()))

    @Test fun noWindowsNeverCovers() = assertNull(target())

    @Test fun unblockedWindowsOnlyDoNotCover() = assertNull(target(app("com.launcher"), app("com.other")))

    @Test fun blockedWindowBelowTheTopOneStillCovers() =
        // Split screen: an unblocked app on top, a blocked app also visible.
        assertEquals("com.facebook", target(app("com.other"), app("com.facebook")))

    @Test fun ownPackageListedAsBlockedIsNeverCovered() = assertNull(target(app(own)))

    @Test fun ownWindowOnTopOfBlockedAppStillCoversTheVisibleBlockedApp() =
        assertEquals("com.youtube", target(app(own), app("com.youtube")))

    @Test fun pictureInPictureWindowIsIgnored() =
        assertNull(target(AppWindow("com.youtube", isPictureInPicture = true), app("com.launcher")))

    @Test fun nonApplicationWindowIsIgnored() =
        assertNull(target(AppWindow("com.youtube", isApplication = false), app("com.launcher")))

    @Test fun unknownPackageIsIgnored() = assertNull(target(app(null), app("com.launcher")))

    @Test fun unknownWindowOnTopDoesNotHideBlockedWindowBelow() =
        assertEquals("com.youtube", target(app(null), app("com.youtube")))

    @Test fun topMostBlockedPackageIsNamed() {
        assertEquals("com.facebook", target(app("com.other"), app("com.facebook"), app("com.youtube")))
        assertEquals("com.youtube", target(app("com.youtube"), app("com.facebook")))
    }

    @Test fun pipBlockedWindowOnTopNamesTheNextBlockedWindow() =
        assertEquals("com.facebook", target(AppWindow("com.youtube", isPictureInPicture = true), app("com.facebook")))

    // ---- Websites (SPEC 12.5) ----

    @Test fun browserOnBlockedHostGivesSite() =
        assertEquals(CoverTarget.Site("youtube.com", chrome), cover(browser("youtube.com")))

    @Test fun subdomainOfBlockedSiteGivesTheListedDomain() =
        assertEquals(CoverTarget.Site("youtube.com", chrome), cover(browser("m.youtube.com")))

    @Test fun browserOnUnblockedOrUnknownHostIsNotCovered() {
        assertNull(cover(browser("example.com")))
        assertNull(cover(browser("notyoutube.com")))
        assertNull(cover(browser(null)))
    }

    @Test fun siteIsNeverCoveredWhileIdle() = assertNull(cover(browser("youtube.com"), locked = false))

    @Test fun siteIsCoveredWithAnEmptyAppList() =
        assertEquals(CoverTarget.Site("youtube.com", chrome), cover(browser("youtube.com"), apps = emptySet()))

    @Test fun emptyWebsiteListNeverCoversASite() = assertNull(cover(browser("youtube.com"), domains = emptySet()))

    @Test fun bothListsEmptyNeverCovers() =
        assertNull(cover(app("com.youtube"), browser("youtube.com"), apps = emptySet(), domains = emptySet()))

    @Test fun blockedBrowserIsCoveredAsAnApp() =
        assertEquals(CoverTarget.App(chrome), cover(browser("youtube.com"), apps = blocked + chrome))

    @Test fun firstHitWinsAcrossBothKinds() {
        assertEquals(CoverTarget.App("com.youtube"), cover(app("com.youtube"), browser("youtube.com")))
        assertEquals(CoverTarget.Site("instagram.com", chrome), cover(browser("instagram.com"), app("com.youtube")))
    }

    @Test fun siteBelowAnUnblockedWindowStillCovers() =
        assertEquals(CoverTarget.Site("youtube.com", chrome), cover(app("com.other"), browser("youtube.com")))

    @Test fun pictureInPictureNonApplicationAndUnknownBrowserWindowsAreSkipped() {
        assertNull(cover(AppWindow(chrome, isPictureInPicture = true, host = "youtube.com")))
        assertNull(cover(AppWindow(chrome, isApplication = false, host = "youtube.com")))
        assertNull(cover(AppWindow(null, host = "youtube.com")))
    }

    @Test fun ownPackageWithAHostIsNeverCovered() = assertNull(cover(AppWindow(own, host = "youtube.com")))

    @Test fun targetKeyIsThePackageOrTheDomain() {
        assertEquals("com.youtube", CoverTarget.App("com.youtube").key)
        assertEquals("youtube.com", CoverTarget.Site("youtube.com", chrome).key)
    }

    @Test fun reshowForSameDomainWithinFiveSecondsDoesNotCount() {
        val site = CoverTarget.Site("youtube.com", chrome)
        assertTrue(decider.onShown(site.key, 0))
        decider.onHidden(site.key, 1_000)
        assertFalse(decider.onShown(site.key, 1_000 + 4_999))
    }

    @Test fun showForAnotherDomainWithinFiveSecondsCounts() {
        decider.onShown("youtube.com", 0)
        decider.onHidden("youtube.com", 1_000)
        assertTrue(decider.onShown("instagram.com", 1_500))
    }

    @Test fun siteAndAppOfTheSameServiceAreDifferentTargets() {
        decider.onShown("youtube.com", 0)
        decider.onHidden("youtube.com", 1_000)
        assertTrue("package and domain keys differ", decider.onShown("com.google.android.youtube", 1_500))
    }

    @Test fun reshowForSameDomainAfterFiveSecondsCounts() {
        decider.onShown("youtube.com", 0)
        decider.onHidden("youtube.com", 1_000)
        assertTrue(decider.onShown("youtube.com", 1_000 + BlockDecider.SAME_PACKAGE_GRACE_MS))
    }

    // ---- Attempts ----

    @Test fun firstShowCounts() = assertTrue(decider.onShown("com.youtube", 1_000))

    @Test fun reshowForSamePackageWithinFiveSecondsDoesNotCount() {
        assertTrue(decider.onShown("com.youtube", 0))
        decider.onHidden("com.youtube", 10_000)
        assertFalse(decider.onShown("com.youtube", 10_000 + 4_999))
    }

    @Test fun reshowForSamePackageAfterFiveSecondsCounts() {
        decider.onShown("com.youtube", 0)
        decider.onHidden("com.youtube", 10_000)
        assertTrue(decider.onShown("com.youtube", 10_000 + BlockDecider.SAME_PACKAGE_GRACE_MS))
    }

    @Test fun showForAnotherPackageWithinFiveSecondsCounts() {
        decider.onShown("com.youtube", 0)
        decider.onHidden("com.youtube", 10_000)
        assertTrue(decider.onShown("com.facebook", 10_500))
    }

    @Test fun graceAppliesOnlyToTheShowRightAfterTheHide() {
        decider.onShown("com.youtube", 0)
        decider.onHidden("com.youtube", 10_000)
        assertFalse(decider.onShown("com.youtube", 10_100))
        decider.onHidden("com.youtube", 10_200)
        assertFalse("each hide restarts the window", decider.onShown("com.youtube", 15_000))
        decider.onHidden("com.youtube", 30_000)
        assertTrue(decider.onShown("com.youtube", 36_000))
    }

    @Test fun graceIsMeasuredFromTheLastHideOfThatPackage() {
        decider.onShown("com.youtube", 0)
        decider.onHidden("com.youtube", 1_000)
        assertTrue(decider.onShown("com.facebook", 2_000))
        decider.onHidden("com.facebook", 3_000)
        assertTrue("last hide was another package", decider.onShown("com.youtube", 3_500))
    }

    @Test fun resetForgetsTheLastHide() {
        decider.onShown("com.youtube", 0)
        decider.onHidden("com.youtube", 1_000)
        decider.reset()
        assertTrue(decider.onShown("com.youtube", 1_500))
    }
}
