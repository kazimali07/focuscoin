package com.focuscoin.app.nfc

import android.content.Context
import android.net.Uri
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Writes the launch record: URI focuscoin://tap plus an Android Application Record. */
class CoinWriter(context: Context) {
    private val packageName = context.applicationContext.packageName

    /** True if the record was written. Never throws; false for a null or read-only tag. */
    suspend fun write(tag: Tag?): Boolean {
        if (tag == null) return false
        return withContext(Dispatchers.IO) {
            try {
                val message = NdefMessage(
                    arrayOf(
                        NdefRecord.createUri(Uri.parse(TAP_URI)),
                        NdefRecord.createApplicationRecord(packageName),
                    ),
                )
                val ndef = Ndef.get(tag)
                if (ndef != null) {
                    ndef.use {
                        it.connect()
                        if (!it.isWritable || it.maxSize < message.toByteArray().size) return@withContext false
                        it.writeNdefMessage(message)
                        true
                    }
                } else {
                    val formatable = NdefFormatable.get(tag) ?: return@withContext false
                    formatable.use {
                        it.connect()
                        it.format(message)
                        true
                    }
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    companion object {
        const val TAP_URI = "focuscoin://tap"
    }
}
