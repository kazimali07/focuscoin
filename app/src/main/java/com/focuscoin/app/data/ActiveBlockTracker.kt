package com.focuscoin.app.data

import com.focuscoin.app.domain.ActiveBlock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * SPEC 13.4 `activeBlocks`: one [ActiveBlock] per LOCKED profile, in profile order. Recomputed
 * synchronously whenever a repository fires [changes], so it is current as soon as a repository call
 * returns and is complete right after the repositories' `load()` at process start.
 */
class ActiveBlockTracker(
    private val profiles: ProfileRepository,
    private val sessions: SessionRepository,
    private val apps: BlockedAppRepository,
    private val sites: BlockedSiteRepository,
    changes: StateChanges,
) {
    private val _blocks = MutableStateFlow(compute())

    val activeBlocks: StateFlow<List<ActiveBlock>> = _blocks

    init {
        changes.listen(::refresh)
        refresh()
    }

    @Synchronized
    fun refresh() {
        _blocks.value = compute()
    }

    private fun compute(): List<ActiveBlock> = sessions.activeSessions.value.map { s ->
        val profile = profiles.find(s.profileId)
        ActiveBlock(
            profileId = s.profileId,
            profileName = profile?.name ?: s.profileName,
            apps = apps.packagesOf(s.profileId),
            domains = sites.domainsOf(s.profileId),
            allowEmergency = profile?.allowEmergency ?: false,
            startedAt = s.startedAt,
            adult = profile?.blockAdult ?: false,
        )
    }.sortedBy { it.profileId }
}
