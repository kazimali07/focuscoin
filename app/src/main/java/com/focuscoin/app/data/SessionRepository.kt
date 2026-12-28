package com.focuscoin.app.data

import com.focuscoin.app.domain.Clock
import com.focuscoin.app.domain.EmergencyPolicy
import com.focuscoin.app.domain.EmergencyStatus
import com.focuscoin.app.domain.EndReason
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Owns session state (SPEC 13.2 R1): each profile is LOCKED exactly while it has one open session.
 * Open sessions are mirrored in memory so the accessibility service can read them synchronously;
 * call [load] once at process start.
 */
class SessionRepository(
    private val dao: SessionDao,
    private val profileDao: ProfileDao,
    private val clock: Clock,
    private val changes: StateChanges = StateChanges(),
) {
    private val mutex = Mutex()
    private val _active = MutableStateFlow<List<Session>>(emptyList())

    /** Open sessions, one per LOCKED profile, in profile order. Empty when no profile is locked. */
    val activeSessions: StateFlow<List<Session>> = _active

    /** All sessions of every profile (including deleted ones), newest first. */
    val sessions: Flow<List<Session>> = dao.observeAll()

    /** Emergency allowance for the current month, for the whole phone, re-emitted whenever sessions change. */
    val emergencyStatus: Flow<EmergencyStatus> =
        sessions.map { EmergencyPolicy.status(it, clock.now(), clock.zone()) }

    /** "Any locked": at least one profile is LOCKED. */
    val anyLocked: Boolean get() = _active.value.isNotEmpty()

    /** The open session of [profileId], or null when that profile is IDLE. */
    fun activeFor(profileId: Long): Session? = _active.value.firstOrNull { it.profileId == profileId }

    fun isLocked(profileId: Long): Boolean = activeFor(profileId) != null

    /** Whether [profileId] is LOCKED, re-emitted when that changes. */
    fun lockedFlow(profileId: Long): Flow<Boolean> =
        _active.map { list -> list.any { it.profileId == profileId } }.distinctUntilChanged()

    suspend fun load() {
        mutex.withLock {
            // R1 allows one open session per profile; should a file ever hold more, the newest wins.
            _active.value = dao.getActive().groupBy { it.profileId }.map { (_, list) -> list.maxBy { it.startedAt } }
                .sortedBy { it.profileId }
        }
        changes.fire()
    }

    /** Starts a session for [profileId]; null if that profile is already LOCKED or does not exist. */
    suspend fun start(profileId: Long, startCoinId: Long?): Session? {
        val saved = mutex.withLock {
            if (isLocked(profileId)) return null
            val profile = profileDao.findById(profileId) ?: return null
            val draft = Session(startedAt = clock.now(), startCoinId = startCoinId, profileId = profileId, profileName = profile.name)
            val saved = draft.copy(id = dao.insert(draft))
            _active.value = (_active.value + saved).sortedBy { it.profileId }
            saved
        }
        changes.fire()
        return saved
    }

    /** Ends the open session of [profileId]; null if that profile was IDLE. */
    suspend fun end(profileId: Long, reason: EndReason, endCoinId: Long?): Session? {
        val ended = mutex.withLock {
            val current = activeFor(profileId) ?: return null
            val at = clock.now()
            dao.end(current.id, at, reason, endCoinId)
            _active.value = _active.value.filterNot { it.id == current.id }
            current.copy(endedAt = at, endReason = reason, endCoinId = endCoinId)
        }
        changes.fire()
        return ended
    }

    /**
     * R8: ends the session of exactly [profileId] with EMERGENCY. Refused (false) unless that profile is
     * LOCKED, allows emergency unlock and the phone has allowance left this month.
     */
    suspend fun emergencyUnlock(profileId: Long): Boolean {
        val ended = mutex.withLock {
            val current = activeFor(profileId) ?: return false
            val allow = profileDao.findById(profileId)?.allowEmergency ?: false
            val status = EmergencyPolicy.status(sessions.first(), clock.now(), clock.zone())
            if (!EmergencyPolicy.canUnlock(locked = true, allowEmergency = allow, status = status)) return false
            dao.end(current.id, clock.now(), EndReason.EMERGENCY, null)
            _active.value = _active.value.filterNot { it.id == current.id }
            true
        }
        changes.fire()
        return ended
    }

    /** Counts one newly shown block screen against the open session of each of [profileIds] (SPEC 13.2 R7). */
    suspend fun recordBlockedAttempt(profileIds: Collection<Long>) = mutex.withLock {
        val ids = profileIds.toSet()
        val updated = _active.value.map { s ->
            if (s.profileId in ids) {
                dao.incrementBlockedAttempts(s.id)
                s.copy(blockedAttempts = s.blockedAttempts + 1)
            } else {
                s
            }
        }
        _active.value = updated
    }
}
