package com.focuscoin.app.ui.home

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.data.Coin
import com.focuscoin.app.data.Profile
import com.focuscoin.app.data.Session
import com.focuscoin.app.domain.ActiveBlock
import com.focuscoin.app.domain.StatsCalculator
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.ui.apps.AppEntry
import com.focuscoin.app.ui.common.SystemStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Home (SPEC 6.2, 13.5): the hero, one ProfileCard per profile when multi-profile, stats over every session. */
class HomeViewModel(app: Application, private val container: AppContainer) : ViewModel() {
    private val system = SystemStatus(app)
    private val nfc = MutableStateFlow(system.nfc())

    private val ticker = flow {
        while (true) {
            emit(container.clock.now())
            delay(TICK_MS)
        }
    }

    private val blockedIcons = container.blockedAppRepository.blockedPackages.map { packages ->
        packages
            .map { AppEntry(it, container.installedApps.label(it), null) }
            .sortedBy { it.label.lowercase() }
            .take(MAX_ICONS)
            .map { it.copy(icon = container.appIcons.bitmap(it.packageName, ICON_PX)) }
    }.flowOn(Dispatchers.Default)

    private data class Lists(val apps: Map<Long, Set<String>>, val sites: Map<Long, Set<String>>, val union: Set<String>)

    private val lists = combine(
        container.blockedAppRepository.packagesByProfile,
        container.blockedSiteRepository.domainsByProfile,
        container.blockedAppRepository.blockedPackages,
    ) { apps, sites, union -> Lists(apps, sites, union) }

    private data class Basics(
        val sessions: List<Session>,
        val profiles: List<Profile>,
        val active: List<ActiveBlock>,
        val coins: List<Coin>,
        val lists: Lists,
    )

    private val basics = combine(
        container.sessionRepository.sessions,
        container.profileRepository.profiles,
        container.activeBlocks,
        container.coinRepository.coins,
        lists,
    ) { sessions, profiles, active, coins, l -> Basics(sessions, profiles, active, coins, l) }

    val state: StateFlow<HomeUiState> = combine(
        basics, ticker, blockedIcons, container.blockingOn, nfc,
    ) { b, now, icons, serviceOn, nfcState ->
        val zone = container.clock.zone()
        val cards = b.profiles.map { profile ->
            val block = b.active.firstOrNull { it.profileId == profile.id }
            ProfileCardState(
                id = profile.id,
                name = profile.name,
                locked = block != null,
                startedAtMs = block?.startedAt ?: 0L,
                apps = b.lists.apps[profile.id].orEmpty().size,
                sites = b.lists.sites[profile.id].orEmpty().size,
                hasCoin = b.coins.any { it.profileId == profile.id },
                allowEmergency = profile.allowEmergency,
                adult = profile.blockAdult,
            )
        }
        val nothingToBlock = cards.firstOrNull { it.hasCoin && it.listEmpty }
        val alerts = buildList {
            if (!serviceOn) add(HomeAlert.SERVICE_OFF)
            if (nfcState == NfcState.OFF) add(HomeAlert.NFC_OFF)
            if (b.coins.isEmpty() && b.active.isEmpty()) add(HomeAlert.NO_COINS)
            if (nothingToBlock != null) add(HomeAlert.NOTHING_TO_BLOCK)
        }
        HomeUiState(
            profiles = cards,
            nowMs = now,
            blockedCount = b.lists.union.size,
            blockedIcons = icons,
            alerts = alerts,
            nothingToBlock = nothingToBlock,
            todayMs = StatsCalculator.todayMs(b.sessions, now, zone),
            weekMs = StatsCalculator.windowMs(b.sessions, now, zone),
            days = StatsCalculator.dailyTotals(b.sessions, now, zone),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Re-read NFC state; call on resume. */
    fun refresh() {
        nfc.value = system.nfc()
    }

    private companion object {
        const val TICK_MS = 1_000L
        const val MAX_ICONS = 5
        const val ICON_PX = 96
    }
}
