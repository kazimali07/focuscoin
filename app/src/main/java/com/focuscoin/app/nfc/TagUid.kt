package com.focuscoin.app.nfc

/** R11: a coin is identified only by its UID, uppercase hex with no separators. */
object TagUid {
    fun fromBytes(bytes: ByteArray): String =
        buildString(bytes.size * 2) { bytes.forEach { append("%02X".format(it.toInt() and 0xFF)) } }

    /** Uppercase, separators (space, colon, dash) removed. Null if empty, odd-length or not hex. */
    fun normalize(raw: String): String? {
        val cleaned = raw.filterNot { it == ' ' || it == ':' || it == '-' }.uppercase()
        if (cleaned.isEmpty() || cleaned.length % 2 != 0) return null
        return cleaned.takeIf { s -> s.all { it in '0'..'9' || it in 'A'..'F' } }
    }
}
