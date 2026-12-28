package com.focuscoin.app.robo

import androidx.compose.ui.test.junit4.createComposeRule
import com.focuscoin.app.domain.DayTotal
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.ui.apps.AppCatalog
import com.focuscoin.app.ui.apps.AppsCallbacks
import com.focuscoin.app.ui.apps.AppsScreen
import com.focuscoin.app.ui.apps.AppsUiState
import com.focuscoin.app.ui.apps.ProfileChoice
import com.focuscoin.app.ui.coins.CoinSection
import com.focuscoin.app.ui.coins.CoinsCallbacks
import com.focuscoin.app.ui.coins.CoinsScreen
import com.focuscoin.app.ui.coins.CoinsUiState
import com.focuscoin.app.ui.history.DayKind
import com.focuscoin.app.ui.history.HistoryGroup
import com.focuscoin.app.ui.history.HistoryRow
import com.focuscoin.app.ui.history.HistoryScreen
import com.focuscoin.app.ui.history.HistoryUiState
import com.focuscoin.app.ui.home.HomeAlert
import com.focuscoin.app.ui.home.HomeCallbacks
import com.focuscoin.app.ui.home.HomeScreen
import com.focuscoin.app.ui.home.HomeUiState
import com.focuscoin.app.ui.home.ProfileCardState
import com.focuscoin.app.ui.navigation.Routes
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = Shots.PIXEL_6)
class MainScreensScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val home = HomeCallbacks({}, {}, {}, {})
    private val focus = ProfileCardState(1, "Focus", apps = 7, sites = 4)
    private val apps = AppsCallbacks({}, { _, _ -> })
    private val coinCallbacks = CoinsCallbacks({}, { _, _ -> }, {})
    private val fx = ShotFixtures

    private val idle = HomeUiState(
        profiles = listOf(focus),
        nowMs = fx.now,
        blockedCount = 7,
        blockedIcons = fx.apps.filter { it.packageName in fx.blockedSet },
        todayMs = 72 * 60_000L,
        weekMs = 572 * 60_000L,
        days = fx.days,
    )

    @Test fun home_idle() = rule.tabShot("home_idle", Routes.HOME) { HomeScreen(idle, home) }

    @Test fun home_idle_alerts() = rule.tabShot("home_idle_alerts", Routes.HOME) {
        // v1.2: "Nothing to block" names the first profile with a coin and an empty block list (SPEC 13.5).
        HomeScreen(idle.copy(alerts = HomeAlert.entries, nothingToBlock = focus.copy(apps = 0, sites = 0)), home)
    }

    @Test fun home_idle_empty() = rule.tabShot("home_idle_empty", Routes.HOME) {
        HomeScreen(
            idle.copy(todayMs = 0, weekMs = 0, days = fx.days.map { DayTotal(it.date, 0) }),
            home,
        )
    }

    @Test fun home_locked() = rule.tabShot("home_locked", Routes.HOME) {
        HomeScreen(
            idle.copy(profiles = listOf(focus.copy(locked = true, startedAtMs = fx.now - (83 * 60 + 45) * 1000L))),
            home,
        )
    }

    @Test fun apps() = rule.tabShot("apps", Routes.APPS) {
        AppsScreen(AppCatalog.buildState(fx.apps, "", fx.blockedSet, locked = false).withFocus(), apps)
    }

    @Test fun apps_locked() = rule.tabShot("apps_locked", Routes.APPS) {
        AppsScreen(AppCatalog.buildState(fx.apps, "", fx.blockedSet, locked = true).withFocus(), apps)
    }

    @Test fun coins() = rule.tabShot("coins", Routes.COINS) {
        CoinsScreen(CoinsUiState(listOf(CoinSection(1, "Focus", fx.coins)), nowMs = fx.now), coinCallbacks)
    }

    @Test fun coins_empty() = rule.tabShot("coins_empty", Routes.COINS) {
        CoinsScreen(CoinsUiState(emptyList(), nowMs = fx.now), coinCallbacks)
    }

    @Test fun coins_locked() = rule.tabShot("coins_locked", Routes.COINS) {
        // Single profile, LOCKED: delete is disabled for its coins; "Add coin" stays enabled (SPEC 13.5).
        val locked = fx.coins.map { it.copy(deleteEnabled = false) }
        CoinsScreen(CoinsUiState(listOf(CoinSection(1, "Focus", locked)), anyLocked = true, nowMs = fx.now), coinCallbacks)
    }

    @Test fun history() = rule.tabShot("history", Routes.HISTORY) {
        HistoryScreen(
            HistoryUiState(
                weekMs = 572 * 60_000L,
                sessionCount = 9,
                emergencyUsed = 1,
                groups = listOf(
                    HistoryGroup(
                        DayKind.TODAY, fx.at(0, 0, 0),
                        listOf(
                            HistoryRow(9, fx.at(0, 13, 10), null, fx.now - fx.at(0, 13, 10), null, 2),
                            HistoryRow(8, fx.at(0, 9, 15), fx.at(0, 10, 27), 72 * 60_000L, EndReason.COIN, 5),
                        ),
                    ),
                    HistoryGroup(
                        DayKind.YESTERDAY, fx.at(1, 0, 0),
                        listOf(
                            HistoryRow(7, fx.at(1, 19, 0), fx.at(1, 19, 41), 41 * 60_000L, EndReason.EMERGENCY, 12),
                            HistoryRow(6, fx.at(1, 8, 30), fx.at(1, 10, 58), 148 * 60_000L, EndReason.COIN, 0),
                        ),
                    ),
                    HistoryGroup(
                        DayKind.DATE, fx.at(3, 0, 0),
                        listOf(HistoryRow(5, fx.at(3, 14, 5), fx.at(3, 14, 5) + 30_000, 30_000L, EndReason.COIN, 1)),
                    ),
                ),
            ),
        )
    }

    private fun AppsUiState.withFocus() = copy(
        blockedSiteCount = 4,
        profiles = listOf(ProfileChoice(1, "Focus")),
        selectedProfileId = 1,
        selectedProfileName = "Focus",
    )

    @Test fun history_empty() = rule.tabShot("history_empty", Routes.HISTORY) {
        HistoryScreen(HistoryUiState())
    }
}
