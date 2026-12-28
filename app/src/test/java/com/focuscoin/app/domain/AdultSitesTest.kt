package com.focuscoin.app.domain

import java.io.File
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC 14.2 and 14.3: the [AdultSiteMatcher] table with made-up names, the shipped asset, and the
 * formatters with `adult`. No entry of the real list is written in this file or in any failure message.
 */
class AdultSitesTest {
    private val matcher = AdultSiteMatcher.from(listOf("example.com", "deep.example.org", "example", "test.co.uk"))

    @Test
    fun matcherTable() {
        assertEquals("exact", "example.com", matcher.match("example.com"))
        assertEquals("subdomain", "example.com", matcher.match("m.example.com"))
        assertEquals("deeper subdomain", "example.com", matcher.match("a.b.c.example.com"))
        assertNull("a longer name that only ends with the same letters", matcher.match("notexample.com"))
        assertNull("a parent of a listed name is not listed", matcher.match("example.org"))
        assertEquals("deep.example.org", matcher.match("www.deep.example.org"))
        assertEquals("three labels", "test.co.uk", matcher.match("shop.test.co.uk"))
        assertNull("a single label never matches, even when it was given", matcher.match("example"))
        assertNull("single label", matcher.match("com"))
        assertNull("empty", matcher.match(""))
        assertNull("unlisted", matcher.match("example.net"))
    }

    @Test
    fun matcherReturnsTheLongestListedDomain() {
        val m = AdultSiteMatcher.from(listOf("example.com", "m.example.com"))
        assertEquals("m.example.com", m.match("x.m.example.com"))
        assertEquals("example.com", m.match("y.example.com"))
    }

    @Test
    fun matcherCountsDistinctDomainsAndSkipsBlanks() {
        val m = AdultSiteMatcher.from(sequenceOf("example.com", "", "example.com", "example.org", "  "))
        assertEquals(2, m.size)
        assertEquals(0, AdultSiteMatcher.from(emptyList()).size)
        assertNull(AdultSiteMatcher.from(emptyList()).match("example.com"))
    }

    @Test
    fun fnv1aIsTheStandard64BitHash() {
        // Published FNV-1a 64 test vectors.
        assertEquals(-0x340d631b7bdddcdbL, AdultSiteMatcher.fnv1a("", 0))
        assertEquals(0xaf63dc4c8601ec8cUL.toLong(), AdultSiteMatcher.fnv1a("a", 0))
        assertEquals(0x85944171f73967e8UL.toLong(), AdultSiteMatcher.fnv1a("foobar", 0))
        assertEquals(AdultSiteMatcher.fnv1a("bar", 0), AdultSiteMatcher.fnv1a("foobar", 3))
    }

    // ---- The shipped asset (SPEC 14.2) ----

    // The list is kept gzip-compressed in the repository and unpacked into the assets by the build
    // (task unpack<Variant>AdultList in app/build.gradle.kts). The tests' working directory is `app`.
    private val compressed = File("adult-list/adult_domains.txt.gz")
    private val assetBytes: ByteArray by lazy { GZIPInputStream(compressed.inputStream().buffered()).use { it.readBytes() } }

    private fun assetLines(): List<String> = assetBytes.inputStream().bufferedReader(Charsets.US_ASCII).readLines()

    @Test
    fun theShippedAssetFollowsTheFormat() {
        assertTrue("compressed list present", compressed.isFile)
        assertTrue("at most 3 MB", assetBytes.size <= 3L * 1024 * 1024)
        val text = String(assetBytes, Charsets.US_ASCII)
        assertFalse("no carriage returns", text.contains('\r'))
        val lines = text.removeSuffix("\n").split('\n')
        assertTrue("at least 10,000 lines, got ${lines.size}", lines.size >= 10_000)
        for (i in lines.indices) {
            val line = lines[i]
            // Messages name the line number only, never the entry.
            assertTrue("line ${i + 1} is blank", line.isNotEmpty())
            assertTrue("line ${i + 1} is not unchanged by normalize", Websites.normalize(line) == line)
            if (i > 0) assertTrue("line ${i + 1} is not after line $i (sorted, unique)", lines[i - 1] < line)
        }
    }

    @Test
    fun theFirstMiddleAndLastLinesMatchAsThemselvesAndWithMInFront() {
        val lines = assetLines()
        val m = AdultSiteMatcher.from(lines)
        assertEquals("one hash per line", lines.size, m.size)
        for ((what, i) in listOf("first" to 0, "middle" to lines.size / 2, "last" to lines.lastIndex)) {
            val line = lines[i]
            assertTrue("$what line matches itself", m.match(line) == line)
            assertTrue("$what line matches with m. in front", m.match("m.$line") == line)
        }
        assertNull(m.match("example.com"))
    }

    @Test
    fun theCountShownOnScreenIsTheAssetsLineCount() {
        val xml = File("src/main/res/values/adult_list.xml").readText()
        val count = Regex("""<integer name="adult_domain_count">(\d+)</integer>""").find(xml)!!.groupValues[1].toInt()
        assertEquals(assetLines().size, count)
    }

    @Test
    fun theListIsInTheSourceTreeOnlyCompressed() {
        assertTrue(compressed.isFile)
        assertFalse(File("src/main/assets/adult_domains.txt").exists())
    }

    @Test
    fun theDebugTestDomainIsADebugOnlyAssetAndAValidDomain() {
        val debug = File("src/debug/assets/adult_domains_debug.txt").readLines()
        assertEquals(listOf("focuscoin-adult-test.example"), debug)
        assertEquals("focuscoin-adult-test.example", Websites.normalize(debug.single()))
        assertFalse(File("src/main/assets/adult_domains_debug.txt").exists())
    }

    // ---- Formatters with adult (SPEC 14.3) ----

    private val words = ListWords(
        apps = { n -> if (n == 1) "$n app" else "$n apps" },
        websites = { n -> if (n == 1) "$n website" else "$n websites" },
        both = "%1\$s, %2\$s",
        blocked = "%1\$s blocked",
        separator = ", ",
        lastPair = "%1\$s and %2\$s",
        withAdult = "%1\$s, adult sites",
        adultOnly = "Adult sites",
    )

    @Test
    fun blockListWithAdultFollowsTheSpecExamples() {
        assertEquals("4 apps, 2 websites, adult sites", Formatters.blockList(4, 2, true, words))
        assertEquals("1 website, adult sites", Formatters.blockList(0, 1, true, words))
        assertEquals("Adult sites", Formatters.blockList(0, 0, true, words))
        assertEquals("3 apps, adult sites", Formatters.blockList(3, 0, true, words))
        assertEquals("4 apps, 2 websites", Formatters.blockList(4, 2, false, words))
    }

    @Test
    fun blockCountWithAdultAddsBlocked() {
        assertEquals("4 apps, 2 websites, adult sites blocked", Formatters.blockCount(4, 2, true, words))
        assertEquals("Adult sites blocked", Formatters.blockCount(0, 0, true, words))
        assertEquals("1 website blocked", Formatters.blockCount(0, 1, false, words))
    }
}
