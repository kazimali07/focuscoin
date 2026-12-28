package com.focuscoin.app.data

import com.focuscoin.app.domain.ActiveBlock
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.WriteResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC 13.2 R1, R6, R7, R8, R14 and R15 with two profiles, through the real repositories. */
class ProfileRulesTest {
    private val world = TestWorld()
    private val focus = world.focus

    private suspend fun night(allowEmergency: Boolean = true) = world.addProfile("Night", "04AABBCCDDEEFF", allowEmergency)

    // ---- R1 ----

    @Test
    fun r1_twoProfilesCanBeLockedAtOnceWithOneOpenSessionEach() = runTest {
        val night = night()
        assertNotNull(world.sessions.start(focus, null))
        assertNotNull(world.sessions.start(night, null))
        assertEquals(listOf(focus, night), world.sessions.activeSessions.value.map { it.profileId })
        assertEquals(2, world.sessionDao.all().count { it.endedAt == null })
        assertTrue(world.sessions.isLocked(focus) && world.sessions.isLocked(night))
    }

    @Test
    fun r1_aSecondSessionForTheSameProfileIsRefusedWhileTheOtherProfileCanStillStart() = runTest {
        val night = night()
        assertNotNull(world.sessions.start(focus, null))
        assertNull(world.sessions.start(focus, null))
        assertNotNull(world.sessions.start(night, null))
        assertEquals(1, world.sessionDao.all().count { it.profileId == focus })
    }

    @Test
    fun r1_endingOneProfileLeavesTheOtherLocked() = runTest {
        val night = night()
        world.sessions.start(focus, null)
        world.sessions.start(night, null)
        assertNotNull(world.sessions.end(focus, EndReason.COIN, null))
        assertFalse(world.sessions.isLocked(focus))
        assertTrue(world.sessions.isLocked(night))
        assertTrue(world.sessions.anyLocked)
    }

    @Test
    fun r1_sessionCopiesTheProfileName() = runTest {
        val night = night()
        assertEquals("Night", world.sessions.start(night, null)!!.profileName)
        assertEquals("Focus", world.sessions.start(focus, null)!!.profileName)
    }

    // ---- R6 coins ----

    @Test
    fun r6_coinCanBeAddedToAnIdleProfileWhileAnotherProfileIsLocked() = runTest {
        val night = night()
        world.sessions.start(focus, null)
        val added = world.coins.add("04CC", "Spare", false, night)
        assertEquals(WriteResult.OK, added.result)
        assertEquals(night, added.coin!!.profileId)
    }

    @Test
    fun r6_coinCannotBeAddedToALockedProfileEvenWhenAnotherIsIdle() = runTest {
        val night = night()
        world.sessions.start(night, null)
        assertEquals(WriteResult.SESSION_ACTIVE, world.coins.add("04CC", "Spare", false, night).result)
        assertEquals(WriteResult.OK, world.coins.add("04DD", "Desk", false, focus).result)
    }

    @Test
    fun r6_coinOfALockedProfileCannotBeDeletedButACoinOfAnIdleProfileCan() = runTest {
        val night = night()
        val desk = world.coins.add("04CC", "Desk", false, focus).coin!!
        val nightCoin = world.coins.findByUid("04AABBCCDDEEFF")!!
        world.sessions.start(night, null)
        assertEquals(WriteResult.SESSION_ACTIVE, world.coins.delete(nightCoin.id))
        assertEquals(WriteResult.OK, world.coins.delete(desk.id))
        assertNotNull(world.coins.findByUid("04AABBCCDDEEFF"))
        assertNull(world.coins.findByUid("04CC"))
    }

    @Test
    fun r6_coinOfALockedProfileCanBeRenamed() = runTest {
        val night = night()
        world.sessions.start(night, null)
        val coin = world.coins.findByUid("04AABBCCDDEEFF")!!
        assertEquals(WriteResult.OK, world.coins.rename(coin.id, "Bedside"))
        assertEquals("Bedside", world.coins.findByUid("04AABBCCDDEEFF")!!.name)
    }

    @Test
    fun r6_coinForAMissingProfileIsRefused() = runTest {
        assertEquals(WriteResult.NOT_FOUND, world.coins.add("04CC", "Spare", false, 99).result)
        assertTrue(world.coinDao.all().isEmpty())
    }

    @Test
    fun r6_aNewProfileWithItsCoinCanBeCreatedWhileAnotherProfileIsLocked() = runTest {
        world.sessions.start(focus, null)
        val result = world.coins.addToNewProfile("04CC", "Night coin", true, "  Night  ")
        assertEquals(WriteResult.OK, result.result)
        val profile = world.profiles.find(result.coin!!.profileId)!!
        assertEquals("Night", profile.name)
        assertTrue(profile.allowEmergency)
        assertEquals(listOf("Focus", "Night"), world.profiles.profiles.value.map { it.name })
        assertTrue(result.coin!!.launchRecordWritten)
    }

