package com.focuscoin.app.data

import com.focuscoin.app.domain.Clock
import com.focuscoin.app.domain.Websites
import com.focuscoin.app.domain.WriteResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Result of adding a website to a profile's list (SPEC 12.2, 12.7, 13.3). */
sealed interface AddSiteResult {
    data class Added(val domain: String) : AddSiteResult
    data object Invalid : AddSiteResult
    data class Duplicate(val domain: String) : AddSiteResult

    /** The profile does not exist (for example it was deleted while the screen was open). */
    data object NoProfile : AddSiteResult
}

/** Each profile's website list (SPEC 12.2, 13.3), mirrored in memory for the accessibility service. */
class BlockedSiteRepository(
    private val dao: BlockedSiteDao,
    private val profileDao: ProfileDao,
    private val sessions: SessionRepository,
    private val clock: Clock,
    private val changes: StateChanges = StateChanges(),
) {
    private val lock = Any()
    private val _byProfile = MutableStateFlow<Map<Long, Set<String>>>(emptyMap())
    private val _union = MutableStateFlow<Set<String>>(emptySet())

    /** Blocked domains per profile id, readable synchronously. Call [load] once at process start. */
    val domainsByProfile: StateFlow<Map<Long, Set<String>>> = _byProfile

    /** Blocked domains over all profiles. */
    val blockedDomains: StateFlow<Set<String>> = _union

    /** Every blocked site of every profile, alphabetical by domain. */
    val sites: Flow<List<BlockedSite>> = dao.observeAll()

    fun domainsOf(profileId: Long): Set<String> = _byProfile.value[profileId].orEmpty()

    fun domainsFlow(profileId: Long): Flow<Set<String>> =
        _byProfile.map { it[profileId].orEmpty() }.distinctUntilChanged()

    suspend fun load() {
        val rows = dao.getAll()
        publish { rows.groupBy({ it.profileId }, { it.domain }).mapValues { (_, v) -> v.toSet() } }
    }

    /** Allowed while LOCKED (R14). [input] is what the user typed; it is stored as [Websites.normalize] gives it. */
    suspend fun add(profileId: Long, input: String): AddSiteResult {
        val domain = Websites.normalize(input) ?: return AddSiteResult.Invalid
        if (domain in domainsOf(profileId)) return AddSiteResult.Duplicate(domain)
        if (profileDao.findById(profileId) == null) return AddSiteResult.NoProfile
        dao.insert(BlockedSite(profileId, domain, clock.now()))
        publish { it + (profileId to (it[profileId].orEmpty() + domain)) }
        return AddSiteResult.Added(domain)
    }

    /** R14: refused while that profile is LOCKED; other profiles do not matter. */
    suspend fun remove(profileId: Long, domain: String): WriteResult {
        if (sessions.isLocked(profileId)) return WriteResult.SESSION_ACTIVE
        if (domain !in domainsOf(profileId)) return WriteResult.NOT_FOUND
        dao.delete(profileId, domain)
        publish { it + (profileId to (it[profileId].orEmpty() - domain)) }
        return WriteResult.OK
    }

    /** Deletes a profile's rows; called inside [ProfileRepository.delete]'s transaction. */
    internal suspend fun deleteRowsInTransaction(profileId: Long) = dao.deleteByProfile(profileId)

    /** Drops a deleted profile's list from memory, after [deleteRowsInTransaction] committed. */
    internal fun forgetProfile(profileId: Long) = publish { it - profileId }

    private fun publish(change: (Map<Long, Set<String>>) -> Map<Long, Set<String>>) {
        synchronized(lock) {
            val next = change(_byProfile.value).filterValues { it.isNotEmpty() }
            _byProfile.value = next
            _union.value = next.values.flatten().toSet()
        }
        changes.fire()
    }
}
