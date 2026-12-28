package com.focuscoin.app.data

import com.focuscoin.app.domain.Clock
import com.focuscoin.app.domain.WriteResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Each profile's app block list (SPEC 13.3), mirrored in memory for the accessibility service. */
class BlockedAppRepository(
    private val dao: BlockedAppDao,
    private val profileDao: ProfileDao,
    private val sessions: SessionRepository,
    private val clock: Clock,
    private val changes: StateChanges = StateChanges(),
) {
    private val lock = Any()
    private val _byProfile = MutableStateFlow<Map<Long, Set<String>>>(emptyMap())
    private val _union = MutableStateFlow<Set<String>>(emptySet())

    /** Blocked package names per profile id, readable synchronously. Call [load] once at process start. */
    val packagesByProfile: StateFlow<Map<Long, Set<String>>> = _byProfile

    /** Blocked package names over all profiles (the Home blocked-apps row, SPEC 13.5). */
    val blockedPackages: StateFlow<Set<String>> = _union

    /** Every blocked app of every profile, oldest first. */
    val apps: Flow<List<BlockedApp>> = dao.observeAll()

    fun packagesOf(profileId: Long): Set<String> = _byProfile.value[profileId].orEmpty()

    fun packagesFlow(profileId: Long): Flow<Set<String>> =
        _byProfile.map { it[profileId].orEmpty() }.distinctUntilChanged()

    suspend fun load() {
        val rows = dao.getAll()
        publish { rows.groupBy({ it.profileId }, { it.packageName }).mapValues { (_, v) -> v.toSet() } }
    }

    /** Allowed while LOCKED (R6). NOT_FOUND when the profile does not exist. */
    suspend fun add(profileId: Long, packageName: String): WriteResult {
        if (packageName in packagesOf(profileId)) return WriteResult.DUPLICATE
        if (profileDao.findById(profileId) == null) return WriteResult.NOT_FOUND
        dao.insert(BlockedApp(profileId, packageName, clock.now()))
        publish { it + (profileId to (it[profileId].orEmpty() + packageName)) }
        return WriteResult.OK
    }

    /** R6: refused while that profile is LOCKED; other profiles do not matter. */
    suspend fun remove(profileId: Long, packageName: String): WriteResult {
        if (sessions.isLocked(profileId)) return WriteResult.SESSION_ACTIVE
        if (packageName !in packagesOf(profileId)) return WriteResult.NOT_FOUND
        dao.delete(profileId, packageName)
        publish { it + (profileId to (it[profileId].orEmpty() - packageName)) }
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
