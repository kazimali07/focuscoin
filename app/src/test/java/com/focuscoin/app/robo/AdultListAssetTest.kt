package com.focuscoin.app.robo

import com.focuscoin.app.R
import com.focuscoin.app.data.AdultSiteList
import java.io.File
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * SPEC 14.2: the list reaches the app's merged assets through the build (task unpack<Variant>AdultList in
 * app/build.gradle.kts), and the app opens it by its asset name. Counts and bytes only; no entry is shown.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AdultListAssetTest {
    @Test
    fun theAppOpensTheUnpackedListFromItsAssets() {
        val opened = AdultSiteList.assetOpener(RoboSupport.app)(AdultSiteList.ASSET)?.use { it.readBytes() }
        assertNotNull("asset ${AdultSiteList.ASSET} is in the merged assets", opened)
        val bytes = opened!!
        val lines = bytes.inputStream().bufferedReader(Charsets.US_ASCII).readLines()
        assertEquals(RoboSupport.app.resources.getInteger(R.integer.adult_domain_count), lines.size)
        // The asset is exactly the unpacked file kept in the repository (working directory: app).
        val stored = GZIPInputStream(File("adult-list/adult_domains.txt.gz").inputStream().buffered()).use { it.readBytes() }
        assertArrayEquals("asset bytes equal the unpacked stored list", stored, bytes)
    }
}
