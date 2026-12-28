package com.focuscoin.app.robo

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.focuscoin.app.AppContainer
import com.focuscoin.app.data.AddSiteResult
import com.focuscoin.app.domain.WriteResult
import com.focuscoin.app.data.BlockedApp
import com.focuscoin.app.data.BlockedSite
import com.focuscoin.app.data.Coin
import com.focuscoin.app.data.FocusCoinDatabase
import com.focuscoin.app.data.Profile
import com.focuscoin.app.data.Session
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.Profiles
import com.focuscoin.app.domain.Websites
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * SPEC 12.2 and 13.3: installed v1.0 and v1.1 databases are migrated in place, keeping every row, and a
 * fresh database starts with profile "Focus" and the default sites. The 1 -> 3 and 2 -> 3 cases open the
 * file through the real [AppContainer], so Room's own schema validation checks the migrated tables.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DatabaseMigrationTest {
    private val app get() = RoboSupport.app

    /** Builds a database file at [version] from [schema] exactly as that FocusCoin release created it. */
    private fun createDatabase(version: Int, schema: List<String>, fill: (SupportSQLiteDatabase) -> Unit) {
        // The app's own container already opened (and created) a current database at start; replace it.
        RoboSupport.container.database.close()
        app.deleteDatabase(FocusCoinDatabase.NAME)
        val config = SupportSQLiteOpenHelper.Configuration.builder(app)
            .name(FocusCoinDatabase.NAME)
            .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) = schema.forEach(db::execSQL)
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        try {
            fill(helper.writableDatabase)
        } finally {
            helper.close()
        }
        assertEquals(version, app.openOrCreateDatabase(FocusCoinDatabase.NAME, 0, null).use { it.version })
    }

    /** Opens the database file without Room, for checking a single migration step. */
    private fun <T> withRawDatabase(version: Int = 1, block: (SupportSQLiteDatabase) -> T): T {
        val config = SupportSQLiteOpenHelper.Configuration.builder(app)
            .name(FocusCoinDatabase.NAME)
            .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        try {
            return block(helper.writableDatabase)
        } finally {
            helper.close()
        }
    }

    private fun rows(db: SupportSQLiteDatabase, sql: String): List<List<Any?>> = db.query(sql).use { c ->
        buildList {
            while (c.moveToNext()) {
                add((0 until c.columnCount).map { i -> if (c.isNull(i)) null else c.getString(i) })
            }
        }
    }

    private fun fillVersion1(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT INTO coins (id, uidHex, name, createdAt, lastUsedAt, launchRecordWritten) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any>(1, "04A1B2C3D4E5F6", "Desk coin", 1_700_000_000_000L, 1_700_000_500_000L, 1),
        )
        db.execSQL(
            "INSERT INTO blocked_apps (packageName, addedAt) VALUES (?, ?)",
            arrayOf<Any>("com.google.android.youtube", 1_700_000_100_000L),
        )
        db.execSQL(
            "INSERT INTO sessions (id, startedAt, endedAt, endReason, startCoinId, endCoinId, blockedAttempts) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
            arrayOf<Any>(1, 1_700_000_200_000L, 1_700_003_800_000L, "COIN", 1, 1, 4),
        )
    }

    // ---- 1 -> 2 (SPEC 12.2), the migration step on its own ----

    @Test
    fun migration1To2KeepsEveryRowAndAddsTheDefaultSites() {
        createDatabase(1, V1_SCHEMA, ::fillVersion1)
        withRawDatabase { db ->
            FocusCoinDatabase.migration1To2 { 1_700_009_000_000L }.migrate(db)
            assertEquals(
                listOf(listOf("1", "04A1B2C3D4E5F6", "Desk coin", "1700000000000", "1700000500000", "1")),
                rows(db, "SELECT id, uidHex, name, createdAt, lastUsedAt, launchRecordWritten FROM coins"),
            )
            assertEquals(listOf(listOf("com.google.android.youtube", "1700000100000")), rows(db, "SELECT packageName, addedAt FROM blocked_apps"))
            assertEquals(
                listOf(listOf("1", "1700000200000", "1700003800000", "COIN", "1", "1", "4")),
                rows(db, "SELECT id, startedAt, endedAt, endReason, startCoinId, endCoinId, blockedAttempts FROM sessions"),
            )
            assertEquals(Websites.DEFAULT_SITES.sorted(), rows(db, "SELECT domain FROM blocked_sites ORDER BY domain").map { it[0] })
            // The table it creates is the version-2 table Room generated for FocusCoin 1.1.0.
            assertEquals(
                V2_SCHEMA.single { "`blocked_sites`" in it }.replace("CREATE TABLE IF NOT EXISTS", "CREATE TABLE"),
                rows(db, "SELECT sql FROM sqlite_master WHERE name = 'blocked_sites'").single()[0],
            )
        }
    }

    @Test
    fun migration1To2KeepsAnActiveSessionLocked() {
        createDatabase(1, V1_SCHEMA) { db ->
            db.execSQL(
                "INSERT INTO sessions (id, startedAt, endedAt, endReason, startCoinId, endCoinId, blockedAttempts) " +
                    "VALUES (7, 1700000200000, NULL, NULL, NULL, NULL, 2)",
            )
        }
        withRawDatabase { db ->
            FocusCoinDatabase.migration1To2 { 1_700_009_000_000L }.migrate(db)
            assertEquals(
                listOf(listOf("7", "1700000200000", null, "2")),
                rows(db, "SELECT id, startedAt, endedAt, blockedAttempts FROM sessions"),
            )
        }
    }

    // ---- 1 -> 3 through both migrations and Room's validation ----

    @Test
    fun migration1To3KeepsEveryRowInProfileFocusWithTheDefaultSites() {
        createDatabase(1, V1_SCHEMA, ::fillVersion1)
        val container = AppContainer(app)
        val db = container.database
        try {
            runBlocking {
                assertEquals(listOf(Profiles.FIRST_NAME), db.profileDao().getAll().map { it.name })
                assertEquals(
                    listOf(Coin(1, "04A1B2C3D4E5F6", "Desk coin", 1_700_000_000_000L, 1_700_000_500_000L, true, profileId = 1)),
                    db.coinDao().observeAll().first(),
                )
                assertEquals(listOf(BlockedApp(1, "com.google.android.youtube", 1_700_000_100_000L)), db.blockedAppDao().getAll())
                assertEquals(
                    listOf(Session(1, 1_700_000_200_000L, 1_700_003_800_000L, EndReason.COIN, 1, 1, 4, profileId = 1, profileName = "Focus")),
                    db.sessionDao().observeAll().first(),
                )
                assertEquals(Websites.DEFAULT_SITES.toSet(), db.blockedSiteDao().getAll().filter { it.profileId == 1L }.map { it.domain }.toSet())
            }
            assertEquals(mapOf(1L to Websites.DEFAULT_SITES.toSet()), container.blockedSiteRepository.domainsByProfile.value)
            assertEquals(mapOf(1L to setOf("com.google.android.youtube")), container.blockedAppRepository.packagesByProfile.value)
            assertEquals(4, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    @Test
    fun migration1To3KeepsAnActiveSessionLocked() {
        createDatabase(1, V1_SCHEMA) { db ->
            db.execSQL(
                "INSERT INTO sessions (id, startedAt, endedAt, endReason, startCoinId, endCoinId, blockedAttempts) " +
                    "VALUES (7, 1700000200000, NULL, NULL, NULL, NULL, 2)",
            )
        }
        val container = AppContainer(app)
        try {
            assertEquals(
                Session(7, 1_700_000_200_000L, blockedAttempts = 2, profileId = 1, profileName = "Focus"),
                container.sessionRepository.activeFor(RoboSupport.FOCUS),
            )
        } finally {
            container.database.close()
        }
    }

    // ---- 2 -> 3 (SPEC 13.3) from a real FocusCoin 1.1.0 file ----

    /** A v1.1 database: 1 coin, 2 blocked apps, 2 blocked sites, 2 finished sessions and 1 open session. */
    private fun createFilledVersion2Database() = createDatabase(2, V2_SCHEMA) { db ->
        db.execSQL(
            "INSERT INTO coins (id, uidHex, name, createdAt, lastUsedAt, launchRecordWritten) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any>(3, "04A1B2C3D4E5F6", "Desk coin", 1_700_000_000_000L, 1_700_000_500_000L, 1),
        )
        db.execSQL("INSERT INTO blocked_apps (packageName, addedAt) VALUES (?, ?)", arrayOf<Any>("com.google.android.youtube", 1_700_000_100_000L))
        db.execSQL("INSERT INTO blocked_apps (packageName, addedAt) VALUES (?, ?)", arrayOf<Any>("com.instagram.android", 1_700_000_110_000L))
        db.execSQL("INSERT INTO blocked_sites (domain, addedAt) VALUES (?, ?)", arrayOf<Any>("reddit.com", 1_700_000_120_000L))
        db.execSQL("INSERT INTO blocked_sites (domain, addedAt) VALUES (?, ?)", arrayOf<Any>("youtube.com", 1_700_000_130_000L))
        db.execSQL(
            "INSERT INTO sessions (id, startedAt, endedAt, endReason, startCoinId, endCoinId, blockedAttempts) VALUES (?, ?, ?, ?, ?, ?, ?)",
            arrayOf<Any>(1, 1_700_000_200_000L, 1_700_003_800_000L, "COIN", 3, 3, 4),
        )
        db.execSQL(
            "INSERT INTO sessions (id, startedAt, endedAt, endReason, startCoinId, endCoinId, blockedAttempts) " +
                "VALUES (2, 1700010000000, 1700011000000, 'EMERGENCY', 3, NULL, 1)",
        )
        db.execSQL(
            "INSERT INTO sessions (id, startedAt, endedAt, endReason, startCoinId, endCoinId, blockedAttempts) " +
                "VALUES (5, 1700020000000, NULL, NULL, 3, NULL, 6)",
        )
    }

    @Test
    fun migration2To3KeepsEveryRowInProfileFocusAndTheOpenSessionOpen() {
        createFilledVersion2Database()
        val container = AppContainer(app)
        val db = container.database
        try {
            runBlocking {
                val profiles = db.profileDao().getAll()
                assertEquals(1, profiles.size)
                assertEquals(Profile(1, "Focus", allowEmergency = true, createdAt = profiles.single().createdAt, blockAdult = true), profiles.single())
                assertEquals(
                    listOf(Coin(3, "04A1B2C3D4E5F6", "Desk coin", 1_700_000_000_000L, 1_700_000_500_000L, true, profileId = 1)),
                    db.coinDao().observeAll().first(),
                )
                assertEquals(
                    setOf(BlockedApp(1, "com.google.android.youtube", 1_700_000_100_000L), BlockedApp(1, "com.instagram.android", 1_700_000_110_000L)),
                    db.blockedAppDao().getAll().toSet(),
                )
                assertEquals(
                    setOf(BlockedSite(1, "reddit.com", 1_700_000_120_000L), BlockedSite(1, "youtube.com", 1_700_000_130_000L)),
                    db.blockedSiteDao().getAll().toSet(),
                )
                assertEquals(
                    listOf(
                        Session(5, 1_700_020_000_000L, null, null, 3, null, 6, profileId = 1, profileName = "Focus"),
                        Session(2, 1_700_010_000_000L, 1_700_011_000_000L, EndReason.EMERGENCY, 3, null, 1, profileId = 1, profileName = "Focus"),
                        Session(1, 1_700_000_200_000L, 1_700_003_800_000L, EndReason.COIN, 3, 3, 4, profileId = 1, profileName = "Focus"),
                    ),
                    db.sessionDao().observeAll().first(),
                )
            }
            // The open session is still open, and the blocker sees profile Focus locked with both lists.
            assertEquals(5L, container.sessionRepository.activeFor(RoboSupport.FOCUS)!!.id)
            val block = container.activeBlocks.value.single()
            assertEquals(1L, block.profileId)
            assertEquals("Focus", block.profileName)
            assertEquals(setOf("com.google.android.youtube", "com.instagram.android"), block.apps)
            assertEquals(setOf("reddit.com", "youtube.com"), block.domains)
            assertEquals(1_700_020_000_000L, block.startedAt)
            assertEquals(4, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    @Test
    fun migration2To3KeepsTheRebuiltTablesWorkingWithTheirNewKeys() {
        createFilledVersion2Database()
        val container = AppContainer(app)
        try {
            runBlocking {
                // The same package and domain can now be on a second profile's list.
                val night = container.coinRepository.addToNewProfile("04AABBCCDDEEFF", "Night coin", false, "Night").coin!!.profileId
                assertEquals(2L, night)
                assertEquals(WriteResult.OK, container.blockedAppRepository.add(night, "com.google.android.youtube"))
                assertTrue(container.blockedSiteRepository.add(night, "youtube.com") is AddSiteResult.Added)
                assertEquals(3, container.database.blockedAppDao().getAll().size)
                assertEquals(3, container.database.blockedSiteDao().getAll().size)
            }
        } finally {
            container.database.close()
        }
    }

    // ---- 3 -> 4 (SPEC 14.3) from a real FocusCoin 1.2.0 file ----

    /**
     * A v1.2 database: profiles Focus and Night, a coin each, blocked apps and sites on both, two finished
     * sessions and one open session (Night's).
     */
    private fun createFilledVersion3Database() = createDatabase(3, V3_SCHEMA) { db ->
        db.execSQL("INSERT INTO profiles (id, name, allowEmergency, createdAt) VALUES (1, 'Focus', 1, 1700000000000)")
        db.execSQL("INSERT INTO profiles (id, name, allowEmergency, createdAt) VALUES (2, 'Night', 0, 1700000050000)")
        db.execSQL(
            "INSERT INTO coins (id, uidHex, name, createdAt, lastUsedAt, launchRecordWritten, profileId) VALUES (?, ?, ?, ?, ?, ?, ?)",
            arrayOf<Any>(1, "04A1B2C3D4E5F6", "Desk coin", 1_700_000_000_000L, 1_700_000_500_000L, 1, 1),
        )
        db.execSQL(
            "INSERT INTO coins (id, uidHex, name, createdAt, lastUsedAt, launchRecordWritten, profileId) VALUES (2, '04AABBCCDDEEFF', 'Night coin', 1700000060000, NULL, 0, 2)",
        )
        db.execSQL("INSERT INTO blocked_apps (profileId, packageName, addedAt) VALUES (1, 'com.google.android.youtube', 1700000100000)")
        db.execSQL("INSERT INTO blocked_apps (profileId, packageName, addedAt) VALUES (2, 'com.google.android.youtube', 1700000110000)")
        db.execSQL("INSERT INTO blocked_sites (profileId, domain, addedAt) VALUES (1, 'youtube.com', 1700000120000)")
        db.execSQL("INSERT INTO blocked_sites (profileId, domain, addedAt) VALUES (2, 'example.com', 1700000130000)")
        db.execSQL(
            "INSERT INTO sessions (id, startedAt, endedAt, endReason, startCoinId, endCoinId, blockedAttempts, profileId, profileName) " +
                "VALUES (1, 1700000200000, 1700003800000, 'COIN', 1, 1, 4, 1, 'Focus')",
        )
        db.execSQL(
            "INSERT INTO sessions (id, startedAt, endedAt, endReason, startCoinId, endCoinId, blockedAttempts, profileId, profileName) " +
                "VALUES (2, 1700010000000, 1700011000000, 'EMERGENCY', 1, NULL, 1, 1, 'Focus')",
        )
        db.execSQL(
            "INSERT INTO sessions (id, startedAt, endedAt, endReason, startCoinId, endCoinId, blockedAttempts, profileId, profileName) " +
                "VALUES (3, 1700020000000, NULL, NULL, 2, NULL, 6, 2, 'Night')",
        )
    }

    @Test
    fun migration3To4KeepsEveryRowTurnsAdultSitesOnForBothProfilesAndKeepsTheOpenSessionOpen() {
        createFilledVersion3Database()
        // Opening through the real container runs the migration and Room's own schema validation.
        val container = AppContainer(app)
        val db = container.database
        try {
            runBlocking {
                assertEquals(
                    listOf(
                        Profile(1, "Focus", allowEmergency = true, createdAt = 1_700_000_000_000L, blockAdult = true),
                        Profile(2, "Night", allowEmergency = false, createdAt = 1_700_000_050_000L, blockAdult = true),
                    ),
                    db.profileDao().getAll(),
                )
                assertEquals(
                    listOf(
                        Coin(1, "04A1B2C3D4E5F6", "Desk coin", 1_700_000_000_000L, 1_700_000_500_000L, true, profileId = 1),
                        Coin(2, "04AABBCCDDEEFF", "Night coin", 1_700_000_060_000L, null, false, profileId = 2),
                    ),
                    db.coinDao().observeAll().first(),
                )
                assertEquals(
                    setOf(BlockedApp(1, "com.google.android.youtube", 1_700_000_100_000L), BlockedApp(2, "com.google.android.youtube", 1_700_000_110_000L)),
                    db.blockedAppDao().getAll().toSet(),
                )
                assertEquals(
                    setOf(BlockedSite(1, "youtube.com", 1_700_000_120_000L), BlockedSite(2, "example.com", 1_700_000_130_000L)),
                    db.blockedSiteDao().getAll().toSet(),
                )
                assertEquals(
                    listOf(
                        Session(3, 1_700_020_000_000L, null, null, 2, null, 6, profileId = 2, profileName = "Night"),
                        Session(2, 1_700_010_000_000L, 1_700_011_000_000L, EndReason.EMERGENCY, 1, null, 1, profileId = 1, profileName = "Focus"),
                        Session(1, 1_700_000_200_000L, 1_700_003_800_000L, EndReason.COIN, 1, 1, 4, profileId = 1, profileName = "Focus"),
                    ),
                    db.sessionDao().observeAll().first(),
                )
            }
            // Night's session is still open, and the blocker sees it with adult sites on.
            val block = container.activeBlocks.value.single()
            assertEquals(2L, block.profileId)
            assertTrue(block.adult)
            assertEquals(setOf("example.com"), block.domains)
            assertEquals(4, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    @Test
    fun migration3To4OnlyAddsTheColumn() {
        createFilledVersion3Database()
        withRawDatabase(version = 3) { db ->
            FocusCoinDatabase.migration3To4.migrate(db)
            assertEquals(listOf(listOf("1", "1"), listOf("2", "1")), rows(db, "SELECT id, blockAdult FROM profiles ORDER BY id"))
            assertEquals(listOf("2", "2", "2", "3"), listOf("coins", "blocked_apps", "blocked_sites", "sessions").map { rows(db, "SELECT COUNT(*) FROM $it").single()[0] })
            assertEquals(listOf(listOf("3")), rows(db, "SELECT id FROM sessions WHERE endedAt IS NULL"))
        }
    }

    @Test
    fun freshDatabaseHasAdultSitesOff() {
        val container = RoboSupport.container
        assertEquals(listOf(false), container.profileRepository.profiles.value.map { it.blockAdult })
        assertEquals(listOf(false), runBlocking { container.database.profileDao().getAll() }.map { it.blockAdult })
        assertEquals(4, container.database.openHelper.readableDatabase.version)
    }

    @Test
    fun aProfileCreatedLaterStartsWithAdultSitesOff() {
        val container = RoboSupport.container
        val night = runBlocking { container.coinRepository.addToNewProfile("04AABBCCDDEEFF", "Night coin", false, "Night") }.coin!!.profileId
        assertEquals(false, container.profileRepository.find(night)!!.blockAdult)
    }

    // ---- Fresh install ----

    @Test
    fun freshDatabaseHasTheFourDefaultSites() {
        val container = RoboSupport.container
        assertEquals(Websites.DEFAULT_SITES.toSet(), container.blockedSiteRepository.blockedDomains.value)
        val rows = runBlocking { container.database.blockedSiteDao().getAll() }
        assertEquals(Websites.DEFAULT_SITES.sorted(), rows.map { it.domain }.sorted())
        assertEquals(4, container.database.openHelper.readableDatabase.version)
    }

    @Test
    fun freshDatabaseHasProfileFocusOwningTheFourDefaultSites() {
        val container = RoboSupport.container
        val profiles = container.profileRepository.profiles.value
        assertEquals(listOf(1L to "Focus"), profiles.map { it.id to it.name })
        assertTrue(profiles.single().allowEmergency)
        val rows = runBlocking { container.database.blockedSiteDao().getAll() }
        assertTrue(rows.all { it.profileId == 1L })
        assertEquals(mapOf(1L to Websites.DEFAULT_SITES.toSet()), container.blockedSiteRepository.domainsByProfile.value)
        assertTrue(container.activeBlocks.value.isEmpty())
    }

    private companion object {
        /** Copied verbatim from the Room-generated FocusCoinDatabase_Impl of version 1 (FocusCoin 1.0.0). */
        val V1_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `coins` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uidHex` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastUsedAt` INTEGER, `launchRecordWritten` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_coins_uidHex` ON `coins` (`uidHex`)",
            "CREATE TABLE IF NOT EXISTS `blocked_apps` (`packageName` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`packageName`))",
            "CREATE TABLE IF NOT EXISTS `sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER, `endReason` TEXT, `startCoinId` INTEGER, `endCoinId` INTEGER, `blockedAttempts` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'aa1c373a31d25db14024e982276695f9')",
        )

        /** Copied verbatim from the Room-generated FocusCoinDatabase_Impl of version 2 (FocusCoin 1.1.0). */
        val V2_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `coins` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uidHex` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastUsedAt` INTEGER, `launchRecordWritten` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_coins_uidHex` ON `coins` (`uidHex`)",
            "CREATE TABLE IF NOT EXISTS `blocked_apps` (`packageName` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`packageName`))",
            "CREATE TABLE IF NOT EXISTS `sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER, `endReason` TEXT, `startCoinId` INTEGER, `endCoinId` INTEGER, `blockedAttempts` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `blocked_sites` (`domain` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`domain`))",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '5c88355ba0261318a2a817ca5caca39a')",
        )

        /** Copied verbatim from the Room-generated FocusCoinDatabase_Impl of version 3 (FocusCoin 1.2.0). */
        val V3_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `allowEmergency` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `coins` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uidHex` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastUsedAt` INTEGER, `launchRecordWritten` INTEGER NOT NULL, `profileId` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_coins_uidHex` ON `coins` (`uidHex`)",
            "CREATE TABLE IF NOT EXISTS `blocked_apps` (`profileId` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `packageName`))",
            "CREATE TABLE IF NOT EXISTS `sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER, `endReason` TEXT, `startCoinId` INTEGER, `endCoinId` INTEGER, `blockedAttempts` INTEGER NOT NULL, `profileId` INTEGER NOT NULL, `profileName` TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `blocked_sites` (`profileId` INTEGER NOT NULL, `domain` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `domain`))",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '865ab6d40bc9e999534cf640524de826')",
        )
    }
}
