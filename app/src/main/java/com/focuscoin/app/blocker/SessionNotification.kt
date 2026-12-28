package com.focuscoin.app.blocker

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.focuscoin.app.R
import com.focuscoin.app.data.Profile
import com.focuscoin.app.domain.ActiveBlock
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.common.ProfileText
import kotlinx.coroutines.flow.StateFlow

/**
 * R10 (SPEC 13.2): one ongoing notification while any profile is LOCKED. Single-profile text "Tap a
 * coin to unlock"; multi-profile "{names} locked. Tap a coin to unlock." with the locked profiles'
 * names. The chronometer counts from the earliest start among them. [refresh] is idempotent.
 */
class SessionNotification(
    context: Context,
    private val activeBlocks: StateFlow<List<ActiveBlock>>,
    private val profiles: StateFlow<List<Profile>>,
) {
    private val context = context.applicationContext
    private val manager = this.context.getSystemService(NotificationManager::class.java)
    private val text = ProfileText(this.context)

    fun refresh() {
        val blocks = activeBlocks.value
        if (blocks.isEmpty() || !canPost()) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val deleted = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, SessionNotificationReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_coin)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(contentText(blocks))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(blocks.minOf { it.startedAt })
            .setUsesChronometer(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setContentIntent(open)
            .setDeleteIntent(deleted)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun contentText(blocks: List<ActiveBlock>): String =
        if (profiles.value.size >= 2) {
            context.getString(R.string.notification_text_multi, text.profileNames(blocks.map { it.profileName }))
        } else {
            context.getString(R.string.notification_text)
        }

    private fun canPost(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    internal companion object {
        const val CHANNEL_ID = "session"
        const val NOTIFICATION_ID = 1
    }
}
