package com.focuscoin.app.domain

/** Website blocking rules (SPEC 12.3). Pure Kotlin, no Android dependencies. */
object Websites {
    /** Sites on the list after a fresh install, a 1 -> 2 migration, or a debug reset (SPEC 12.2). */
    val DEFAULT_SITES: List<String> = listOf(
        "youtube.com",
        "instagram.com",
        "linkedin.com",
        "facebook.com",
    )

    private const val MAX_DOMAIN_LENGTH = 253
    private const val MAX_LABEL_LENGTH = 63
    private val SCHEME = Regex("^[a-z][a-z0-9+.-]*://")
    private val LABEL = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?$")
    private val TOP_LABEL = Regex("^[a-z]{2,}$")
    private val HOST_CHARS = Regex("^[a-z0-9.-]+$")
    private val PORT = Regex(":[0-9]*$")

    /**
     * What the user typed, as a domain to store, or null if it is not a valid domain. Trims, lowercases,
     * drops a leading `scheme://`, cuts at the first `/ ? # :` or whitespace and drops a leading `www.`.
     */
    fun normalize(input: String): String? {
        var s = input.trim().lowercase()
        s = s.replaceFirst(SCHEME, "")
        val cut = s.indexOfFirst { it == '/' || it == '?' || it == '#' || it == ':' || it.isWhitespace() }
        if (cut >= 0) s = s.substring(0, cut)
        s = s.removePrefix("www.")
        return s.takeIf { isValidDomain(it) }
    }

    private fun isValidDomain(s: String): Boolean {
        if (s.isEmpty() || s.length > MAX_DOMAIN_LENGTH) return false
        val labels = s.split('.')
        if (labels.size < 2) return false
        if (labels.any { it.isEmpty() || it.length > MAX_LABEL_LENGTH || !LABEL.matches(it) }) return false
        return TOP_LABEL.matches(labels.last())
    }

    /**
     * The host shown in a browser address bar, or null when the text is not a host (empty, search
     * text, or anything but `a-z 0-9 . -` once scheme, path, user info, port and trailing dot are gone).
     * Only the part before the first whitespace is read: on a page that is not HTTPS, Chrome's address-bar
     * text is the address followed by a status, e.g. `neverssl.com. Connection is not secure`.
     */
    fun hostOf(addressBarText: String): String? {
        val visible = buildString {
            addressBarText.codePoints().forEach { cp ->
                val type = Character.getType(cp)
                if (type != Character.FORMAT.toInt() && type != Character.CONTROL.toInt()) appendCodePoint(cp)
            }
        }
        var s = visible.trim().lowercase()
        val space = s.indexOfFirst { it.isWhitespace() }
        if (space >= 0) s = s.substring(0, space)
        if (s.isEmpty()) return null
        s = s.replaceFirst(SCHEME, "")
        val cut = s.indexOfFirst { it == '/' || it == '?' || it == '#' }
        if (cut >= 0) s = s.substring(0, cut)
        s = s.substringAfterLast('@')
        s = s.replaceFirst(PORT, "")
        s = s.removeSuffix(".")
        return s.takeIf { it.contains('.') && HOST_CHARS.matches(it) }
    }

    /**
     * The blocked domain that [host] equals or is a subdomain of, the longest if several match, or null.
     * `youtube.com` covers `m.youtube.com` but not `notyoutube.com`.
     */
    fun match(host: String, domains: Set<String>): String? =
        domains.filter { host == it || host.endsWith(".$it") }.maxByOrNull { it.length }
}
