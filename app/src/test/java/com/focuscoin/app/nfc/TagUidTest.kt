package com.focuscoin.app.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagUidTest {
    @Test
    fun formatsUppercaseHexWithoutSeparators() {
        val bytes = byteArrayOf(0x04, 0xA1.toByte(), 0xB2.toByte(), 0xC3.toByte(), 0xD4.toByte(), 0xE5.toByte(), 0xF6.toByte())
        assertEquals("04A1B2C3D4E5F6", TagUid.fromBytes(bytes))
    }

    @Test
    fun padsSingleDigitBytesAndKeepsNegativeBytesTwoDigits() {
        assertEquals("000F80FF", TagUid.fromBytes(byteArrayOf(0x00, 0x0F, 0x80.toByte(), 0xFF.toByte())))
    }

    @Test
    fun emptyBytesGiveEmptyString() {
        assertEquals("", TagUid.fromBytes(byteArrayOf()))
    }

    @Test
    fun normalizeUppercasesAndStripsSeparators() {
        assertEquals("04A1B2C3", TagUid.normalize("04:a1-b2 c3"))
    }

    @Test
    fun normalizeRejectsInvalidInput() {
        assertNull(TagUid.normalize(""))
        assertNull(TagUid.normalize("04A"))
        assertNull(TagUid.normalize("04ZZ"))
    }
}
