package com.focuscoin.app.blocker

import com.focuscoin.app.domain.ActiveBlock
import com.focuscoin.app.domain.AdultSiteMatcher
import com.focuscoin.app.domain.EmergencyPolicy
import com.focuscoin.app.domain.Websites

/**
 * One window as reported by `getWindows()`, top-most first in the list the service passes in.
 * [packageName] is null when the window's root node is not available (unknown). [host] is the last
 * known address-bar host for a supported browser window (SPEC 12.4), null otherwise.
 */
data class AppWindow(
    val packageName: String?,
    val isApplication: Boolean = true,
    val isPictureInPicture: Boolean = false,
    val host: String? = null,
)

/** What the overlay covers (SPEC 12.5). [key] identifies the target for attempt counting. */
sealed interface CoverTarget {
    val key: String

    /** A window of a blocked app. */
    data class App(val packageName: String) : CoverTarget {
        override val key: String get() = packageName
    }

    /** A browser window showing a page on the website list; [domain] is the matching list entry. */
    data class Site(val domain: String, val browserPackage: String) : CoverTarget {
        override val key: String get() = domain
    }
}

/**
 * What the overlay covers and why (SPEC 13.4): [profiles] are the blocking profiles, the active blocks
 * whose apps contain the package (for [CoverTarget.App]) or whose domains match the host (for
 * [CoverTarget.Site]), in profile order. Never empty.
 */
data class Cover(val target: CoverTarget, val profiles: List<ActiveBlock>) {
    init {
        require(profiles.isNotEmpty()) { "a cover always has a blocking profile" }
    }

    val profileIds: List<Long> get() = profiles.map { it.profileId }

    /** Names of the blocking profiles, in profile order, for "{profileNames} · {HH:MM:SS}". */
    val profileNames: List<String> get() = profiles.map { it.profileName }

    /** The block screen's timer runs from the earliest start among the blocking profiles. */
    val startedAt: Long get() = profiles.minOf { it.startedAt }

    /** SPEC 13.5: "Emergency unlock" is shown when at least one blocking profile allows it. */
    val emergencyOffered: Boolean get() = EmergencyPolicy.offered(profiles)

    /** The emergency screen's candidates when opened from this block screen: every blocking profile. */
    val emergencyCandidates: List<Long> get() = profileIds
}

/**
 * SPEC 5 "One rule" and "Attempts", extended by SPEC 12.5 and 13.4, with no Android dependencies.
 *
 * [coverTarget] is stateless and idempotent. Attempt counting keeps only the key (package or domain)
 * and time of the last hide, so an overlay shown again for the same target within
 * [SAME_PACKAGE_GRACE_MS] is not counted twice. Not thread-safe: the service calls it from the main
 * thread only.
 */
class BlockDecider {
    private var lastHiddenKey: String? = null
    private var lastHiddenAtMs = 0L

    /**
     * What the overlay must cover, or null to hide it. [active] holds one entry per LOCKED profile; with
     * none, nothing is covered. Windows are walked top-most first, skipping non-application,
     * picture-in-picture, unknown-package and [ownPackage] windows. A window of a package in the union
     * of the active apps gives [CoverTarget.App]; otherwise a window whose host matches the union of the
     * active domains gives [CoverTarget.Site]. The first hit wins, so a blocked browser is covered as an
     * app. [Cover.profiles] are the active blocks that block that target.
     *
     * SPEC 14.3: with [adultMatcher] loaded, a host that is on no active website list but on the adult
     * list gives [CoverTarget.Site] with the matched list domain when some active block has `adult`. The
     * blocking profiles are then those whose own domains match the host plus those with `adult`.
     */
    fun coverTarget(
        active: List<ActiveBlock>,
        ownPackage: String,
        windows: List<AppWindow>,
        adultMatcher: AdultSiteMatcher? = null,
    ): Cover? {
        if (active.isEmpty()) return null
        val apps = active.flatMapTo(HashSet()) { it.apps }
        val domains = active.flatMapTo(HashSet()) { it.domains }
        // SPEC 14.3: the adult list counts only once it is loaded and some LOCKED profile has the switch on.
        val adult = adultMatcher?.takeIf { active.any { it.adult } }
        if (apps.isEmpty() && domains.isEmpty() && adult == null) return null
        for (w in windows) {
            val pkg = w.packageName ?: continue
            if (!w.isApplication || w.isPictureInPicture || pkg == ownPackage) continue
            if (pkg in apps) return Cover(CoverTarget.App(pkg), active.filter { pkg in it.apps })
            val host = w.host ?: continue
            val listed = Websites.match(host, domains)
            val adultHit = adult?.match(host)
            val domain = listed ?: adultHit ?: continue
            val blocking = active.filter { Websites.match(host, it.domains) != null || (it.adult && adultHit != null) }
            return Cover(CoverTarget.Site(domain, pkg), blocking)
        }
        return null
    }

    /** The overlay went from hidden to shown for [key]. Returns whether this counts as a blocked attempt. */
    fun onShown(key: String, nowMs: Long): Boolean {
        val reshow = key == lastHiddenKey && nowMs - lastHiddenAtMs < SAME_PACKAGE_GRACE_MS
        lastHiddenKey = null
        return !reshow
    }

    /** The overlay went from shown to hidden while covering [key]. */
    fun onHidden(key: String, nowMs: Long) {
        lastHiddenKey = key
        lastHiddenAtMs = nowMs
    }

    /** No session: forget the last hide so the next session counts from scratch. */
    fun reset() {
        lastHiddenKey = null
    }

    companion object {
        /** Grace for showing the overlay again for the same target (package or domain). */
        const val SAME_PACKAGE_GRACE_MS = 5_000L
    }
}
