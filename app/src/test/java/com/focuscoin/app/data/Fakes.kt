package com.focuscoin.app.data

import com.focuscoin.app.domain.Clock
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.Profiles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import java.time.ZoneId

class FakeClock(var nowMs: Long = 1_700_000_000_000L, private val zone: ZoneId = ZoneId.of("UTC")) : Clock {
    override fun now(): Long = nowMs
    override fun zone(): ZoneId = zone
    fun advance(ms: Long) {
        nowMs += ms
    }
}

/** Runs the block directly; a thrown exception still aborts the caller as a rollback would. */
object DirectTransactor : Transactor {
    override suspend fun <R> inTransaction(block: suspend () -> R): R = block()
}

class FakeProfileDao : ProfileDao {
    private val rows = MutableStateFlow<List<Profile>>(emptyList())
    private var nextId = 1L

    override suspend fun getAll(): List<Profile> = rows.value.sortedBy { it.id }
    override suspend fun findById(id: Long): Profile? = rows.value.firstOrNull { it.id == id }

    override suspend fun insert(profile: Profile): Long {
        val id = if (profile.id != 0L) profile.id else nextId
        check(rows.value.none { it.id == id }) { "duplicate profile id" }
        nextId = maxOf(nextId, id + 1)
        rows.value = rows.value + profile.copy(id = id)
        return id
    }

    override suspend fun rename(id: Long, name: String): Int = update(id) { it.copy(name = name) }
    override suspend fun setAllowEmergency(id: Long, allow: Boolean): Int = update(id) { it.copy(allowEmergency = allow) }
    override suspend fun setBlockAdult(id: Long, on: Boolean): Int = update(id) { it.copy(blockAdult = on) }

    override suspend fun delete(id: Long): Int {
        val before = rows.value.size
        rows.value = rows.value.filterNot { it.id == id }
        return before - rows.value.size
    }

    private fun update(id: Long, change: (Profile) -> Profile): Int {
        if (rows.value.none { it.id == id }) return 0
        rows.value = rows.value.map { if (it.id == id) change(it) else it }
        return 1
    }
}

class FakeCoinDao : CoinDao {
    private val rows = MutableStateFlow<List<Coin>>(emptyList())
    private var nextId = 1L

    override suspend fun insert(coin: Coin): Long {
        if (rows.value.any { it.uidHex == coin.uidHex }) return -1
        val id = nextId++
        rows.value = rows.value + coin.copy(id = id)
        return id
    }

    override fun observeAll(): Flow<List<Coin>> = rows
    override suspend fun findByUid(uidHex: String): Coin? = rows.value.firstOrNull { it.uidHex == uidHex }
    override suspend fun findById(id: Long): Coin? = rows.value.firstOrNull { it.id == id }
    override suspend fun count(): Int = rows.value.size

    override suspend fun rename(id: Long, name: String): Int = update(id) { it.copy(name = name) }
    override suspend fun markUsed(id: Long, at: Long): Int = update(id) { it.copy(lastUsedAt = at) }

    override suspend fun delete(id: Long): Int {
        val before = rows.value.size
        rows.value = rows.value.filterNot { it.id == id }
        return before - rows.value.size
    }

    override suspend fun deleteByProfile(profileId: Long): Int {
        val before = rows.value.size
        rows.value = rows.value.filterNot { it.profileId == profileId }
        return before - rows.value.size
    }

    fun all(): List<Coin> = rows.value

    private fun update(id: Long, change: (Coin) -> Coin): Int {
        if (rows.value.none { it.id == id }) return 0
        rows.value = rows.value.map { if (it.id == id) change(it) else it }
        return 1
    }
}

class FakeBlockedAppDao : BlockedAppDao {
    private val rows = MutableStateFlow<List<BlockedApp>>(emptyList())

    override fun observeAll(): Flow<List<BlockedApp>> = rows
    override suspend fun getAll(): List<BlockedApp> = rows.value

    override suspend fun insert(app: BlockedApp): Long {
        if (rows.value.any { it.profileId == app.profileId && it.packageName == app.packageName }) return -1
        rows.value = rows.value + app
        return 1
    }

    override suspend fun delete(profileId: Long, packageName: String): Int {
        val before = rows.value.size
        rows.value = rows.value.filterNot { it.profileId == profileId && it.packageName == packageName }
        return before - rows.value.size
    }

