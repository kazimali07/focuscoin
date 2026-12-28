package com.focuscoin.app

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.room.Room
import com.focuscoin.app.blocker.ServiceStatus
import com.focuscoin.app.blocker.SessionNotification
import com.focuscoin.app.data.ActiveBlockTracker
import com.focuscoin.app.data.AdultSiteList
import com.focuscoin.app.data.AppIcons
import com.focuscoin.app.data.BlockedAppRepository
import com.focuscoin.app.data.BlockedSiteRepository
import com.focuscoin.app.data.CoinRepository
import com.focuscoin.app.data.FocusCoinDatabase
import com.focuscoin.app.data.InstalledApps
import com.focuscoin.app.data.PinStore
import com.focuscoin.app.data.Prefs
import com.focuscoin.app.data.dataStore
import com.focuscoin.app.data.ProfileRepository
import com.focuscoin.app.data.RoomTransactor
import com.focuscoin.app.data.SessionRepository
import com.focuscoin.app.data.StateChanges
import com.focuscoin.app.domain.ActiveBlock
import com.focuscoin.app.domain.Clock
import com.focuscoin.app.domain.RealClock
import com.focuscoin.app.domain.TapHandler
import com.focuscoin.app.nfc.CoinWriter
import com.focuscoin.app.nfc.NfcHold
import com.focuscoin.app.nfc.NfcRouter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Hand-written dependency container owned by [FocusCoinApp]. Session, block-list and website-list state is loaded eagerly. */
class AppContainer(private val app: Application) {
    val clock: Clock = RealClock

    /** Process-lifetime scope for work that must outlive any screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // No destructive fallback: an update must keep every profile, coin, blocked app, site and session (SPEC 12.2, 13.3).
    val database: FocusCoinDatabase =
        Room.databaseBuilder(app, FocusCoinDatabase::class.java, FocusCoinDatabase.NAME)
            .addMigrations(
                FocusCoinDatabase.migration1To2 { clock.now() },
                FocusCoinDatabase.migration2To3 { clock.now() },
                FocusCoinDatabase.migration3To4,
            )
            .addCallback(FocusCoinDatabase.seedCallback { clock.now() })
            .build()

    private val changes = StateChanges()
    private val transactor = RoomTransactor(database)

    val prefs = Prefs(app, scope)

    /** SPEC 14.6: the optional app PIN, in the app's DataStore, loaded eagerly. */
    val pinStore = PinStore(app.dataStore, clock, PinStore.APP_ITERATIONS)

    /** SPEC 14.6: locked at process start exactly when a PIN is set; relocks on the process's ON_STOP (see [start]). */
    val appLock = AppLock(pinStore.isSet, scope)

    private val _secureDisabled = MutableStateFlow(false)

    /**
     * Debug hook `secure --ez on false` (SPEC 14.8): true drops FLAG_SECURE until the process ends, so QA can
     * capture screens. Nothing in a release build sets it.
     */
    val secureDisabled: StateFlow<Boolean> = _secureDisabled

    fun setSecureDisabled(disabled: Boolean) {
        _secureDisabled.value = disabled
    }
    val sessionRepository = SessionRepository(database.sessionDao(), database.profileDao(), clock, changes)
    val blockedAppRepository = BlockedAppRepository(database.blockedAppDao(), database.profileDao(), sessionRepository, clock, changes)
    val blockedSiteRepository = BlockedSiteRepository(database.blockedSiteDao(), database.profileDao(), sessionRepository, clock, changes)
    val profileRepository = ProfileRepository(
        dao = database.profileDao(),
        coinDao = database.coinDao(),
        sessionDao = database.sessionDao(),
        sessions = sessionRepository,
        apps = blockedAppRepository,
        sites = blockedSiteRepository,
        transactor = transactor,
        clock = clock,
        changes = changes,
    )
    val coinRepository = CoinRepository(database.coinDao(), database.profileDao(), profileRepository, sessionRepository, transactor, clock)

