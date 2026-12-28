package com.focuscoin.app.blocker

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/** Reads whether our accessibility service is enabled. Recheck on every resume. */
object ServiceStatus {
    fun isEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val ours = ComponentName(context, BlockerAccessibilityService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
    }
}
