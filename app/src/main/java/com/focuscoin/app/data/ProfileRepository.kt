package com.focuscoin.app.data

import com.focuscoin.app.domain.Clock
import com.focuscoin.app.domain.Profiles
import com.focuscoin.app.domain.WriteResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull

/**
 * Profiles (SPEC 13.2 R6, R14, R15; 13.3), mirrored in memory in profile order. Call [load] once at
 * process start. A profile is only ever created together with its first coin, by
 * [CoinRepository.addToNewProfile].
 */
class ProfileRepository(
    private val dao: ProfileDao,
    private val coinDao: CoinDao,
    private val sessionDao: SessionDao,
    private val sessions: SessionRepository,
    private val apps: BlockedAppRepository,
    private val sites: BlockedSiteRepository,
    private val transactor: Transactor,
    private val clock: Clock,
    private val changes: StateChanges = StateChanges(),
) {
    private val _profiles = MutableStateFlow<List<Profile>>(emptyList())

    /** Every profile, ordered by id. Never empty after [load]. */
    val profiles: StateFlow<List<Profile>> = _profiles

    /** The first profile (lowest id), re-emitted when it changes. */
    val firstProfile: Flow<Profile> = _profiles.mapNotNull { it.firstOrNull() }.distinctUntilChanged()

    fun find(id: Long): Profile? = _profiles.value.firstOrNull { it.id == id }

    /** The first profile, or null before [load]. */
    fun first(): Profile? = _profiles.value.firstOrNull()

    /** "Multi-profile" (SPEC 13.1): two or more profiles. */
    val isMultiProfile: Boolean get() = _profiles.value.size >= 2

    suspend fun load() {
        _profiles.value = dao.getAll()
        changes.fire()
    }

    /**
     * Checks a name for a new or renamed profile: OK, INVALID_PROFILE_NAME (blank or longer than
     * [Profiles.MAX_NAME_LENGTH] after trimming) or DUPLICATE_PROFILE_NAME (another profile, other than
     * [exceptId], has it ignoring case).
     */
    suspend fun checkName(name: String, exceptId: Long? = null): WriteResult {
        val cleaned = Profiles.cleanName(name) ?: return WriteResult.INVALID_PROFILE_NAME
        val taken = dao.getAll().any { it.id != exceptId && Profiles.sameName(it.name, cleaned) }
        return if (taken) WriteResult.DUPLICATE_PROFILE_NAME else WriteResult.OK
    }

    /** Inserts a profile; call inside the caller's transaction after [checkName]. Returns the new id. */
    internal suspend fun insertInTransaction(name: String): Long =
        dao.insert(Profile(name = Profiles.cleanName(name) ?: name.trim(), allowEmergency = true, createdAt = clock.now()))

    /**
     * R15: renames [id] (allowed while LOCKED) and rewrites the name on all of its sessions in the same
     * transaction. NOT_FOUND, INVALID_PROFILE_NAME or DUPLICATE_PROFILE_NAME otherwise.
     */
    suspend fun rename(id: Long, name: String): WriteResult {
        if (dao.findById(id) == null) return WriteResult.NOT_FOUND
        val check = checkName(name, exceptId = id)
        if (check != WriteResult.OK) return check
        val cleaned = Profiles.cleanName(name)!!
        transactor.inTransaction {
            dao.rename(id, cleaned)
            sessionDao.renameProfile(id, cleaned)
        }
        _profiles.value = dao.getAll()
        sessions.load()
        return WriteResult.OK
    }

    /** R6/R14: turning the switch on is refused (SESSION_ACTIVE) while [id] is LOCKED; turning it off is always allowed. */
    suspend fun setAllowEmergency(id: Long, allow: Boolean): WriteResult {
        if (allow && sessions.isLocked(id)) return WriteResult.SESSION_ACTIVE
        if (dao.setAllowEmergency(id, allow) == 0) return WriteResult.NOT_FOUND
        _profiles.value = dao.getAll()
        changes.fire()
        return WriteResult.OK
    }

    /**
     * SPEC 14.1 R6/R14: the "Block adult sites" switch. Turning it off is refused (SESSION_ACTIVE) while
     * [id] is LOCKED; turning it on is always allowed. NOT_FOUND for a missing profile.
     */
    suspend fun setBlockAdult(id: Long, on: Boolean): WriteResult {
        if (!on && sessions.isLocked(id)) return WriteResult.SESSION_ACTIVE
        if (dao.setBlockAdult(id, on) == 0) return WriteResult.NOT_FOUND
        _profiles.value = dao.getAll()
        changes.fire()
        return WriteResult.OK
    }

    /** Whether any profile has "Block adult sites" on (SPEC 14.2: the list is loaded then). */
    val anyBlockAdult: Boolean get() = _profiles.value.any { it.blockAdult }

    /**
     * R15: deletes [id] with its coins, blocked apps and blocked sites in one transaction; its finished
     * sessions stay. Refused with ONLY_PROFILE for the only profile and SESSION_ACTIVE while it is LOCKED.
     */
    suspend fun delete(id: Long): WriteResult {
        val all = dao.getAll()
        if (all.none { it.id == id }) return WriteResult.NOT_FOUND
        if (all.size <= 1) return WriteResult.ONLY_PROFILE
        if (sessions.isLocked(id)) return WriteResult.SESSION_ACTIVE
        transactor.inTransaction {
            coinDao.deleteByProfile(id)
            apps.deleteRowsInTransaction(id)
            sites.deleteRowsInTransaction(id)
            dao.delete(id)
        }
        apps.forgetProfile(id)
        sites.forgetProfile(id)
        _profiles.value = dao.getAll()
        changes.fire()
        return WriteResult.OK
    }

    /** Re-reads profiles after a profile was created in another repository's transaction. */
    internal suspend fun reload() = load()
}