    private val activeBlockTracker = ActiveBlockTracker(profileRepository, sessionRepository, blockedAppRepository, blockedSiteRepository, changes)

    /**
     * SPEC 13.4: one [ActiveBlock] per LOCKED profile, in profile order. Loaded eagerly below and
     * updated synchronously by every repository change.
     */
    val activeBlocks: StateFlow<List<ActiveBlock>> = activeBlockTracker.activeBlocks

    val installedApps = InstalledApps(app)
    val appIcons = AppIcons(app)
    val coinWriter = CoinWriter(app)
    val sessionNotification = SessionNotification(app, activeBlocks, profileRepository.profiles)

    private val _serviceConnected = MutableStateFlow(false)

    /** Whether the accessibility service is bound in this process. Set by the service itself. */
    val serviceConnected: StateFlow<Boolean> = _serviceConnected

    val tapHandler = TapHandler(
        coins = coinRepository,
        profiles = profileRepository,
        sessions = sessionRepository,
        blockedApps = blockedAppRepository,
        blockedSites = blockedSiteRepository,
        clock = clock,
        isServiceEnabled = { ServiceStatus.isEnabled(app) },
        serviceConnected = _serviceConnected,
    )
    val nfcRouter = NfcRouter(tapHandler) { NfcHold.ignore(app, it) }

    private val _serviceEnabled = MutableStateFlow(false)

    /** Whether the accessibility service is enabled; updated live and by [refreshServiceStatus]. */
    val serviceEnabled: StateFlow<Boolean> = _serviceEnabled

    /** "Blocking is on": enabled in settings and connected (SPEC 5). */
    val blockingOn: StateFlow<Boolean> =
        combine(_serviceEnabled, _serviceConnected) { enabled, connected -> enabled && connected }
            .stateIn(scope, SharingStarted.Eagerly, false)

    /** The built-in adult list (SPEC 14.2), read from the assets only once some profile has the switch on. */
    val adultSiteList = AdultSiteList(app, scope)

    /**
     * Number of domains in the shipped list, for the Websites caption (SPEC 14.4). Written by
     * tools/build-adult-list.py next to the asset, so it is known without reading the list.
     */
    val adultDomainCount: Int = app.resources.getInteger(R.integer.adult_domain_count)

    init {
        runBlocking { loadAll() }
        refreshServiceStatus()
        // SPEC 14.2: start loading at process start when any profile has "Block adult sites" on, and
        // whenever a switch is turned on later (including a debug seed or reset).
        if (profileRepository.anyBlockAdult) adultSiteList.ensureLoaded()
        scope.launch {
            profileRepository.profiles.collect { list -> if (list.any { it.blockAdult }) adultSiteList.ensureLoaded() }
        }
    }

    /** Reads profiles, open sessions and both block lists from Room into memory (process start, debug reset). */
    suspend fun loadAll() {
        profileRepository.load()
        sessionRepository.load()
        blockedAppRepository.load()
        blockedSiteRepository.load()
    }

    fun setServiceConnected(connected: Boolean) {
        _serviceConnected.value = connected
    }

    /** Re-read the accessibility setting. Call from onResume. */
    fun refreshServiceStatus() {
        _serviceEnabled.value = ServiceStatus.isEnabled(app)
    }

    fun start() {
        // SPEC 14.5 P2: lock again whenever the app leaves the foreground.
        try {
            appLock.observe(ProcessLifecycleOwner.get().lifecycle)
        } catch (_: Exception) {
        }
        app.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
            false,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = refreshServiceStatus()
            },
        )
        // R10: re-posted whenever the set of locked profiles, their names or the profile count changes.
        scope.launch {
            combine(activeBlocks, profileRepository.profiles) { blocks, profiles ->
                blocks.map { Triple(it.profileId, it.profileName, it.startedAt) } to (profiles.size >= 2)
            }.distinctUntilChanged().collect { sessionNotification.refresh() }
        }
    }
}
