package com.focuscoin.app.blocker

import com.focuscoin.app.domain.ActiveBlock
import com.focuscoin.app.domain.AdultSiteMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SPEC 14.3: [BlockDecider.coverTarget] with the adult matcher. Names are made up. */
class BlockDeciderAdultTest {
    private val decider = BlockDecider()
    private val own = "com.focuscoin.app"
    private val chrome = "com.android.chrome"
    private val matcher = AdultSiteMatcher.from(listOf("adult.example", "both.example"))

    private fun block(id: Long, domains: Set<String> = emptySet(), adult: Boolean = false, apps: Set<String> = emptySet()) =
        ActiveBlock(id, "P$id", apps, domains, allowEmergency = true, startedAt = 1_000L * id, adult = adult)

    private fun chromeAt(host: String?) = AppWindow(chrome, host = host)

    @Test
    fun anAdultOnlyProfileCoversAListedHostAndItsSubdomains() {
        val night = block(2, adult = true)
        val cover = decider.coverTarget(listOf(night), own, listOf(chromeAt("m.adult.example")), matcher)!!
        assertEquals(CoverTarget.Site("adult.example", chrome), cover.target)
        assertEquals(listOf(2L), cover.profileIds)
        assertNull(decider.coverTarget(listOf(night), own, listOf(chromeAt("notadult.example")), matcher))
        assertNull(decider.coverTarget(listOf(night), own, listOf(chromeAt("example.com")), matcher))
    }

    @Test
    fun withTwoProfilesOnlyTheOneWithAdultSitesOnBlocksAnAdultHost() {
        val focus = block(1, domains = setOf("example.com"))
        val night = block(2, adult = true)
        val adult = decider.coverTarget(listOf(focus, night), own, listOf(chromeAt("adult.example")), matcher)!!
        assertEquals(listOf(2L), adult.profileIds)
        val listed = decider.coverTarget(listOf(focus, night), own, listOf(chromeAt("www.example.com")), matcher)!!
        assertEquals(CoverTarget.Site("example.com", chrome), listed.target)
        assertEquals(listOf(1L), listed.profileIds)
    }

    @Test
    fun aHostOnAWebsiteListAndOnTheAdultListShowsTheListDomainAndNamesBothProfiles() {
        val focus = block(1, domains = setOf("both.example"))
        val night = block(2, adult = true)
        val cover = decider.coverTarget(listOf(focus, night), own, listOf(chromeAt("m.both.example")), matcher)!!
        assertEquals(CoverTarget.Site("both.example", chrome), cover.target)
        assertEquals(listOf(1L, 2L), cover.profileIds)
        // The website list wins for the shown domain even when it is shorter than the adult match.
        val shorter = block(1, domains = setOf("example"))
        val c2 = decider.coverTarget(listOf(shorter, night), own, listOf(chromeAt("adult.example")), AdultSiteMatcher.from(listOf("adult.example")))
        assertEquals(CoverTarget.Site("example", chrome), c2!!.target)
        assertEquals(listOf(1L, 2L), c2.profileIds)
    }

    @Test
    fun withTheMatcherNullAdultSitesAreNotMatched() {
        val night = block(2, adult = true)
        assertNull(decider.coverTarget(listOf(night), own, listOf(chromeAt("adult.example")), null))
        // A website list still works without the matcher.
        val both = listOf(block(1, domains = setOf("example.com")), night)
        assertEquals(listOf(1L), decider.coverTarget(both, own, listOf(chromeAt("example.com")), null)!!.profileIds)
    }

    @Test
    fun theMatcherIsIgnoredWhenNoLockedProfileHasAdultSitesOn() {
        val focus = block(1, domains = setOf("example.com"))
        assertNull(decider.coverTarget(listOf(focus), own, listOf(chromeAt("adult.example")), matcher))
    }

    @Test
    fun aBlockedAppStillWinsAndAnAppWindowWithoutAHostIsNotCovered() {
        val night = block(2, adult = true, apps = setOf("com.example.video"))
        val app = decider.coverTarget(listOf(night), own, listOf(AppWindow("com.example.video"), chromeAt("adult.example")), matcher)!!
        assertEquals(CoverTarget.App("com.example.video"), app.target)
        assertNull(decider.coverTarget(listOf(night), own, listOf(chromeAt(null)), matcher))
    }
}
