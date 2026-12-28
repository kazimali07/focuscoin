package com.focuscoin.app.robo

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import com.focuscoin.app.blocker.SessionNotificationReceiver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionNotificationReceiverTest {
    private val manager get() = RoboSupport.app.getSystemService(NotificationManager::class.java)

    @Before
    fun grant() {
        shadowOf(RoboSupport.app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // AppContainer.start's R10 collector also posts notification 1 when a session starts, on
        // Dispatchers.Default and at a machine-dependent moment. Stopping it makes the receiver the only
        // thing in this test that can post, so the assertions below say what the receiver did.
        RoboSupport.stopBackgroundWork()
    }

    private fun deleted() = SessionNotificationReceiver().onReceive(RoboSupport.app, Intent())

    @Test
    fun repostsWhileLocked() {
        runBlocking { RoboSupport.container.sessionRepository.start(RoboSupport.FOCUS, null) }
        // Stands for the notification the user swiped away: nothing is posted until the receiver runs.
        assertNull(shadowOf(manager).getNotification(1))
        deleted()
        assertNotNull(shadowOf(manager).getNotification(1))
    }

    @Test
    fun doesNothingWhileIdle() {
        deleted()
        assertNull(shadowOf(manager).getNotification(1))
    }
}
