package com.focuscoin.app.ui.navigation

object Routes {
    const val HOME = "home"
    const val APPS = "apps"
    const val COINS = "coins"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val ADD_COIN = "add_coin"
    const val EMERGENCY = "emergency"
    const val ONBOARDING = "onboarding"
    const val WEBSITES = "websites"

    /** Profile settings (SPEC 13.5), registered as [PROFILE_PATTERN]. */
    const val PROFILE = "profile"

    val ALL = listOf(HOME, APPS, COINS, HISTORY, SETTINGS, ADD_COIN, EMERGENCY, ONBOARDING, WEBSITES, PROFILE)

    /** Path argument of [PROFILE_PATTERN] and [WEBSITES_PATTERN]: the profile the screen acts on. */
    const val ARG_PROFILE_ID = "profileId"

    /** Navigation pattern of Profile settings, `profile/{profileId}` (SPEC 13.5). */
    const val PROFILE_PATTERN = "$PROFILE/{$ARG_PROFILE_ID}"

    /** Navigation pattern of the Websites route, `websites/{profileId}` (SPEC 13.5). */
    const val WEBSITES_PATTERN = "$WEBSITES/{$ARG_PROFILE_ID}"

    fun profile(profileId: Long): String = "$PROFILE/$profileId"

    fun websites(profileId: Long): String = "$WEBSITES/$profileId"

    /** Routes that need a profile id (the debug `route` command refuses them without `--el profileId`). */
    val NEED_PROFILE = setOf(PROFILE)

    /** Routes that take an optional profile id; without one they act on the first profile. */
    val TAKE_PROFILE = setOf(APPS, WEBSITES)

    /** Optional argument of [EMERGENCY]: candidate profile ids in profile order, comma separated. */
    const val ARG_CANDIDATES = "candidates"

    /** Navigation pattern of the emergency destination; plain [EMERGENCY] still matches it. */
    const val EMERGENCY_PATTERN = "$EMERGENCY?$ARG_CANDIDATES={$ARG_CANDIDATES}"

    /** The emergency route for [candidates] (SPEC 13.5); no candidates gives plain [EMERGENCY]. */
    fun emergency(candidates: List<Long>): String =
        if (candidates.isEmpty()) EMERGENCY else "$EMERGENCY?$ARG_CANDIDATES=${candidates.joinToString(",")}"

    /** Parses [ARG_CANDIDATES]; malformed entries are skipped. */
    fun parseCandidates(value: String?): List<Long> =
        value.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }
}

/**
 * A request to navigate. A new [id] means a new request even if [route] repeats. [profileIds] come from
 * [com.focuscoin.app.ui.MainActivity.EXTRA_PROFILE_IDS]: the selected profile for apps, websites and
 * profile, the candidate profiles (in profile order) for emergency; empty when none was given.
 */
data class RouteRequest(val route: String, val id: Long, val profileIds: List<Long> = emptyList())
