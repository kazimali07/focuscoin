package com.focuscoin.app.robo

import androidx.compose.ui.test.junit4.createComposeRule
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.TapOutcome
import com.focuscoin.app.ui.apps.AppCatalog
import com.focuscoin.app.ui.apps.AppsCallbacks
import com.focuscoin.app.ui.apps.AppsScreen
import com.focuscoin.app.ui.apps.ProfileChoice
import com.focuscoin.app.ui.block.BlockCallbacks
import com.focuscoin.app.ui.block.BlockKind
import com.focuscoin.app.ui.block.BlockScreen
import com.focuscoin.app.ui.block.BlockUiState
import com.focuscoin.app.ui.coins.AddCoinCallbacks
import com.focuscoin.app.ui.coins.AddCoinScreen
import com.focuscoin.app.ui.coins.AddCoinStep
import com.focuscoin.app.ui.coins.AddCoinUiState
import com.focuscoin.app.ui.coins.CoinItem
import com.focuscoin.app.ui.coins.CoinSection
import com.focuscoin.app.ui.coins.CoinsCallbacks
import com.focuscoin.app.ui.coins.CoinsScreen
import com.focuscoin.app.ui.coins.CoinsUiState
import com.focuscoin.app.ui.coins.ProfileNameError
import com.focuscoin.app.ui.coins.ProfileOption
import com.focuscoin.app.ui.emergency.EmergencyCallbacks
import com.focuscoin.app.ui.emergency.EmergencyCandidate
import com.focuscoin.app.ui.emergency.EmergencyPhase
import com.focuscoin.app.ui.emergency.EmergencyScreen
import com.focuscoin.app.ui.emergency.EmergencyUiState
import com.focuscoin.app.ui.history.DayKind
import com.focuscoin.app.ui.history.HistoryGroup
import com.focuscoin.app.ui.history.HistoryRow
import com.focuscoin.app.ui.history.HistoryScreen
import com.focuscoin.app.ui.history.HistoryUiState
import com.focuscoin.app.ui.home.HomeCallbacks
import com.focuscoin.app.ui.home.HomeScreen
import com.focuscoin.app.ui.home.HomeUiState
import com.focuscoin.app.ui.home.ProfileCardState
import com.focuscoin.app.ui.navigation.Routes
import com.focuscoin.app.ui.profile.ProfileSettingsCallbacks
import com.focuscoin.app.ui.profile.ProfileSettingsScreen
import com.focuscoin.app.ui.profile.ProfileSettingsUiState
import com.focuscoin.app.ui.tap.TapCallbacks
import com.focuscoin.app.ui.tap.TapScreen
import com.focuscoin.app.ui.tap.TapUiState
import com.focuscoin.app.ui.websites.WebsitesCallbacks
import com.focuscoin.app.ui.websites.WebsitesScreen
import com.focuscoin.app.ui.websites.WebsitesUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** SPEC 13.7 pictures of the profile screens, with the `seed2` data shape (Focus, and Night with its switch off). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = Shots.PIXEL_6)
class ProfileScreensScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val fx = ShotFixtures
    private val long = ShotFixtures.LONG_PROFILE_NAME
    private val reset = LocalDate.of(2026, 12, 1)

    private val homeCallbacks = HomeCallbacks({}, {}, {}, {})
    private val appsCallbacks = AppsCallbacks({}, { _, _ -> })
    private val addCallbacks = AddCoinCallbacks({}, {}, {}, {}, {})
    private val emergencyCallbacks = EmergencyCallbacks({}, {}, {}, {})
    private val profileCallbacks = ProfileSettingsCallbacks({}, {}, {}, {}, {}, {}, {}, {}, {})

    private val focusStart = fx.now - (83 * 60 + 45) * 1000L
    private val nightStart = fx.now - (12 * 60 + 5) * 1000L
    private val focus = ProfileCardState(1, "Focus", apps = 5, sites = 4)
    private val night = ProfileCardState(2, "Night", apps = 0, sites = 2, allowEmergency = false)

    private val home = HomeUiState(
        profiles = listOf(focus, night),
        nowMs = fx.now,
        blockedCount = 5,
        blockedIcons = fx.apps.filter { it.packageName in fx.blockedSet },
        todayMs = 72 * 60_000L,
        weekMs = 572 * 60_000L,
        days = fx.days,
    )

    // ---- Home ----

    @Test fun home_multi_idle() = rule.tabShot("home_multi_idle", Routes.HOME) { HomeScreen(home, homeCallbacks) }

    @Test fun home_multi_one_locked() = rule.tabShot("home_multi_one_locked", Routes.HOME) {
        HomeScreen(home.copy(profiles = listOf(focus.copy(locked = true, startedAtMs = focusStart), night)), homeCallbacks)
    }

    @Test fun home_multi_both_locked() = rule.tabShot("home_multi_both_locked", Routes.HOME) {
        HomeScreen(
            home.copy(
                profiles = listOf(
                    focus.copy(locked = true, startedAtMs = focusStart),
                    night.copy(locked = true, startedAtMs = nightStart),
                ),
            ),
            homeCallbacks,
        )
    }

    /** Three profiles, one with a 20-character name and no coin. */
    @Test fun home_multi_long_name() = rule.tabShot("home_multi_long_name", Routes.HOME) {
        HomeScreen(
            home.copy(
                profiles = listOf(
                    focus.copy(locked = true, startedAtMs = focusStart),
                    night,
                    ProfileCardState(3, long, apps = 0, sites = 0, hasCoin = false),
                ),
            ),
            homeCallbacks,
        )
    }

    // ---- Apps ----

    private val twoProfiles = listOf(ProfileChoice(1, "Focus"), ProfileChoice(2, "Night"))

    @Test fun apps_multi() = rule.tabShot("apps_multi", Routes.APPS) {
        AppsScreen(
            AppCatalog.buildState(fx.apps, "", fx.blockedSet, locked = false).copy(
                blockedSiteCount = 4, profiles = twoProfiles, selectedProfileId = 1, selectedProfileName = "Focus",
            ),
            appsCallbacks,
        )
    }

    @Test fun apps_multi_long_name() = rule.tabShot("apps_multi_long_name", Routes.APPS) {
        AppsScreen(
            AppCatalog.buildState(fx.apps, "", setOf("com.reddit.frontpage"), locked = true).copy(
                blockedSiteCount = 0,
                profiles = twoProfiles + ProfileChoice(3, long),
                selectedProfileId = 3,
                selectedProfileName = long,
            ),
            appsCallbacks,
        )
    }

    @Test fun websites_profile_label() = rule.shot("websites_profile_label") {
        WebsitesScreen(WebsitesUiState(adultCount = fx.ADULT_COUNT, sites = listOf("example.com", "example.org"), profileLabel = "Night"), WebsitesCallbacks({}, {}, {}, {}))
    }

    // ---- Profile settings ----

    @Test fun profile_settings_idle() = rule.shot("profile_settings_idle") {
        ProfileSettingsScreen(ProfileSettingsUiState(found = true, name = "Night", allowEmergency = false), profileCallbacks)
    }

    @Test fun profile_settings_locked_switch_off() = rule.shot("profile_settings_locked_switch_off") {
        ProfileSettingsScreen(
            ProfileSettingsUiState(found = true, name = "Night", allowEmergency = false, locked = true),
            profileCallbacks,
        )
    }

    @Test fun profile_settings_only_profile() = rule.shot("profile_settings_only_profile") {
        ProfileSettingsScreen(ProfileSettingsUiState(found = true, name = "Focus", onlyProfile = true), profileCallbacks)
    }

    // ---- Add coin, step 3 ----

    private val step3 = AddCoinUiState(
        step = AddCoinStep.NAME,
        name = "Coin 4",
        showProfileGroup = true,
        profileOptions = listOf(ProfileOption(1, "Focus", locked = true), ProfileOption(2, "Night", locked = false)),
        selectedProfileId = 2,
    )

    @Test fun add_coin_profile_group() = rule.shot("add_coin_profile_group") { AddCoinScreen(step3, addCallbacks) }

    @Test fun add_coin_new_profile() = rule.shot("add_coin_new_profile") {
        AddCoinScreen(step3.copy(selectedProfileId = null, newProfileName = "Work"), addCallbacks)
    }

    @Test fun add_coin_profile_name_error() = rule.shot("add_coin_profile_name_error") {
        AddCoinScreen(
            step3.copy(selectedProfileId = null, newProfileName = "night", profileNameError = ProfileNameError.Duplicate("Night")),
            addCallbacks,
        )
    }

    // ---- Coins ----

    @Test fun coins_grouped_locked() = rule.tabShot("coins_grouped_locked", Routes.COINS) {
        CoinsScreen(
            CoinsUiState(
                sections = listOf(
                    CoinSection(1, "Focus", fx.coins.map { it.copy(deleteEnabled = false) }),
                    CoinSection(2, "Night", listOf(CoinItem(4, "Night coin", fx.at(1, 22, 0), null, launchRecordWritten = true))),
                ),
                multiProfile = true,
                anyLocked = true,
                nowMs = fx.now,
            ),
            CoinsCallbacks({}, { _, _ -> }, {}),
        )
    }

    // ---- Block screen ----

    private val youtubeIcon = fx.apps.first { it.label == "YouTube" }.icon

    @Test fun block_multi_one_profile() = rule.shot("block_multi_one_profile") {
        BlockScreen(
            BlockUiState("YouTube", youtubeIcon, fx.now - focusStart, blockingProfiles = listOf("Focus"), multiProfile = true),
            BlockCallbacks({}, {}),
        )
    }

    @Test fun block_multi_two_profiles() = rule.shot("block_multi_two_profiles") {
        BlockScreen(
            BlockUiState("YouTube", youtubeIcon, fx.now - focusStart, blockingProfiles = listOf("Focus", "Night"), multiProfile = true),
            BlockCallbacks({}, {}),
        )
    }

    @Test fun block_multi_no_emergency() = rule.shot("block_multi_no_emergency") {
        BlockScreen(
            BlockUiState(
                "example.com", null, fx.now - nightStart, BlockKind.SITE,
                blockingProfiles = listOf("Night"), multiProfile = true, emergencyOffered = false,
            ),
            BlockCallbacks({}, {}),
        )
    }

    // ---- Emergency unlock ----

    private val emergency = EmergencyUiState(
        EmergencyPhase.READY,
        resetDate = reset,
        allowanceLeft = 2,
        candidates = listOf(
            EmergencyCandidate(1, "Focus", focusStart, allowEmergency = true),
            EmergencyCandidate(2, "Night", nightStart, allowEmergency = true),
        ),
        selectedId = 1,
        multiProfile = true,
        nowMs = fx.now,
    )

    @Test fun emergency_two_candidates() = rule.shot("emergency_two_candidates") { EmergencyScreen(emergency, emergencyCallbacks) }

    @Test fun emergency_candidate_off() = rule.shot("emergency_candidate_off") {
        EmergencyScreen(
            emergency.copy(candidates = emergency.candidates.map { if (it.id == 2L) it.copy(allowEmergency = false) else it }),
            emergencyCallbacks,
        )
    }

    @Test fun emergency_one_candidate_multi() = rule.shot("emergency_one_candidate_multi") {
        EmergencyScreen(emergency.copy(candidates = emergency.candidates.take(1)), emergencyCallbacks)
    }

    // ---- Tap result and History ----

    @Test fun tap_locked_profile() = rule.shot("tap_locked_profile") {
        TapScreen(TapUiState(TapOutcome.Locked("Night", 0, 2), multiProfile = true), TapCallbacks({}, {}, {}, {}))
    }

    @Test fun history_profiles() = rule.tabShot("history_profiles", Routes.HISTORY) {
        HistoryScreen(
            HistoryUiState(
                weekMs = 572 * 60_000L,
                sessionCount = 9,
                emergencyUsed = 1,
                showProfile = true,
                groups = listOf(
                    HistoryGroup(
                        DayKind.TODAY, fx.at(0, 0, 0),
                        listOf(
                            HistoryRow(9, fx.at(0, 13, 10), null, fx.now - fx.at(0, 13, 10), null, 2, "Focus"),
                            HistoryRow(8, fx.at(0, 0, 30), fx.at(0, 6, 45), 375 * 60_000L, EndReason.COIN, 3, "Night"),
                        ),
                    ),
                    HistoryGroup(
                        DayKind.YESTERDAY, fx.at(1, 0, 0),
                        listOf(
                            HistoryRow(7, fx.at(1, 19, 0), fx.at(1, 19, 41), 41 * 60_000L, EndReason.EMERGENCY, 12, "Focus"),
                            HistoryRow(6, fx.at(1, 8, 30), fx.at(1, 10, 58), 148 * 60_000L, EndReason.COIN, 0, long),
                        ),
                    ),
                ),
            ),
        )
    }
}
