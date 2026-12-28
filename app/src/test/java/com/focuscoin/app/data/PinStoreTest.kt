package com.focuscoin.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** SPEC 14.5 P1, P4 and 14.9: the PIN store over a real DataStore file. */
class PinStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val clock = FakeClock()
    private lateinit var file: File
    private var scope = newScope()
    private lateinit var store: DataStore<Preferences>

    private fun newScope() = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private fun openStore(): DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) { file }

    private fun pinStore(s: DataStore<Preferences> = store) = PinStore(s, clock, iterations = 1_000)

    @Before
    fun setUp() {
        file = File(folder.root, "focuscoin_prefs.preferences_pb")
        store = openStore()
    }

    @After
    fun tearDown() = runBlocking { scope.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin() }

    /** Simulates the app being killed: the old DataStore is gone and a new one reads the same file. */
    private fun reopen(): PinStore = runBlocking {
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin()
        scope = newScope()
        store = openStore()
        pinStore()
    }

    @Test
    fun offByDefault() = runBlocking {
        val pins = pinStore()
        assertFalse(pins.isSet.value)
        assertEquals(PinStore.Result.Wrong, pins.verify("1234"))
        assertEquals("nothing counted without a PIN", 0, pins.wrongCount())
    }

    @Test
    fun setThenVerify() = runBlocking {
        val pins = pinStore()
        assertTrue(pins.set("1234"))
        assertTrue("isSet is current when set returns", pins.isSet.value)
        assertEquals(PinStore.Result.Ok, pins.verify("1234"))
        assertEquals(PinStore.Result.Wrong, pins.verify("4321"))
        assertEquals(PinStore.Result.Wrong, pins.verify("12345"))
        assertTrue("a new instance reads the PIN back", reopen().isSet.value)
        assertEquals(PinStore.Result.Ok, pinStore().verify("1234"))
    }

    @Test
    fun setRefusesBadPinsAndASecondPin() = runBlocking {
        val pins = pinStore()
        assertFalse(pins.set("123"))
        assertFalse(pins.set("12a4"))
        assertFalse(pins.isSet.value)
        assertTrue(pins.set("0000"))
        assertFalse("set never overwrites", pins.set("1111"))
        assertEquals(PinStore.Result.Ok, pins.verify("0000"))
    }

    @Test
    fun theWrongCountSurvivesANewInstance() = runBlocking {
        val pins = pinStore()
        pins.set("1234")
        repeat(3) { assertEquals(PinStore.Result.Wrong, pins.verify("0000")) }
        val again = reopen()
        assertEquals(3, again.wrongCount())
        assertEquals(PinStore.Result.Wrong, again.verify("0000"))
        val wait = again.verify("0000")
        assertTrue("the fifth in a row waits, counting the ones before the restart", wait is PinStore.Result.Wait)
    }

    @Test
    fun theWaitStartsOnTheFifthWrongEntryAndBlocksEvenTheRightPin() = runBlocking {
        val pins = pinStore()
        pins.set("1234")
        repeat(4) { assertEquals(PinStore.Result.Wrong, pins.verify("0000")) }
        assertNull(pins.waitingUntil())
        val wait = pins.verify("0000")
        assertEquals(PinStore.Result.Wait(clock.nowMs + PinStore.WAIT_MS), wait)
        assertEquals(clock.nowMs + PinStore.WAIT_MS, pins.waitingUntil())
        clock.nowMs += 10_000
        assertEquals("nothing is checked during the wait", wait, pins.verify("1234"))
        assertEquals(5, pins.wrongCount())
        assertEquals("the wait survives a restart", clock.nowMs + 20_000, reopen().waitingUntil())
    }

    @Test
    fun theWaitEndsByTheClockAndEachLaterWrongEntryWaitsAgain() = runBlocking {
        val pins = pinStore()
        pins.set("1234")
        repeat(4) { pins.verify("0000") }
        pins.verify("0000")
        clock.nowMs += PinStore.WAIT_MS
        assertNull(pins.waitingUntil())
        val again = pins.verify("9999")
        assertEquals(PinStore.Result.Wait(clock.nowMs + PinStore.WAIT_MS), again)
        clock.nowMs += PinStore.WAIT_MS + 1
        assertEquals(PinStore.Result.Ok, pins.verify("1234"))
    }

    /** A wrong entry made during the wait neither shortens, lengthens nor counts: count and end time stay. */
    @Test
    fun aWrongEntryDuringTheWaitChangesNothing() = runBlocking {
        val pins = pinStore()
        pins.set("1234")
        repeat(5) { pins.verify("0000") }
        val end = pins.waitingUntil()!!
        clock.nowMs += 5_000
        repeat(3) { assertEquals(PinStore.Result.Wait(end), pins.verify("9999")) }
        assertEquals(5, pins.wrongCount())
        assertEquals(end, pins.waitingUntil())
        assertEquals(end, pins.waitUntil.value)
        assertEquals("and after a restart", end, reopen().waitingUntil())
        clock.nowMs = end
        assertEquals(PinStore.Result.Ok, pinStore().verify("1234"))
    }

    @Test
    fun theRightPinClearsTheCount() = runBlocking {
        val pins = pinStore()
        pins.set("1234")
        repeat(4) { pins.verify("0000") }
        assertEquals(PinStore.Result.Ok, pins.verify("1234"))
        assertEquals(0, pins.wrongCount())
        repeat(4) { assertEquals(PinStore.Result.Wrong, pins.verify("0000")) }
    }

    @Test
    fun aClockSetBackwardsCannotStretchTheWait() = runBlocking {
        val pins = pinStore()
        pins.set("1234")
        repeat(5) { pins.verify("0000") }
        clock.nowMs -= 3_600_000
        assertNull(pins.waitingUntil())
        assertEquals(PinStore.Result.Ok, pins.verify("1234"))
    }

    @Test
    fun replaceSwapsThePinAndClearsTheCountAndWait() = runBlocking {
        val pins = pinStore()
        pins.set("1234")
        repeat(5) { pins.verify("0000") }
        assertTrue(pins.waitingUntil() != null)
        assertTrue(pins.replace("5678"))
        assertNull(pins.waitingUntil())
        assertEquals(0, pins.wrongCount())
        assertEquals(PinStore.Result.Wrong, pins.verify("1234"))
        assertEquals(PinStore.Result.Ok, pins.verify("5678"))
        assertFalse(pins.replace("56"))
        assertEquals(PinStore.Result.Ok, pins.verify("5678"))
    }

    @Test
    fun clearRemovesThePin() = runBlocking {
        val pins = pinStore()
        pins.set("1234")
        repeat(2) { pins.verify("0000") }
        pins.clear()
        assertFalse(pins.isSet.value)
        assertEquals(0, pins.wrongCount())
        assertFalse(reopen().isSet.value)
        assertTrue("a PIN can be set again", pinStore().set("2468"))
    }

    @Test
    fun nothingStoredContainsThePin() = runBlocking {
        val pins = pinStore()
        pins.set("7391")
        pins.verify("7391")
        pins.verify("1111")
        val stored = store.data.first().asMap()
        assertTrue(stored.isNotEmpty())
        stored.values.forEach { value -> assertFalse("stored value holds the PIN", value.toString().contains("7391")) }
        val raw = file.readBytes()
        assertFalse("the file holds the PIN", String(raw, Charsets.ISO_8859_1).contains("7391"))
        assertTrue("only hash, salt, rounds and the count", stored.keys.map { it.name }.toSet().all { it.startsWith("pin_") })
    }

    @Test
    fun twoPinsGetDifferentSalts() = runBlocking {
        val pins = pinStore()
        pins.set("1234")
        val first = store.data.first().asMap().filterKeys { it.name == "pin_hash" }.values.single()
        pins.replace("1234")
        val second = store.data.first().asMap().filterKeys { it.name == "pin_hash" }.values.single()
        assertTrue("same PIN, new salt, new hash", first != second)
    }
}