    // ---- R6 apps and R14 sites ----

    @Test
    fun r6_appsOfALockedProfileCanBeAddedButNotRemovedWhileTheIdleProfileStaysEditable() = runTest {
        val night = night()
        world.apps.add(focus, "com.a")
        world.apps.add(night, "com.b")
        world.sessions.start(focus, null)
        assertEquals(WriteResult.OK, world.apps.add(focus, "com.c"))
        assertEquals(WriteResult.SESSION_ACTIVE, world.apps.remove(focus, "com.a"))
        assertEquals(WriteResult.OK, world.apps.remove(night, "com.b"))
        assertEquals(setOf("com.a", "com.c"), world.apps.packagesOf(focus))
        assertEquals(emptySet<String>(), world.apps.packagesOf(night))
        assertEquals(setOf("com.a", "com.c"), world.apps.blockedPackages.value)
    }

    @Test
    fun r14_sitesOfALockedProfileCanBeAddedButNotRemovedWhileTheIdleProfileStaysEditable() = runTest {
        val night = night()
        world.sites.add(focus, "youtube.com")
        world.sites.add(night, "example.com")
        world.sessions.start(night, null)
        assertEquals(AddSiteResult.Added("example.org"), world.sites.add(night, "example.org"))
        assertEquals(WriteResult.SESSION_ACTIVE, world.sites.remove(night, "example.com"))
        assertEquals(WriteResult.OK, world.sites.remove(focus, "youtube.com"))
        assertEquals(setOf("example.com", "example.org"), world.sites.domainsOf(night))
        assertEquals(emptySet<String>(), world.sites.domainsOf(focus))
    }

    @Test
    fun theSameAppAndSiteCanBeOnTwoProfilesAndAreRemovedPerProfile() = runTest {
        val night = night()
        assertEquals(WriteResult.OK, world.apps.add(focus, "com.a"))
        assertEquals(WriteResult.OK, world.apps.add(night, "com.a"))
        assertEquals(WriteResult.DUPLICATE, world.apps.add(night, "com.a"))
        assertEquals(AddSiteResult.Added("youtube.com"), world.sites.add(focus, "youtube.com"))
        assertEquals(AddSiteResult.Added("youtube.com"), world.sites.add(night, "www.youtube.com"))
        assertEquals(WriteResult.OK, world.apps.remove(focus, "com.a"))
        assertEquals(setOf("com.a"), world.apps.packagesOf(night))
        assertEquals(setOf("com.a"), world.apps.blockedPackages.value)
    }

    @Test
    fun listsForAMissingProfileAreRefused() = runTest {
        assertEquals(WriteResult.NOT_FOUND, world.apps.add(42, "com.a"))
        assertEquals(AddSiteResult.NoProfile, world.sites.add(42, "youtube.com"))
    }

    // ---- R6 emergency switch ----

    @Test
    fun r6_emergencySwitchCannotBeTurnedOnWhileThatProfileIsLockedButCanBeTurnedOff() = runTest {
        val night = night(allowEmergency = false)
        world.sessions.start(night, null)
        world.sessions.start(focus, null)
        assertEquals(WriteResult.SESSION_ACTIVE, world.profiles.setAllowEmergency(night, true))
        assertFalse(world.profiles.find(night)!!.allowEmergency)
        assertEquals(WriteResult.OK, world.profiles.setAllowEmergency(focus, false))
        assertFalse(world.profiles.find(focus)!!.allowEmergency)
    }

    @Test
    fun r6_emergencySwitchCanBeTurnedOnWhenThatProfileIsIdleWhileAnotherIsLocked() = runTest {
        val night = night(allowEmergency = false)
        world.sessions.start(focus, null)
        assertEquals(WriteResult.OK, world.profiles.setAllowEmergency(night, true))
        assertTrue(world.profiles.find(night)!!.allowEmergency)
        assertEquals(WriteResult.NOT_FOUND, world.profiles.setAllowEmergency(42, true))
    }

    // ---- R15 ----

    @Test
    fun r15_theOnlyProfileCannotBeDeleted() = runTest {
        assertEquals(WriteResult.ONLY_PROFILE, world.profiles.delete(focus))
        assertEquals(1, world.profiles.profiles.value.size)
    }

    @Test
    fun r15_aLockedProfileCannotBeDeleted() = runTest {
        val night = night()
        world.sessions.start(night, null)
        assertEquals(WriteResult.SESSION_ACTIVE, world.profiles.delete(night))
        assertNotNull(world.profiles.find(night))
        assertEquals(WriteResult.NOT_FOUND, world.profiles.delete(42))
    }

