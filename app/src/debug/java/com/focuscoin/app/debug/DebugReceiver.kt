package com.focuscoin.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.focuscoin.app.appContainer
import com.focuscoin.app.nfc.ScannedTag
import com.focuscoin.app.nfc.TagUid
import kotlinx.coroutines.launch

/**
 * QA hook (debug builds only): a simulated tap that does not pause the foreground activity, so it
 * reaches the add-coin scanner when that screen is open.
 * adb shell am broadcast -n com.focuscoin.app/.debug.DebugReceiver --es cmd tap --es uid <HEX>
 */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cmd = intent.getStringExtra("cmd")
        if (cmd != "tap") {
            Log.w(TAG, "unknown cmd $cmd; DebugReceiver supports tap")
            return
        }
        val uid = TagUid.normalize(intent.getStringExtra("uid").orEmpty())
        if (uid == null) {
            Log.w(TAG, "tap needs --es uid <HEX>")
            return
        }
        val appContext = context.applicationContext
        val container = appContext.appContainer
        val pending = goAsync()
        container.scope.launch {
            try {
                container.nfcRouter.dispatch(appContext, ScannedTag(uid, null))
            } catch (e: Exception) {
                Log.e(TAG, "tap failed", e)
            } finally {
                pending?.finish()
            }
        }
    }

    private companion object {
        const val TAG = "FocusCoinDebug"
    }
}
