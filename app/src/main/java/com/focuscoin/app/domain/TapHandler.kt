package com.focuscoin.app.domain

import com.focuscoin.app.data.BlockedAppRepository
import com.focuscoin.app.data.BlockedSiteRepository
import com.focuscoin.app.data.CoinRepository
import com.focuscoin.app.data.ProfileRepository
import com.focuscoin.app.data.SessionRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Turns a tag UID into a state change and an outcome (R2-R5, SPEC 13.2, 13.4). The coin is resolved
 * first, then its profile; R2, R3 and R5 apply to that profile only, so a coin never changes another
 * profile's state.
 */
class TapHandler(
    private val coins: CoinRepository,
    private val profiles: ProfileRepository,
    private val sessions: SessionRepository,
    private val blockedApps: BlockedAppRepository,
    private val blockedSites: BlockedSiteRepository,
    private val clock: Clock,
    private val isServiceEnabled: () -> Boolean,
    private val serviceConnected: StateFlow<Boolean>,
) {
    private val mutex = Mutex()

    /** Time of the last accepted state change, per profile id (R5). */
    private val lastChangeAt = HashMap<Long, Long>()

    suspend fun handle(uidHex: String): TapOutcome = mutex.withLock {
        val now = clock.now()
        val coin = coins.findByUid(uidHex)
        val profile = coin?.let { profiles.find(it.profileId) }
        if (coin == null || profile == null) {
            // R4. A tag that belongs to no profile is still dropped inside any profile's debounce window,
            // as in v1.1, so the result screen of a lock is not replaced by "Unknown coin".
            if (lastChangeAt.values.any { now - it < DEBOUNCE_MS }) return TapOutcome.Ignored
            return TapOutcome.UnknownCoin(whileLocked = sessions.anyLocked)
        }

        // R5 per profile: only this profile's last state change counts.
        lastChangeAt[profile.id]?.let { if (now - it < DEBOUNCE_MS) return TapOutcome.Ignored }

        if (sessions.isLocked(profile.id)) {
            val ended = sessions.end(profile.id, EndReason.COIN, coin.id) ?: return TapOutcome.Ignored
            lastChangeAt[profile.id] = now
            coins.markUsed(coin.id, now)
            return TapOutcome.Unlocked(profile.name, (ended.endedAt ?: now) - ended.startedAt)
        }

        if (!isBlockingOn()) return TapOutcome.NeedsSetup(SetupProblem.SERVICE_OFF, profile.id, profile.name)
        val appCount = blockedApps.packagesOf(profile.id).size
        val siteCount = blockedSites.domainsOf(profile.id).size
        // R2 (SPEC 14.1): a lock needs a blocked app, a website, or "Block adult sites" on.
        if (appCount == 0 && siteCount == 0 && !profile.blockAdult) {
            return TapOutcome.NeedsSetup(SetupProblem.NOTHING_TO_BLOCK, profile.id, profile.name)
        }
        sessions.start(profile.id, coin.id) ?: return TapOutcome.Ignored
        lastChangeAt[profile.id] = now
        coins.markUsed(coin.id, now)
        TapOutcome.Locked(profile.name, appCount, siteCount, adult = profile.blockAdult)
    }

    /** Enabled in settings and connected; waits briefly for a service that is enabled but still connecting. */
    private suspend fun isBlockingOn(): Boolean {
        if (!isServiceEnabled()) return false
        if (serviceConnected.value) return true
        return withTimeoutOrNull(CONNECT_WAIT_MS) { serviceConnected.first { it } } != null
    }

    /** Forget every profile's last state change (QA reset only). */
    fun clearDebounce() {
        lastChangeAt.clear()
    }

    companion object {
        const val DEBOUNCE_MS = 3000L
        const val CONNECT_WAIT_MS = 1500L
    }
}