    @Test
    fun r15_deleteRemovesCoinsAppsAndSitesButKeepsFinishedSessions() = runTest {
        val night = night()
        world.coins.add("04CC", "Second night coin", false, night)
        world.apps.add(night, "com.night")
        world.apps.add(focus, "com.focus")
        world.sites.add(night, "example.com")
        world.sessions.start(night, null)
        world.clock.advance(60_000)
        world.sessions.end(night, EndReason.COIN, null)

        assertEquals(WriteResult.OK, world.profiles.delete(night))
        assertNull(world.profiles.find(night))
        assertTrue(world.coinDao.all().none { it.profileId == night })
        assertTrue(world.appDao.getAll().none { it.profileId == night })
        assertTrue(world.siteDao.getAll().none { it.profileId == night })
        assertEquals(setOf("com.focus"), world.apps.blockedPackages.value)
        assertTrue(world.sites.blockedDomains.value.isEmpty())
        val kept = world.sessionDao.all().single()
        assertEquals(night, kept.profileId)
        assertEquals("Night", kept.profileName)
        // The deleted profile's coin is now unknown, and its UID can be registered again.
        assertNull(world.coins.findByUid("04AABBCCDDEEFF"))
        assertEquals(WriteResult.OK, world.coins.add("04AABBCCDDEEFF", "Again", false, focus).result)
    }

    @Test
    fun r15_profileNamesAreTrimmedAtMostTwentyCharactersAndUniqueIgnoringCase() = runTest {
        night()
        assertEquals(WriteResult.INVALID_PROFILE_NAME, world.coins.addToNewProfile("04C1", "Coin", false, "   ").result)
        assertEquals(WriteResult.INVALID_PROFILE_NAME, world.coins.addToNewProfile("04C2", "Coin", false, "x".repeat(21)).result)
        assertEquals(WriteResult.DUPLICATE_PROFILE_NAME, world.coins.addToNewProfile("04C3", "Coin", false, " NIGHT ").result)
        assertEquals(WriteResult.DUPLICATE_PROFILE_NAME, world.coins.addToNewProfile("04C4", "Coin", false, "focus").result)
        assertEquals(2, world.profiles.profiles.value.size)
        assertTrue("no coin without a profile", world.coinDao.all().none { it.uidHex.startsWith("04C") })
        assertEquals(WriteResult.OK, world.coins.addToNewProfile("04C5", "Coin", false, "x".repeat(20)).result)
    }

    @Test
    fun r15_addToNewProfileWithAnAlreadyRegisteredCoinCreatesNoProfile() = runTest {
        world.coins.add("04CC", "Desk", false, focus)
        val result = world.coins.addToNewProfile("04:cc", "Desk again", false, "Night")
        assertEquals(WriteResult.DUPLICATE, result.result)
        assertEquals("Desk", result.coin!!.name)
        assertEquals(listOf("Focus"), world.profiles.profiles.value.map { it.name })
        assertEquals(WriteResult.INVALID_NAME, world.coins.addToNewProfile("04DD", " ", false, "Night").result)
        assertEquals(1, world.profiles.profiles.value.size)
    }

    @Test
    fun r15_renameIsAllowedWhileLockedChecksNamesAndRewritesThatProfilesSessions() = runTest {
        val night = night()
        world.sessions.start(focus, null)
        world.sessions.end(focus, EndReason.COIN, null)
        world.sessions.start(night, null)
        assertEquals(WriteResult.DUPLICATE_PROFILE_NAME, world.profiles.rename(night, "FOCUS"))
        assertEquals(WriteResult.INVALID_PROFILE_NAME, world.profiles.rename(night, ""))
        assertEquals(WriteResult.OK, world.profiles.rename(night, " Bedtime "))
        assertEquals(WriteResult.OK, world.profiles.rename(night, "bedtime"))
        assertEquals("bedtime", world.profiles.find(night)!!.name)
        assertEquals("bedtime", world.sessions.activeFor(night)!!.profileName)
        assertEquals(setOf("Focus", "bedtime"), world.sessionDao.all().map { it.profileName }.toSet())
        assertEquals("bedtime", world.tracker.activeBlocks.value.single().profileName)
        assertEquals(WriteResult.NOT_FOUND, world.profiles.rename(42, "Work"))
    }

    // ---- R8 ----

