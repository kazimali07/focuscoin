package com.focuscoin.app.domain

import java.time.LocalDate
import java.time.ZoneId

/** Why a session ended (R3, R8). */
enum class EndReason { COIN, EMERGENCY }

/** Why a lock attempt could not start (R2, SPEC 13.2). */
enum class SetupProblem { NOTHING_TO_BLOCK, SERVICE_OFF }

/**
 * Result of a repository write that is subject to the guards of R6, R14 and R15.
 * [ONLY_PROFILE]: the only profile cannot be deleted. [INVALID_PROFILE_NAME]: blank or longer than
 * [Profiles.MAX_NAME_LENGTH] after trimming. [DUPLICATE_PROFILE_NAME]: another profile has that name
 * ignoring case.
 */
enum class WriteResult {
    OK,
    SESSION_ACTIVE,
    DUPLICATE,
    INVALID_NAME,
    NOT_FOUND,
    ONLY_PROFILE,
    INVALID_PROFILE_NAME,
    DUPLICATE_PROFILE_NAME,
}

/** Outcome of a tap, shown by TapActivity (SPEC 13.4). */
sealed interface TapOutcome {
    /**
     * The tapped coin's profile was IDLE and is now LOCKED, blocking [appCount] apps and [siteCount]
     * websites, and adult sites when [adult] (SPEC 14.4).
     */
    data class Locked(val profileName: String, val appCount: Int, val siteCount: Int, val adult: Boolean = false) : TapOutcome

    /** The tapped coin's profile was LOCKED for [durationMs] and is now IDLE. */
    data class Unlocked(val profileName: String, val durationMs: Long) : TapOutcome

    /** The tag is not a registered coin; [whileLocked] when any profile is LOCKED. */
    data class UnknownCoin(val whileLocked: Boolean) : TapOutcome

    /** The tapped coin's profile could not lock. */
    data class NeedsSetup(val problem: SetupProblem, val profileId: Long, val profileName: String) : TapOutcome

    data object Ignored : TapOutcome
}

/**
 * One LOCKED profile as the blocker sees it (SPEC 13.4): its block list and the start of its open
 * session. The container keeps one per LOCKED profile, in profile order.
 */
data class ActiveBlock(
    val profileId: Long,
    val profileName: String,
    val apps: Set<String>,
    val domains: Set<String>,
    val allowEmergency: Boolean,
    val startedAt: Long,
    /** The profile's "Block adult sites" switch (SPEC 14.3). */
    val adult: Boolean = false,
)

/** Emergency allowance for the current calendar month (R8). */
data class EmergencyStatus(val used: Int, val left: Int, val resetDate: LocalDate) {
    val available: Boolean get() = left > 0
}

/** Focus time falling on one local calendar day. */
data class DayTotal(val date: LocalDate, val focusMs: Long)

/** Time source, replaceable in tests. */
interface Clock {
    fun now(): Long
    fun zone(): ZoneId
}

object RealClock : Clock {
    override fun now(): Long = System.currentTimeMillis()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}
