package com.focuscoin.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.focuscoin.app.domain.EndReason

/**
 * A profile owns coins, a block list and its own session (SPEC 13.1, 13.3). Order is always by [id].
 * [retiredSwitch] is unused: a switch removed after v1.3 kept its state in this column. The column stays
 * so the version-4 table is unchanged and every build that uses it can open the same database (SPEC 14).
 */
@Entity(tableName = "profiles")
data class Profile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val allowEmergency: Boolean = true,
    val createdAt: Long,
    @ColumnInfo(name = "blockAdult", defaultValue = "0") val retiredSwitch: Boolean = false,
)

/** [profileId] refers to [Profile.id]; there are no SQL foreign keys (SPEC 13.3). */
@Entity(tableName = "coins", indices = [Index(value = ["uidHex"], unique = true)])
data class Coin(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uidHex: String,
    val name: String,
    val createdAt: Long,
    val lastUsedAt: Long? = null,
    val launchRecordWritten: Boolean = false,
    val profileId: Long,
)

@Entity(tableName = "blocked_apps", primaryKeys = ["profileId", "packageName"])
data class BlockedApp(
    val profileId: Long,
    val packageName: String,
    val addedAt: Long,
)

/**
 * [profileName] is copied in when the session starts and rewritten when that profile is renamed, so
 * History can show it after the profile is deleted (SPEC 13.3).
 */
@Entity(tableName = "sessions")
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val endReason: EndReason? = null,
    val startCoinId: Long? = null,
    val endCoinId: Long? = null,
    val blockedAttempts: Int = 0,
    val profileId: Long,
    val profileName: String,
)

@Entity(tableName = "blocked_sites", primaryKeys = ["profileId", "domain"])
data class BlockedSite(
    val profileId: Long,
    val domain: String,
    val addedAt: Long,
)