    @Test
    fun r8_emergencyUnlockEndsExactlyOneProfileAndUsesOneAllowance() = runTest {
        val night = night()
        world.sessions.start(focus, null)
        world.sessions.start(night, null)
        assertTrue(world.sessions.emergencyUnlock(focus))
        assertFalse(world.sessions.isLocked(focus))
        assertTrue(world.sessions.isLocked(night))
        val status = world.sessions.emergencyStatus.first()
        assertEquals(1, status.used)
        assertEquals(2, status.left)
        assertEquals(EndReason.EMERGENCY, world.sessionDao.all().single { it.profileId == focus }.endReason)
    }

    @Test
    fun r8_emergencyUnlockIsRefusedForAProfileWithTheSwitchOffOrNotLocked() = runTest {
        val night = night(allowEmergency = false)
        world.sessions.start(night, null)
        assertFalse(world.sessions.emergencyUnlock(night))
        assertTrue(world.sessions.isLocked(night))
        assertFalse("focus is idle", world.sessions.emergencyUnlock(focus))
        assertEquals(0, world.sessions.emergencyStatus.first().used)
    }

    @Test
    fun r8_allowanceIsSharedByAllProfiles() = runTest {
        val night = night()
        repeat(3) { i ->
            val profile = if (i % 2 == 0) focus else night
            world.sessions.start(profile, null)
            assertTrue(world.sessions.emergencyUnlock(profile))
            world.clock.advance(60_000)
        }
        world.sessions.start(night, null)
        assertFalse(world.sessions.emergencyUnlock(night))
        assertTrue(world.sessions.isLocked(night))
    }

    // ---- R7 attempts ----

    @Test
    fun r7_aBlockedAttemptCountsOnTheSessionOfEveryBlockingProfileOnly() = runTest {
        val night = night()
        val third = world.addProfile("Work", "04EE")
        world.sessions.start(focus, null)
        world.sessions.start(night, null)
        world.sessions.start(third, null)
        world.sessions.recordBlockedAttempt(listOf(focus, night))
        world.sessions.recordBlockedAttempt(listOf(night))
        assertEquals(1, world.sessions.activeFor(focus)!!.blockedAttempts)
        assertEquals(2, world.sessions.activeFor(night)!!.blockedAttempts)
        assertEquals(0, world.sessions.activeFor(third)!!.blockedAttempts)
        assertEquals(mapOf(focus to 1, night to 2, third to 0), world.sessionDao.all().associate { it.profileId to it.blockedAttempts })
    }

    // ---- activeBlocks (SPEC 13.4) ----

    @Test
    fun activeBlocksHoldOnePerLockedProfileInProfileOrderAndUpdateAtOnce() = runTest {
        val night = night(allowEmergency = false)
        world.apps.add(focus, "com.a")
        world.sites.add(night, "example.com")
        assertTrue(world.tracker.activeBlocks.value.isEmpty())

        world.clock.advance(1_000)
        world.sessions.start(night, null)
        val nightStart = world.clock.now()
        world.clock.advance(1_000)
        world.sessions.start(focus, null)
        assertEquals(
            listOf(
                ActiveBlock(focus, "Focus", setOf("com.a"), emptySet(), allowEmergency = true, startedAt = world.clock.now()),
                ActiveBlock(night, "Night", emptySet(), setOf("example.com"), allowEmergency = false, startedAt = nightStart),
            ),
            world.tracker.activeBlocks.value,
        )

        world.apps.add(night, "com.b")
        assertEquals(setOf("com.b"), world.tracker.activeBlocks.value.last().apps)
        world.profiles.setAllowEmergency(focus, false)
        assertFalse(world.tracker.activeBlocks.value.first().allowEmergency)
        world.sessions.end(focus, EndReason.COIN, null)
        assertEquals(listOf(night), world.tracker.activeBlocks.value.map { it.profileId })
    }

    @Test
    fun activeBlocksAreCompleteRightAfterLoad() = runTest {
        val night = night()
        world.apps.add(night, "com.b")
        world.sessions.start(night, null)
        // A second set of repositories over the same rows, as after a cold start.
        val changes = StateChanges()
        val sessions = SessionRepository(world.sessionDao, world.profileDao, world.clock, changes)
        val apps = BlockedAppRepository(world.appDao, world.profileDao, sessions, world.clock, changes)
        val sites = BlockedSiteRepository(world.siteDao, world.profileDao, sessions, world.clock, changes)
        val profiles = ProfileRepository(world.profileDao, world.coinDao, world.sessionDao, sessions, apps, sites, DirectTransactor, world.clock, changes)
        val tracker = ActiveBlockTracker(profiles, sessions, apps, sites, changes)
        profiles.load(); sessions.load(); apps.load(); sites.load()
        assertEquals(listOf(ActiveBlock(night, "Night", setOf("com.b"), emptySet(), true, world.clock.now())), tracker.activeBlocks.value)
    }
}
