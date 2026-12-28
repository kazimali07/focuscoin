package com.focuscoin.app.domain

/**
 * The built-in adult list as a matcher (SPEC 14.2). Pure Kotlin. It keeps a sorted [LongArray] of 64-bit
 * FNV-1a hashes of the domains, never the strings, so the list costs 8 bytes a domain in memory.
 *
 * [match] tries the host itself, then each parent domain that still has two or more labels, longest
 * first, and returns the first one whose hash is present. A single label never matches. A hash
 * collision could match a name that is not on the list; with about 65,000 entries in a 64-bit space the
 * chance is negligible.
 */
class AdultSiteMatcher private constructor(private val hashes: LongArray) {
    /** Number of distinct domains the matcher was built from. */
    val size: Int get() = hashes.size

    /** The list domain [host] equals or is a subdomain of (the longest such), or null. */
    fun match(host: String): String? {
        if (host.isEmpty()) return null
        var start = 0
        while (true) {
            val dot = host.indexOf('.', start)
            // Fewer than two labels left: nothing more can match.
            if (dot < 0) return null
            if (dot > start && hashes.binarySearch(fnv1a(host, start)) >= 0) return host.substring(start)
            start = dot + 1
        }
    }

    companion object {
        private const val OFFSET_BASIS = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
        private const val PRIME = 0x100000001b3L

        /** Builds a matcher from [domains]; blank entries are skipped and duplicates count once. */
        fun from(domains: Sequence<String>): AdultSiteMatcher {
            var array = LongArray(1 shl 16)
            var n = 0
            for (d in domains) {
                if (d.isBlank()) continue
                if (n == array.size) array = array.copyOf(array.size * 2)
                array[n++] = fnv1a(d.trim(), 0)
            }
            val sorted = array.copyOf(n)
            sorted.sort()
            var unique = 0
            for (i in sorted.indices) {
                if (i == 0 || sorted[i] != sorted[i - 1]) sorted[unique++] = sorted[i]
            }
            return AdultSiteMatcher(sorted.copyOf(unique))
        }

        fun from(domains: Iterable<String>): AdultSiteMatcher = from(domains.asSequence())

        /** 64-bit FNV-1a over the characters of [s] from [start] (domains are ASCII, one byte a character). */
        internal fun fnv1a(s: String, start: Int): Long {
            var h = OFFSET_BASIS
            for (i in start until s.length) {
                h = h xor (s[i].code.toLong() and 0xff)
                h *= PRIME
            }
            return h
        }
    }
}