    override suspend fun deleteByProfile(profileId: Long): Int {
        val before = rows.value.size
        rows.value = rows.value.filterNot { it.profileId == profileId }
        return before - rows.value.size
    }
}

class FakeBlockedSiteDao : BlockedSiteDao {
    private val rows = MutableStateFlow<List<BlockedSite>>(emptyList())

    override fun observeAll(): Flow<List<BlockedSite>> = rows.map { list -> list.sortedBy { it.domain } }
    override suspend fun getAll(): List<BlockedSite> = rows.value

    override suspend fun insert(site: BlockedSite): Long {
        if (rows.value.any { it.profileId == site.profileId && it.domain == site.domain }) return -1
        rows.value = rows.value + site
        return 1
    }

    override suspend fun delete(profileId: Long, domain: String): Int {
        val before = rows.value.size
        rows.value = rows.value.filterNot { it.profileId == profileId && it.domain == domain }
        return before - rows.value.size
    }

    override suspend fun deleteByProfile(profileId: Long): Int {
        val before = rows.value.size
        rows.value = rows.value.filterNot { it.profileId == profileId }
        return before - rows.value.size
    }
}

class FakeSessionDao : SessionDao {
    private val rows = MutableStateFlow<List<Session>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<Session>> = rows.map { list -> list.sortedByDescending { it.startedAt } }
    override suspend fun getActive(): List<Session> =
        rows.value.filter { it.endedAt == null }.sortedWith(compareBy<Session> { it.profileId }.thenByDescending { it.startedAt })

    override suspend fun insert(session: Session): Long {
        val id = nextId++
        rows.value = rows.value + session.copy(id = id)
        return id
    }

    override suspend fun end(id: Long, endedAt: Long, reason: EndReason, endCoinId: Long?): Int {
        var changed = 0
        rows.value = rows.value.map {
            if (it.id == id && it.endedAt == null) {
                changed++
                it.copy(endedAt = endedAt, endReason = reason, endCoinId = endCoinId)
            } else it
        }
        return changed
    }

    override suspend fun incrementBlockedAttempts(id: Long): Int {
        rows.value = rows.value.map { if (it.id == id) it.copy(blockedAttempts = it.blockedAttempts + 1) else it }
        return 1
    }

    override suspend fun renameProfile(profileId: Long, name: String): Int {
        var changed = 0
        rows.value = rows.value.map { if (it.profileId == profileId) { changed++; it.copy(profileName = name) } else it }
        return changed
    }

    fun all(): List<Session> = rows.value
    fun put(session: Session) {
        rows.value = rows.value + session.copy(id = nextId++)
    }
}

/** Real repositories over in-memory DAOs, starting like a fresh install with profile 1 "Focus" (no sites). */
class TestWorld(val clock: FakeClock = FakeClock()) {
    val changes = StateChanges()
    val profileDao = FakeProfileDao()
    val coinDao = FakeCoinDao()
    val appDao = FakeBlockedAppDao()
    val sessionDao = FakeSessionDao()
    val siteDao = FakeBlockedSiteDao()
    val sessions = SessionRepository(sessionDao, profileDao, clock, changes)
    val apps = BlockedAppRepository(appDao, profileDao, sessions, clock, changes)
    val sites = BlockedSiteRepository(siteDao, profileDao, sessions, clock, changes)
    val profiles = ProfileRepository(profileDao, coinDao, sessionDao, sessions, apps, sites, DirectTransactor, clock, changes)
    val coins = CoinRepository(coinDao, profileDao, profiles, sessions, DirectTransactor, clock)
    val tracker = ActiveBlockTracker(profiles, sessions, apps, sites, changes)

    /** Id of the first profile, "Focus". */
    val focus = Profiles.FIRST_ID

    init {
        runBlocking {
            profileDao.insert(Profile(id = Profiles.FIRST_ID, name = Profiles.FIRST_NAME, createdAt = clock.now()))
            profiles.load()
        }
    }

    /** Creates a profile the only way the app can (R15): with its first coin. Returns the profile id. */
    suspend fun addProfile(name: String, coinUid: String, allowEmergency: Boolean = true): Long {
        val result = coins.addToNewProfile(coinUid, "$name coin", false, name)
        val id = checkNotNull(result.coin) { "could not add profile: ${result.result}" }.profileId
        if (!allowEmergency) profiles.setAllowEmergency(id, false)
        return id
    }
}
