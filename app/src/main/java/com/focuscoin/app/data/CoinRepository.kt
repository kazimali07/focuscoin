package com.focuscoin.app.data

import com.focuscoin.app.domain.Clock
import com.focuscoin.app.domain.WriteResult
import com.focuscoin.app.nfc.TagUid
import kotlinx.coroutines.flow.Flow

/** [coin] is the saved coin for OK, the existing coin for DUPLICATE, and null otherwise. */
data class AddCoinResult(val result: WriteResult, val coin: Coin?)

class CoinRepository(
    private val dao: CoinDao,
    private val profileDao: ProfileDao,
    private val profiles: ProfileRepository,
    private val sessions: SessionRepository,
    private val transactor: Transactor,
    private val clock: Clock,
) {
    /** Coins of every profile, oldest first. */
    val coins: Flow<List<Coin>> = dao.observeAll()

    suspend fun findByUid(uidHex: String): Coin? {
        val uid = TagUid.normalize(uidHex) ?: return null
        return dao.findByUid(uid)
    }

    /**
     * Adds a coin to the existing profile [profileId]. R6: SESSION_ACTIVE while that profile is LOCKED
     * (another profile being LOCKED does not matter). NOT_FOUND for a bad UID or a missing profile,
     * INVALID_NAME, or DUPLICATE (carrying the existing coin).
     */
    suspend fun add(uidHex: String, name: String, launchRecordWritten: Boolean, profileId: Long): AddCoinResult {
        if (sessions.isLocked(profileId)) return AddCoinResult(WriteResult.SESSION_ACTIVE, null)
        val uid = TagUid.normalize(uidHex) ?: return AddCoinResult(WriteResult.NOT_FOUND, null)
        val cleaned = cleanName(name) ?: return AddCoinResult(WriteResult.INVALID_NAME, null)
        dao.findByUid(uid)?.let { return AddCoinResult(WriteResult.DUPLICATE, it) }
        if (profileDao.findById(profileId) == null) return AddCoinResult(WriteResult.NOT_FOUND, null)
        val draft = Coin(uidHex = uid, name = cleaned, createdAt = clock.now(), launchRecordWritten = launchRecordWritten, profileId = profileId)
        val id = dao.insert(draft)
        if (id <= 0) return AddCoinResult(WriteResult.DUPLICATE, dao.findByUid(uid))
        return AddCoinResult(WriteResult.OK, draft.copy(id = id))
    }

    /**
     * R15 / SPEC 13.5 add-coin step 3 "New profile": creates the profile [profileName] and the coin in it
     * in one transaction. NOT_FOUND for a bad UID, INVALID_NAME (coin name), INVALID_PROFILE_NAME,
     * DUPLICATE_PROFILE_NAME, or DUPLICATE (UID already registered, carrying that coin). The new
     * profile's id is the returned coin's [Coin.profileId].
     */
    suspend fun addToNewProfile(uidHex: String, name: String, launchRecordWritten: Boolean, profileName: String): AddCoinResult {
        val uid = TagUid.normalize(uidHex) ?: return AddCoinResult(WriteResult.NOT_FOUND, null)
        val cleaned = cleanName(name) ?: return AddCoinResult(WriteResult.INVALID_NAME, null)
        val nameCheck = profiles.checkName(profileName)
        if (nameCheck != WriteResult.OK) return AddCoinResult(nameCheck, null)
        dao.findByUid(uid)?.let { return AddCoinResult(WriteResult.DUPLICATE, it) }
        val saved = try {
            transactor.inTransaction {
                val profileId = profiles.insertInTransaction(profileName)
                val draft = Coin(uidHex = uid, name = cleaned, createdAt = clock.now(), launchRecordWritten = launchRecordWritten, profileId = profileId)
                val id = dao.insert(draft)
                // A coin with this UID appeared since the check: abandon the new profile with it.
                if (id <= 0) throw DuplicateUid()
                draft.copy(id = id)
            }
        } catch (e: DuplicateUid) {
            return AddCoinResult(WriteResult.DUPLICATE, dao.findByUid(uid))
        }
        profiles.reload()
        return AddCoinResult(WriteResult.OK, saved)
    }

    /** Allowed while LOCKED. */
    suspend fun rename(id: Long, name: String): WriteResult {
        val cleaned = cleanName(name) ?: return WriteResult.INVALID_NAME
        return if (dao.rename(id, cleaned) > 0) WriteResult.OK else WriteResult.NOT_FOUND
    }

    /** R6: refused while the coin's profile is LOCKED. */
    suspend fun delete(id: Long): WriteResult {
        val coin = dao.findById(id) ?: return WriteResult.NOT_FOUND
        if (sessions.isLocked(coin.profileId)) return WriteResult.SESSION_ACTIVE
        return if (dao.delete(id) > 0) WriteResult.OK else WriteResult.NOT_FOUND
    }

    suspend fun markUsed(id: Long, at: Long) {
        dao.markUsed(id, at)
    }

    private class DuplicateUid : RuntimeException()

    companion object {
        const val MAX_NAME_LENGTH = 24

        /** Trimmed name, or null if blank or longer than [MAX_NAME_LENGTH]. */
        fun cleanName(name: String): String? =
            name.trim().takeIf { it.isNotEmpty() && it.length <= MAX_NAME_LENGTH }
    }
}
