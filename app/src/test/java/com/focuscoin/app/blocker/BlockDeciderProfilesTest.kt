package com.focuscoin.app.blocker

import com.focuscoin.app.domain.ActiveBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC 13.4 `coverTarget` with two active blocks (R7, R13 per profile). */
class BlockDeciderProfilesTest {
    private val decider = BlockDecider()
    private val own = "com.focuscoin.app"
    private val chrome = "com.android.chrome"

    private val focus = ActiveBlock(1, "Focus", setOf("com.youtube", "com.shared"), setOf("youtube.com"), allowEmergency = true, startedAt = 5_000)
    private val night = ActiveBlock(2, "Night", setOf("com.shared", "com.reddit"), setOf("example.com", "m.youtube.com"), allowEmergency = false, startedAt = 2_000)
    private val both = listOf(focus, night)

    private fun app(pkg: String) = AppWindow(pkg)
    private fun browser(host: String) = AppWindow(chrome, host = host)
    private fun cover(vararg windows: AppWindow, active: List<ActiveBlock> = both) = decider.coverTarget(active, own, windows.toList())

    @Test
    fun theUnionOfAppsIsBlockedAndEachAppNamesItsOwnProfile() {
        assertEquals(Cover(CoverTarget.App("com.youtube"), listOf(focus)), cover(app("com.youtube")))
        assertEquals(Cover(CoverTarget.App("com.reddit"), listOf(night)), cover(app("com.reddit")))
        assertNull(cover(app("com.other")))
    }

    @Test
    fun theUnionOfDomainsIsBlockedAndEachSiteNamesItsOwnProfile() {
        assertEquals(Cover(CoverTarget.Site("example.com", chrome), listOf(night)), cover(browser("www.example.com")))
        assertEquals(Cover(CoverTarget.Site("youtube.com", chrome), listOf(focus)), cover(browser("youtube.com")))
    }

    @Test
    fun anAppBlockedByBothProfilesNamesBothInProfileOrder() {
        val result = cover(app("com.shared"))!!
        assertEquals(CoverTarget.App("com.shared"), result.target)
        assertEquals(listOf(1L, 2L), result.profileIds)
        assertEquals(listOf("Focus", "Night"), result.profileNames)
    }

    @Test
    fun aHostMatchedByBothProfilesNamesBothAndTheLongestDomain() {
        // Focus lists youtube.com, Night lists m.youtube.com: both match m.youtube.com.
        val result = cover(browser("m.youtube.com"))!!
        assertEquals(CoverTarget.Site("m.youtube.com", chrome), result.target)
        assertEquals(listOf(focus, night), result.profiles)
        // music.youtube.com only matches Focus's entry.
        assertEquals(listOf(focus), cover(browser("music.youtube.com"))!!.profiles)
    }

    @Test
    fun onlyLockedProfilesBlock() {
        assertNull(cover(app("com.reddit"), active = listOf(focus)))
        assertNull(cover(browser("example.com"), active = listOf(focus)))
        assertEquals(listOf(night), cover(app("com.shared"), active = listOf(night))!!.profiles)
        assertNull(cover(app("com.youtube"), active = emptyList()))
    }

    @Test
    fun activeProfilesWithEmptyListsNeverCover() {
        val empty = listOf(focus.copy(apps = emptySet(), domains = emptySet()), night.copy(apps = emptySet(), domains = emptySet()))
        assertNull(cover(app("com.youtube"), browser("example.com"), active = empty))
    }

    @Test
    fun theTopMostHitWinsAcrossProfilesAndKinds() {
        assertEquals(CoverTarget.App("com.reddit"), cover(app("com.other"), app("com.reddit"), app("com.youtube"))!!.target)
        assertEquals(CoverTarget.Site("example.com", chrome), cover(browser("example.com"), app("com.youtube"))!!.target)
        assertNull(cover(app(own)))
    }

    @Test
    fun coverCarriesTheEarliestStartAndTheEmergencyCandidates() {
        val shared = cover(app("com.shared"))!!
        assertEquals("earliest startedAt among blocking profiles", 2_000L, shared.startedAt)
        assertTrue("one blocking profile allows it", shared.emergencyOffered)
        assertEquals(listOf(1L, 2L), shared.emergencyCandidates)

        val nightOnly = cover(app("com.reddit"))!!
        assertEquals(2_000L, nightOnly.startedAt)
        assertFalse("its only blocking profile has the switch off", nightOnly.emergencyOffered)
        assertEquals(listOf(2L), nightOnly.emergencyCandidates)

        assertEquals(5_000L, cover(app("com.youtube"))!!.startedAt)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aCoverIsNeverEmpty() {
        Cover(CoverTarget.App("com.youtube"), emptyList())
    }
}
