package com.focuscoin.app.domain

/** Profile constants and name rules (SPEC 13.2 R15, 13.3). */
object Profiles {
    /** Name of the profile every install starts with, and that every pre-1.2 row is moved into. */
    const val FIRST_NAME = "Focus"

    /** Id of that first profile, in a fresh database and after the 2 -> 3 migration. */
    const val FIRST_ID = 1L

    const val MAX_NAME_LENGTH = 20

    /** Trimmed name, or null if blank or longer than [MAX_NAME_LENGTH]. */
    fun cleanName(name: String): String? =
        name.trim().takeIf { it.isNotEmpty() && it.length <= MAX_NAME_LENGTH }

    /** Profile names are unique ignoring case. */
    fun sameName(a: String, b: String): Boolean = a.trim().equals(b.trim(), ignoreCase = true)
}
