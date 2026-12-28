package com.focuscoin.app.data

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

class RepositoryGuardsTest {
    private val world = TestWorld()

    private suspend fun lock() {
        world.sessions.start(world.focus, null)
    }

    @Test
    fun r1_onlyOneSessionAtATime() = runTest {
        assertNotNull(world.sessions.start(world.focus, null))
        assertNull(world.sessions.start(world.focus, null))
        assertEquals(1, world.sessionDao.all().size)
    }

    @Test
    fun r6_coinCanBeAddedAndDeletedWhenIdle() = runTest {
        val added = world.coins.add("04AA", "Coin 1", false, world.focus)
        assertEquals(WriteResult.OK, added.result)
        assertEquals(WriteResult.OK, world.coins.delete(added.coin!!.id))
        assertTrue(world.coins.coins.first().isEmpty())
    }

    @Test
    fun r6_coinCannotBeAddedWhileLocked() = runTest {
        lock()
        assertEquals(WriteResult.SESSION_ACTIVE, world.coins.add("04AA", "Coin 1", false, world.focus).result)
        assertTrue(world.coins.coins.first().isEmpty())
    }

    @Test
    fun r6_coinCannotBeDeletedWhileLocked() = runTest {
        val id = world.coins.add("04AA", "Coin 1", false, world.focus).coin!!.id
        lock()
        assertEquals(WriteResult.SESSION_ACTIVE, world.coins.delete(id))
        assertEquals(1, world.coins.coins.first().size)
    }

    @Test
    fun r6_coinCanBeRenamedWhileLocked() = runTest {
        val id = world.coins.add("04AA", "Coin 1", false, world.focus).coin!!.id
        lock()
        assertEquals(WriteResult.OK, world.coins.rename(id, "  Desk  "))
        assertEquals("Desk", world.coins.findByUid("04AA")!!.name)
    }

    @Test
    fun r6_appCanBeAddedButNotRemovedWhileLocked() = runTest {
        world.apps.add(world.focus, "com.a")
        lock()
        assertEquals(WriteResult.OK, world.apps.add(world.focus, "com.b"))
        assertEquals(WriteResult.SESSION_ACTIVE, world.apps.remove(world.focus, "com.a"))
        assertEquals(setOf("com.a", "com.b"), world.apps.blockedPackages.value)
    }

    @Test
    fun r6_appCanBeRemovedWhenIdle() = runTest {
        world.apps.add(world.focus, "com.a")
        assertEquals(WriteResult.OK, world.apps.remove(world.focus, "com.a"))
        assertTrue(world.apps.blockedPackages.value.isEmpty())
    }

    @Test
    fun r14_siteCanBeAddedButNotRemovedWhileLocked() = runTest {
        world.sites.add(world.focus, "youtube.com")
        lock()
        assertEquals(AddSiteResult.Added("reddit.com"), world.sites.add(world.focus, "https://www.reddit.com/r/all"))
        assertEquals(WriteResult.SESSION_ACTIVE, world.sites.remove(world.focus, "youtube.com"))
        assertEquals(setOf("youtube.com", "reddit.com"), world.sites.blockedDomains.value)
        assertEquals(listOf("reddit.com", "youtube.com"), world.sites.sites.first().map { it.domain })
    }

    @Test
    fun r14_siteCanBeRemovedWhenIdleAndAfterUnlock() = runTest {
        world.sites.add(world.focus, "youtube.com")
        world.sites.add(world.focus, "reddit.com")
        assertEquals(WriteResult.OK, world.sites.remove(world.focus, "youtube.com"))
        lock()
        world.sessions.end(world.focus, EndReason.COIN, null)
        assertEquals(WriteResult.OK, world.sites.remove(world.focus, "reddit.com"))
        assertTrue(world.sites.blockedDomains.value.isEmpty())
        assertTrue(world.siteDao.getAll().isEmpty())
    }

    @Test
    fun siteAddNormalizesAndRejectsInvalidAndDuplicateInput() = runTest {
        assertEquals(AddSiteResult.Added("youtube.com"), world.sites.add(world.focus, "  YouTube.com/watch "))
        assertEquals(AddSiteResult.Duplicate("youtube.com"), world.sites.add(world.focus, "www.youtube.com"))
        assertEquals(AddSiteResult.Invalid, world.sites.add(world.focus, "not a site"))
        assertEquals(AddSiteResult.Invalid, world.sites.add(world.focus, ""))
        assertEquals(listOf("youtube.com"), world.siteDao.getAll().map { it.domain })
        assertEquals(world.clock.nowMs, world.siteDao.getAll().single().addedAt)
    }

    @Test
    fun siteRemoveOfUnknownDomainIsNotFound() = runTest {
        assertEquals(WriteResult.NOT_FOUND, world.sites.remove(world.focus, "youtube.com"))
    }

    @Test
    fun siteListLoadsFromTheDatabase() = runTest {
        world.siteDao.insert(BlockedSite(world.focus, "youtube.com", 1L))
        world.siteDao.insert(BlockedSite(world.focus, "instagram.com", 1L))
        world.sites.load()
        assertEquals(setOf("youtube.com", "instagram.com"), world.sites.blockedDomains.value)
    }

    @Test
    fun r6_guardsLiftAfterUnlock() = runTest {
        lock()
        world.sessions.end(world.focus, EndReason.COIN, null)
        assertEquals(WriteResult.OK, world.coins.add("04AA", "Coin 1", false, world.focus).result)
    }

    @Test
    fun r11_uidIsStoredNormalisedAndDuplicatesAreRejected() = runTest {
        val first = world.coins.add("04:a1:b2", "Coin 1", false, world.focus)
        assertEquals("04A1B2", first.coin!!.uidHex)
        val second = world.coins.add("04A1B2", "Coin 2", false, world.focus)
        assertEquals(WriteResult.DUPLICATE, second.result)
        assertEquals("Coin 1", second.coin!!.name)
    }

    @Test
    fun coinNameMustBeNonBlankAndAtMost24Characters() = runTest {
        assertEquals(WriteResult.INVALID_NAME, world.coins.add("04AA", "   ", false, world.focus).result)
        assertEquals(WriteResult.INVALID_NAME, world.coins.add("04AA", "x".repeat(25), false, world.focus).result)
        assertEquals(WriteResult.OK, world.coins.add("04AA", "x".repeat(24), false, world.focus).result)
    }

    @Test
    fun blockedAttemptsAreCountedOnTheActiveSession() = runTest {
        lock()
        world.sessions.recordBlockedAttempt(listOf(world.focus))
        world.sessions.recordBlockedAttempt(listOf(world.focus))
        assertEquals(2, world.sessions.activeFor(world.focus)!!.blockedAttempts)
        assertEquals(2, world.sessionDao.all().single().blockedAttempts)
    }

    @Test
    fun r8_emergencyUnlockEndsSessionAndIsLimitedToThreePerMonth() = runTest {
        repeat(3) {
            lock()
            assertTrue(world.sessions.emergencyUnlock(world.focus))
            assertNull(world.sessions.activeFor(world.focus))
            world.clock.advance(60_000)
        }
        lock()
        assertFalse(world.sessions.emergencyUnlock(world.focus))
        assertNotNull(world.sessions.activeFor(world.focus))
        assertEquals(0, world.sessions.emergencyStatus.first().left)
    }
}
