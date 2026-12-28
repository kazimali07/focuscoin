package com.focuscoin.app.robo

import androidx.compose.ui.test.junit4.createComposeRule
import com.focuscoin.app.domain.SetupProblem
import com.focuscoin.app.domain.TapOutcome
import com.focuscoin.app.ui.block.BlockCallbacks
import com.focuscoin.app.ui.block.BlockKind
import com.focuscoin.app.ui.block.BlockScreen
import com.focuscoin.app.ui.block.BlockUiState
import com.focuscoin.app.ui.coins.AddCoinCallbacks
import com.focuscoin.app.ui.coins.AddCoinScreen
import com.focuscoin.app.ui.coins.AddCoinStep
import com.focuscoin.app.ui.coins.AddCoinUiState
import com.focuscoin.app.ui.coins.ProfileOption
import com.focuscoin.app.ui.emergency.EmergencyCallbacks
import com.focuscoin.app.ui.emergency.EmergencyPhase
import com.focuscoin.app.ui.emergency.EmergencyScreen
import com.focuscoin.app.ui.emergency.EmergencyUiState
import com.focuscoin.app.ui.settings.SettingsCallbacks
import com.focuscoin.app.ui.settings.SettingsScreen
import com.focuscoin.app.ui.settings.SettingsUiState
import com.focuscoin.app.ui.tap.TapCallbacks
import com.focuscoin.app.ui.tap.TapScreen
import com.focuscoin.app.ui.tap.TapUiState
import com.focuscoin.app.ui.websites.WebsiteInputError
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = Shots.PIXEL_6)
class FlowScreensScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val fx = ShotFixtures
    private val addCallbacks = AddCoinCallbacks({}, {}, {}, {}, {})
    private val tap = TapCallbacks({}, {}, {}, {})
    private val emergencyCallbacks = EmergencyCallbacks({}, {}, {}, {})
    private val reset = LocalDate.of(2026, 12, 1)
    private val websitesCallbacks = WebsitesCallbacks({}, {}, {}, {})
    private val sites = listOf("facebook.com", "instagram.com", "linkedin.com", "news.ycombinator.com", "reddit.com", "youtube.com")

    @Test fun add_coin_scan() = rule.shot("add_coin_scan") { AddCoinScreen(AddCoinUiState(), addCallbacks) }

    @Test fun add_coin_duplicate() = rule.shot("add_coin_duplicate") {
        AddCoinScreen(AddCoinUiState(duplicateName = fx.LONG_COIN_NAME), addCallbacks)
    }

    @Test fun add_coin_name() = rule.shot("add_coin_name") {
        AddCoinScreen(AddCoinUiState(step = AddCoinStep.NAME, name = "Coin 4").withFocus(), addCallbacks)
    }

    @Test fun add_coin_name_write_failed() = rule.shot("add_coin_name_write_failed") {
        AddCoinScreen(AddCoinUiState(step = AddCoinStep.NAME, name = "Coin 4", writeFailed = true).withFocus(), addCallbacks)
    }

    /** Single profile "Focus", IDLE and chosen: the step-3 profile group of SPEC 13.5. */
    private fun AddCoinUiState.withFocus() =
        copy(showProfileGroup = true, profileOptions = listOf(ProfileOption(1, "Focus", locked = false)), selectedProfileId = 1)

    @Test fun settings() = rule.shot("settings") {
        SettingsScreen(
            SettingsUiState(
                serviceOn = true, notificationsGranted = false,
                emergencyLeft = 2, resetDate = reset, versionName = "1.0.0",
            ),
            SettingsCallbacks({}, {}, {}, {}),
        )
    }

    @Test fun tap_locked() = rule.shot("tap_locked") { TapScreen(TapUiState(TapOutcome.Locked("Focus", 7, 0)), tap) }

    @Test fun tap_unlocked() = rule.shot("tap_unlocked") { TapScreen(TapUiState(TapOutcome.Unlocked("Focus", 148 * 60_000L)), tap) }

    @Test fun tap_unknown_idle() = rule.shot("tap_unknown_idle") { TapScreen(TapUiState(TapOutcome.UnknownCoin(false)), tap) }

    @Test fun tap_needs_apps() = rule.shot("tap_needs_apps") {
        TapScreen(TapUiState(TapOutcome.NeedsSetup(SetupProblem.NOTHING_TO_BLOCK, 1, "Focus")), tap)
    }

    @Test fun tap_service_off() = rule.shot("tap_service_off") {
        TapScreen(TapUiState(TapOutcome.NeedsSetup(SetupProblem.SERVICE_OFF, 1, "Focus")), tap)
    }

    @Test fun block() = rule.shot("block") {
        BlockScreen(BlockUiState("YouTube", fx.apps.first { it.label == "YouTube" }.icon, 83 * 60_000L + 45_000L), BlockCallbacks({}, {}))
    }

    @Test fun block_site() = rule.shot("block_site") {
        BlockScreen(BlockUiState("youtube.com", null, 83 * 60_000L + 45_000L, BlockKind.SITE), BlockCallbacks({}, {}))
    }

    @Test fun websites_empty() = rule.shot("websites_empty") { WebsitesScreen(WebsitesUiState(adultCount = fx.ADULT_COUNT), websitesCallbacks) }

    @Test fun websites() = rule.shot("websites") {
        WebsitesScreen(WebsitesUiState(adultCount = fx.ADULT_COUNT, sites = sites, input = "twitch.tv"), websitesCallbacks)
    }

    @Test fun websites_locked() = rule.shot("websites_locked") {
        WebsitesScreen(WebsitesUiState(adultCount = fx.ADULT_COUNT, sites = sites, locked = true), websitesCallbacks)
    }

    @Test fun websites_error() = rule.shot("websites_error") {
        WebsitesScreen(
            WebsitesUiState(adultCount = fx.ADULT_COUNT, sites = sites, input = "www.youtube.com", error = WebsiteInputError.Duplicate("youtube.com")),
            websitesCallbacks,
        )
    }

    @Test fun websites_error_invalid() = rule.shot("websites_error_invalid") {
        WebsitesScreen(WebsitesUiState(adultCount = fx.ADULT_COUNT, sites = sites, input = "not a site", error = WebsiteInputError.Invalid), websitesCallbacks)
    }

    @Test fun emergency_ready() = rule.shot("emergency_ready") {
        EmergencyScreen(EmergencyUiState(EmergencyPhase.READY, resetDate = reset, allowanceLeft = 2), emergencyCallbacks)
    }

    @Test fun emergency_counting() = rule.shot("emergency_counting") {
        EmergencyScreen(EmergencyUiState(EmergencyPhase.COUNTING, secondsLeft = 42, resetDate = reset, allowanceLeft = 2), emergencyCallbacks)
    }

    @Test fun emergency_done() = rule.shot("emergency_done") {
        EmergencyScreen(EmergencyUiState(EmergencyPhase.DONE, secondsLeft = 0, resetDate = reset, allowanceLeft = 2), emergencyCallbacks)
    }

    @Test fun emergency_none() = rule.shot("emergency_none") {
        EmergencyScreen(EmergencyUiState(EmergencyPhase.NONE, resetDate = reset, allowanceLeft = 0), emergencyCallbacks)
    }
}
