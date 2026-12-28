package com.focuscoin.app.data

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.focuscoin.app.AppLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC 14.5 P2, P7 and 14.9: when the app is behind the PIN. */
class AppLockTest {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    @After
    fun tearDown() = scope.cancel()

    private class ProcessOwner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun lockedAtStartExactlyWhenAPinIsSet() {
        assertTrue(AppLock(MutableStateFlow(true), scope).locked.value)
        assertFalse(AppLock(MutableStateFlow(false), scope).locked.value)
    }

    @Test
    fun unlockOpensTheApp() {
        val lock = AppLock(MutableStateFlow(true), scope)
        lock.unlock()
        assertFalse(lock.locked.value)
    }

    @Test
    fun relocksWhenTheProcessStops() {
        val lock = AppLock(MutableStateFlow(true), scope)
        val process = ProcessOwner()
        lock.observe(process.lifecycle)
        process.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        process.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        lock.unlock()
        process.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        assertFalse("a pause alone does not lock", lock.locked.value)
        process.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        assertTrue(lock.locked.value)
    }

    @Test
    fun withoutAPinStoppingDoesNotLock() {
        val lock = AppLock(MutableStateFlow(false), scope)
        val process = ProcessOwner()
        lock.observe(process.lifecycle)
        process.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        process.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        assertFalse(lock.locked.value)
    }

    @Test
    fun settingAPinDoesNotLockUntilTheAppNextStops() {
        val pinSet = MutableStateFlow(false)
        val lock = AppLock(pinSet, scope)
        pinSet.value = true
        Thread.sleep(100)
        assertFalse("P7: setting a PIN does not lock", lock.locked.value)
        lock.relock()
        assertTrue(lock.locked.value)
    }

    @Test
    fun removingThePinUnlocks() = runBlocking {
        val pinSet = MutableStateFlow(true)
        val lock = AppLock(pinSet, scope)
        assertTrue(lock.locked.value)
        pinSet.value = false
        withTimeout(2_000) { lock.locked.first { !it } }
        lock.relock()
        assertFalse(lock.locked.value)
    }
}
