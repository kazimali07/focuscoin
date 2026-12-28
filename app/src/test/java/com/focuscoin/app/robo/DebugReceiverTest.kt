package com.focuscoin.app.robo

import android.content.Intent
import com.focuscoin.app.debug.DebugReceiver
import com.focuscoin.app.nfc.ScannedTag
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebugReceiverTest {
    private val container get() = RoboSupport.container

    private fun tap(uid: String) {
        val intent = Intent().putExtra("cmd", "tap").putExtra("uid", uid)
        DebugReceiver().onReceive(RoboSupport.app, intent)
    }

    @Test
    fun broadcastTapReachesRegisteredAddCoinScanner() {
        val received = mutableListOf<ScannedTag>()
        val handle = container.nfcRouter.registerScanner { received += it }
        tap("04a1b2c3d4e5f6")
        RoboSupport.pumpUntil(what = "scanner to receive tag") { received.isNotEmpty() }
        handle.close()
        assertEquals("04A1B2C3D4E5F6", received.single().uidHex)
        assertNull(received.single().tag)
        assertNull("no session started", container.sessionRepository.activeFor(RoboSupport.FOCUS))
    }

    @Test
    fun broadcastTapWithoutScannerLocks() {
        runBlocking { container.coinRepository.add("04A1B2C3D4E5F6", "Desk coin", false, RoboSupport.FOCUS) }
        runBlocking { container.blockedAppRepository.add(RoboSupport.FOCUS, "com.blocked.app") }
        RoboSupport.enableService()
        tap("04A1B2C3D4E5F6")
        RoboSupport.pumpUntil(what = "session to lock") { container.sessionRepository.activeFor(RoboSupport.FOCUS) != null }
        assertNotNull(container.sessionRepository.activeFor(RoboSupport.FOCUS))
    }
}
