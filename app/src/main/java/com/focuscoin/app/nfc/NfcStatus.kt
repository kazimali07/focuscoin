package com.focuscoin.app.nfc

import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.provider.Settings

enum class NfcState { UNSUPPORTED, OFF, ON }

/** Read these on every resume; none of them is observable. */
object NfcStatus {
    fun state(context: Context): NfcState {
        val adapter = NfcAdapter.getDefaultAdapter(context) ?: return NfcState.UNSUPPORTED
        return if (adapter.isEnabled) NfcState.ON else NfcState.OFF
    }

    fun settingsIntent(): Intent = Intent(Settings.ACTION_NFC_SETTINGS)
}
