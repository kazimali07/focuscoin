package com.focuscoin.app.nfc

import android.app.Activity
import android.content.Context
import android.nfc.NfcAdapter
import android.nfc.Tag

/** A tag the user presented. [tag] is null for simulated (debug) taps and cannot be written. */
class ScannedTag(val uidHex: String, val tag: Tag?)

/** Held coin (section 4): stop re-reading a tag that is still against the phone. */
object NfcHold {
    fun ignore(context: Context, tag: Tag?) {
        if (tag == null) return
        val adapter = NfcAdapter.getDefaultAdapter(context) ?: return
        try {
            adapter.ignore(tag, IGNORE_MS, null, null)
        } catch (_: Exception) {
        }
    }

    private const val IGNORE_MS = 1000
}

/** Foreground NFC reader mode (section 4). Call enable in onResume and disable in onPause. */
object NfcReader {
    private const val FLAGS = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
        NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V

    /** [onTag] runs on the main thread. Does nothing without an enabled NFC adapter. */
    fun enable(activity: Activity, onTag: (ScannedTag) -> Unit) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        if (!adapter.isEnabled) return
        try {
            adapter.enableReaderMode(activity, { tag ->
                val id = tag.id
                if (id != null && id.isNotEmpty()) {
                    activity.runOnUiThread { onTag(ScannedTag(TagUid.fromBytes(id), tag)) }
                }
            }, FLAGS, null)
        } catch (_: Exception) {
        }
    }

    fun disable(activity: Activity) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        try {
            adapter.disableReaderMode(activity)
        } catch (_: Exception) {
        }
    }
}
