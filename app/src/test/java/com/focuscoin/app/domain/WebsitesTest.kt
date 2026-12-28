package com.focuscoin.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class WebsitesTest {
    // ---- normalize (what the user types) ----

    @Test
    fun normalizeAcceptsAndCleansUpDomains() {
        val cases = mapOf(
            "example.com" to "example.com",
            "  Example.COM  " to "example.com",
            "https://www.youtube.com/watch?v=1" to "youtube.com",
            "http://m.youtube.com" to "m.youtube.com",
            "www.reddit.com" to "reddit.com",
            "news.ycombinator.com/item?id=1" to "news.ycombinator.com",
            "example.com:8080" to "example.com",
            "example.com?q=1" to "example.com",
            "example.com#top" to "example.com",
            "example.com more words" to "example.com",
            "chrome-extension://abc.example.org/x" to "abc.example.org",
            "my-site.co.uk" to "my-site.co.uk",
            "a1.io" to "a1.io",
            "www.www.example.com" to "www.example.com",
        )
        cases.forEach { (input, expected) -> assertEquals(input, expected, Websites.normalize(input)) }
    }

    @Test
    fun normalizeRejectsWhatIsNotADomain() {
        val rejected = listOf(
            "", "   ", "localhost", "example", "www.", "example.c", "example.123", "example.c0m",
            "-example.com", "example-.com", "exa_mple.com", "example..com", ".example.com", "example.com.",
            "exämple.com", "http://", "user@example.com", "a".repeat(64) + ".com",
            "1.2.3.4",
        )
        rejected.forEach { assertEquals(it, null, Websites.normalize(it)) }
    }

    @Test
    fun normalizeLengthLimits() {
        val label63 = "a".repeat(63)
        assertEquals("$label63.com", Websites.normalize("$label63.com"))
        assertEquals(null, Websites.normalize("a$label63.com"))
        // Three 63-character labels and three dots leave 61 characters for the last label.
        val exactly253 = List(3) { label63 }.joinToString(".") + "." + "b".repeat(61)
        assertEquals(253, exactly253.length)
        assertEquals(exactly253, Websites.normalize(exactly253))
        assertEquals(null, Websites.normalize(exactly253 + "b"))
    }

    // ---- hostOf (what Chrome shows) ----

    @Test
    fun hostOfReadsTheHostFromAddressBarText() {
        val cases = mapOf(
            "youtube.com" to "youtube.com",
            "m.youtube.com/watch?v=abc" to "m.youtube.com",
            "https://www.youtube.com/" to "www.youtube.com",
            "HTTPS://Instagram.COM/p/1" to "instagram.com",
            "  linkedin.com  " to "linkedin.com",
            "user:pass@facebook.com/x" to "facebook.com",
            "a@b@facebook.com" to "facebook.com",
            "example.com:8443/path" to "example.com",
            "example.com:" to "example.com",
            "example.com." to "example.com",
            "example.com.:80" to "example.com",
            "neverssl.com. Connection is not secure" to "neverssl.com",
            "m.youtube.com/watch?v=1. Connection is not secure" to "m.youtube.com",
            "youtube.com videos" to "youtube.com", // only the part before the first whitespace is read
            "‎youtube.com‏" to "youtube.com", // direction marks are format characters
            "you​tube.com" to "youtube.com", // zero-width space is a format character
            "\u0007youtube.com" to "youtube.com", // control character
            "192.168.0.1" to "192.168.0.1",
            "a.b-c.d" to "a.b-c.d",
        )
        cases.forEach { (text, expected) -> assertEquals(text, expected, Websites.hostOf(text)) }
    }

    @Test
    fun hostOfIsNullForTextThatIsNotAHost() {
        val rejected = listOf(
            "", "   ", "‎", "cats and dogs", "how to cook rice", "youtube", "about:blank",
            "about:blank. Connection is not secure", "chrome://newtab",
            "chrome://settings/", "file:///sdcard/a.html", "[::1]", "http://[2001:db8::1]/",
            "exämple.com", "exa_mple.com", "search query.com", "localhost:8080",
        )
        rejected.forEach { assertEquals(it, null, Websites.hostOf(it)) }
    }

    // ---- match ----

    private val list = setOf("youtube.com", "music.youtube.com", "instagram.com")

    @Test
    fun matchCoversTheDomainAndItsSubdomainsOnly() {
        val cases = mapOf(
            "youtube.com" to "youtube.com",
            "m.youtube.com" to "youtube.com",
            "www.youtube.com" to "youtube.com",
            "a.b.youtube.com" to "youtube.com",
            "music.youtube.com" to "music.youtube.com", // longest match wins
            "x.music.youtube.com" to "music.youtube.com",
            "notyoutube.com" to null,
            "youtube.com.evil.net" to null,
            "youtube.co" to null,
            "instagram.com" to "instagram.com",
            "example.com" to null,
        )
        cases.forEach { (host, expected) -> assertEquals(host, expected, Websites.match(host, list)) }
    }

    @Test
    fun matchWithEmptyListIsNull() = assertEquals(null, Websites.match("youtube.com", emptySet()))

    @Test
    fun defaultSitesAreTheFourFromTheSpec() =
        assertEquals(listOf("youtube.com", "instagram.com", "linkedin.com", "facebook.com"), Websites.DEFAULT_SITES)

    @Test
    fun defaultSitesAreAlreadyNormalized() =
        Websites.DEFAULT_SITES.forEach { assertEquals(it, Websites.normalize(it)) }
}
