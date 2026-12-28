package com.focuscoin.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focuscoin.app.domain.EndReason
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY id ASC")
    suspend fun getAll(): List<Profile>

    @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): Profile?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(profile: Profile): Long

    @Query("UPDATE profiles SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String): Int

    @Query("UPDATE profiles SET allowEmergency = :allow WHERE id = :id")
    suspend fun setAllowEmergency(id: Long, allow: Boolean): Int

    @Query("UPDATE profiles SET blockAdult = :on WHERE id = :id")
    suspend fun setBlockAdult(id: Long, on: Boolean): Int

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: Long): Int
}

@Dao
interface CoinDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(coin: Coin): Long

    @Query("SELECT * FROM coins ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<Coin>>

    @Query("SELECT * FROM coins WHERE uidHex = :uidHex LIMIT 1")
    suspend fun findByUid(uidHex: String): Coin?

    @Query("SELECT * FROM coins WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): Coin?

    @Query("SELECT COUNT(*) FROM coins")
    suspend fun count(): Int

    @Query("UPDATE coins SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String): Int

    @Query("UPDATE coins SET lastUsedAt = :at WHERE id = :id")
    suspend fun markUsed(id: Long, at: Long): Int

    @Query("DELETE FROM coins WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("DELETE FROM coins WHERE profileId = :profileId")
    suspend fun deleteByProfile(profileId: Long): Int
}

@Dao
interface BlockedAppDao {
    @Query("SELECT * FROM blocked_apps ORDER BY addedAt ASC, packageName ASC")
    fun observeAll(): Flow<List<BlockedApp>>

    @Query("SELECT * FROM blocked_apps")
    suspend fun getAll(): List<BlockedApp>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(app: BlockedApp): Long

    @Query("DELETE FROM blocked_apps WHERE profileId = :profileId AND packageName = :packageName")
    suspend fun delete(profileId: Long, packageName: String): Int

    @Query("DELETE FROM blocked_apps WHERE profileId = :profileId")
    suspend fun deleteByProfile(profileId: Long): Int
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY startedAt DESC, id DESC")
    fun observeAll(): Flow<List<Session>>

    /** Open sessions (R1: at most one per profile). */
    @Query("SELECT * FROM sessions WHERE endedAt IS NULL ORDER BY profileId ASC, startedAt DESC")
    suspend fun getActive(): List<Session>

    @Insert
    suspend fun insert(session: Session): Long

    @Query("UPDATE sessions SET endedAt = :endedAt, endReason = :reason, endCoinId = :endCoinId WHERE id = :id AND endedAt IS NULL")
    suspend fun end(id: Long, endedAt: Long, reason: EndReason, endCoinId: Long?): Int

    @Query("UPDATE sessions SET blockedAttempts = blockedAttempts + 1 WHERE id = :id")
    suspend fun incrementBlockedAttempts(id: Long): Int

    /** Rewrites the copied name on every session of a renamed profile (SPEC 13.3). */
    @Query("UPDATE sessions SET profileName = :name WHERE profileId = :profileId")
    suspend fun renameProfile(profileId: Long, name: String): Int
}

@Dao
interface BlockedSiteDao {
    @Query("SELECT * FROM blocked_sites ORDER BY domain ASC")
    fun observeAll(): Flow<List<BlockedSite>>

    @Query("SELECT * FROM blocked_sites")
    suspend fun getAll(): List<BlockedSite>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(site: BlockedSite): Long

    @Query("DELETE FROM blocked_sites WHERE profileId = :profileId AND domain = :domain")
    suspend fun delete(profileId: Long, domain: String): Int

    @Query("DELETE FROM blocked_sites WHERE profileId = :profileId")
    suspend fun deleteByProfile(profileId: Long): Int
}
