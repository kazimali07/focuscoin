package com.focuscoin.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.focuscoin.app.domain.Profiles
import com.focuscoin.app.domain.Websites

@Database(
    entities = [Profile::class, Coin::class, BlockedApp::class, Session::class, BlockedSite::class],
    version = 4,
    exportSchema = false,
)
abstract class FocusCoinDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun coinDao(): CoinDao
    abstract fun blockedAppDao(): BlockedAppDao
    abstract fun sessionDao(): SessionDao
    abstract fun blockedSiteDao(): BlockedSiteDao

    companion object {
        const val NAME = "focuscoin.db"

        /**
         * v1.0 -> v1.1 (SPEC 12.2): adds the website list with the default sites. Every existing row is
         * kept. There is deliberately no destructive fallback anywhere: installed copies hold real data.
         * Written against the version-2 table, which has no profile column.
         */
        fun migration1To2(now: () -> Long): Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `blocked_sites` (`domain` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`domain`))",
                )
                val addedAt = now()
                Websites.DEFAULT_SITES.forEach { domain ->
                    db.execSQL("INSERT OR IGNORE INTO `blocked_sites` (`domain`, `addedAt`) VALUES (?, ?)", arrayOf<Any>(domain, addedAt))
                }
            }
        }

        /**
         * v1.1 -> v1.2 (SPEC 13.3): adds profiles. Profile 1 "Focus" is created and every existing coin,
         * blocked app, blocked site and session moves into it; an open session stays open. The two tables
         * whose primary key gains `profileId` are rebuilt (create new, copy, drop, rename); the others get
         * a column. Nothing is dropped without being copied first.
         */
        fun migration2To3(now: () -> Long): Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val first = Profiles.FIRST_ID
                db.execSQL(CREATE_PROFILES)
                db.execSQL(
                    "INSERT INTO `profiles` (`id`, `name`, `allowEmergency`, `createdAt`) VALUES (?, ?, 1, ?)",
                    arrayOf<Any>(first, Profiles.FIRST_NAME, now()),
                )

                db.execSQL("ALTER TABLE `coins` ADD COLUMN `profileId` INTEGER NOT NULL DEFAULT $first")
                db.execSQL("UPDATE `coins` SET `profileId` = ?", arrayOf<Any>(first))

                db.execSQL(CREATE_BLOCKED_APPS.replace("`blocked_apps`", "`blocked_apps_new`"))
                db.execSQL(
                    "INSERT INTO `blocked_apps_new` (`profileId`, `packageName`, `addedAt`) " +
                        "SELECT ?, `packageName`, `addedAt` FROM `blocked_apps`",
                    arrayOf<Any>(first),
                )
                db.execSQL("DROP TABLE `blocked_apps`")
                db.execSQL("ALTER TABLE `blocked_apps_new` RENAME TO `blocked_apps`")

                db.execSQL(CREATE_BLOCKED_SITES.replace("`blocked_sites`", "`blocked_sites_new`"))
                db.execSQL(
                    "INSERT INTO `blocked_sites_new` (`profileId`, `domain`, `addedAt`) " +
                        "SELECT ?, `domain`, `addedAt` FROM `blocked_sites`",
                    arrayOf<Any>(first),
                )
                db.execSQL("DROP TABLE `blocked_sites`")
                db.execSQL("ALTER TABLE `blocked_sites_new` RENAME TO `blocked_sites`")

                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `profileId` INTEGER NOT NULL DEFAULT $first")
                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `profileName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE `sessions` SET `profileId` = ?, `profileName` = ?", arrayOf<Any>(first, Profiles.FIRST_NAME))
            }
        }

        /**
         * v1.2 -> v1.3 (SPEC 14.3): adds the "Block adult sites" switch and turns it on for every existing
         * profile, because the update was meant to turn it on for the existing profiles. Only a column is added; no row or table
         * is dropped, and an open session stays open. A fresh install and later profiles start with it off.
         */
        val migration3To4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `profiles` ADD COLUMN `blockAdult` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `profiles` SET `blockAdult` = 1")
            }
        }

        /** Fresh install (SPEC 13.3, 14.3): profile 1 "Focus" with the default sites and `blockAdult` off. */
        fun seedCallback(now: () -> Long): Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                val at = now()
                db.execSQL(
                    "INSERT OR IGNORE INTO `profiles` (`id`, `name`, `allowEmergency`, `createdAt`) VALUES (?, ?, 1, ?)",
                    arrayOf<Any>(Profiles.FIRST_ID, Profiles.FIRST_NAME, at),
                )
                Websites.DEFAULT_SITES.forEach { domain ->
                    db.execSQL(
                        "INSERT OR IGNORE INTO `blocked_sites` (`profileId`, `domain`, `addedAt`) VALUES (?, ?, ?)",
                        arrayOf<Any>(Profiles.FIRST_ID, domain, at),
                    )
                }
            }
        }

        // Identical to what Room generated for version 3 (checked by Room's own validation in DatabaseMigrationTest).
        // migration2To3 must keep creating the version-3 profiles table; migration3To4 then adds `blockAdult`.
        private const val CREATE_PROFILES =
            "CREATE TABLE IF NOT EXISTS `profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`allowEmergency` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
        private const val CREATE_BLOCKED_APPS =
            "CREATE TABLE IF NOT EXISTS `blocked_apps` (`profileId` INTEGER NOT NULL, `packageName` TEXT NOT NULL, " +
                "`addedAt` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `packageName`))"
        private const val CREATE_BLOCKED_SITES =
            "CREATE TABLE IF NOT EXISTS `blocked_sites` (`profileId` INTEGER NOT NULL, `domain` TEXT NOT NULL, " +
                "`addedAt` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `domain`))"
    }
}
