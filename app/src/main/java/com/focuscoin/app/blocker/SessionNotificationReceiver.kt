package com.focuscoin.app.blocker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuscoin.app.appContainer

/** Delete intent of the session notification: Android 14+ lets users swipe ongoing notifications away. */
class SessionNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val container = context.appContainer
        if (container.activeBlocks.value.isNotEmpty()) container.sessionNotification.refresh()
    }
}
