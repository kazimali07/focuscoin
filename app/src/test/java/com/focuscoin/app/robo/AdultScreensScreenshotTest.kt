package com.focuscoin.app.robo

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.focuscoin.app.domain.TapOutcome
import com.focuscoin.app.ui.apps.AppCatalog
import com.focuscoin.app.ui.apps.AppsCallbacks
import com.focuscoin.app.ui.apps.AppsScreen
import com.focuscoin.app.ui.apps.ProfileChoice
import com.focuscoin.app.ui.home.HomeCallbacks
import com.focuscoin.app.ui.home.HomeScreen
import com.focuscoin.app.ui.home.HomeUiState
import com.focuscoin.app.ui.home.ProfileCardState
import com.focuscoin.app.ui.navigation.Routes
import com.focuscoin.app.ui.tap.TapCallbacks
import com.focuscoin.app.ui.tap.TapScreen
import com.focuscoin.app.ui.tap.TapUiState
import com.focuscoin.app.ui.theme.FocusCoinTheme
import com.focuscoin.app.ui.websites.WebsitesCallbacks
import com.focuscoin.app.ui.websites.WebsitesScreen
import com.focuscoin.app.ui.websites.WebsitesUiState
import java.text.NumberFormat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** SPEC 14.9 pictures of the adult-sites screens, plus the switch's enabled state and copy (SPEC 14.4). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = Shots.PIXEL_6)
class AdultScreensScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val fx = ShotFixtures
    private val websitesCallbacks = WebsitesCallbacks({}, {}, {}, {})
    private val nightSites = listOf("example.com", "example.org")
    private val night = WebsitesUiState(sites = nightSites, profileLabel = "Night", adultCount = fx.ADULT_COUNT)

    // ---- Websites ----

    @Test fun websites_adult_off() = rule.shot("websites_adult_off") { WebsitesScreen(night, websitesCallbacks) }

    @Test fun websites_adult_on() = rule.shot("websites_adult_on") { WebsitesScreen(night.copy(blockAdult = true), websitesCallbacks) }

    @Test fun websites_adult_locked_on() = rule.shot("websites_adult_locked_on") {
        WebsitesScreen(night.copy(blockAdult = true, locked = true), websitesCallbacks)
    }

    @Test
    fun theCaptionShowsTheListSizeGroupedByThousands() {
        rule.setContent { FocusCoinTheme { WebsitesScreen(night, websitesCallbacks) } }
        val count = NumberFormat.getIntegerInstance().format(fx.ADULT_COUNT)
        rule.onNodeWithText("A built-in list of $count known adult sites. It can't cover every site: add any it misses below.").assertExists()
        rule.onNodeWithText("Block adult sites").assertIsOff()
    }

    @Test
    fun turningTheSwitchOnCallsBack() {
        var changed: Boolean? = null
        rule.setContent { FocusCoinTheme { WebsitesScreen(night, websitesCallbacks.copy(onBlockAdultChange = { changed = it })) } }
        rule.onNodeWithText("Block adult sites").performClick()
        assertEquals(true, changed)
    }

    @Test
    fun whileLockedTheSwitchCanStillBeTurnedOn() {
        var changed: Boolean? = null
        rule.setContent { FocusCoinTheme { WebsitesScreen(night.copy(locked = true), websitesCallbacks.copy(onBlockAdultChange = { changed = it })) } }
        rule.onNodeWithText("Block adult sites").performClick()
        assertEquals(true, changed)
    }

    @Test
    fun whileLockedAndOnTheSwitchIsDisabledWithItsOwnCaption() {
        var changed: Boolean? = null
        rule.setContent {
            FocusCoinTheme { WebsitesScreen(night.copy(blockAdult = true, locked = true), websitesCallbacks.copy(onBlockAdultChange = { changed = it })) }
        }
        rule.onNodeWithText("Block adult sites").assertIsOn().assertIsNotEnabled()
        rule.onNodeWithText("Can't be turned off during a session.").assertExists()
        rule.onNodeWithText("Block adult sites").performClick()
        assertEquals(null, changed)
    }

    // ---- Apps tab websites row ----

    private val twoProfiles = listOf(ProfileChoice(1, "Focus"), ProfileChoice(2, "Night"))
    private val appsCallbacks = AppsCallbacks({}, { _, _ -> })

    @Test fun apps_adult_with_websites() = rule.tabShot("apps_adult_with_websites", Routes.APPS) {
        AppsScreen(
            AppCatalog.buildState(fx.apps, "", emptySet(), locked = false).copy(
                blockedSiteCount = 2, blockAdult = true, profiles = twoProfiles, selectedProfileId = 2, selectedProfileName = "Night",
            ),
            appsCallbacks,
        )
    }

    @Test fun apps_adult_only() = rule.tabShot("apps_adult_only", Routes.APPS) {
        AppsScreen(
            AppCatalog.buildState(fx.apps, "", emptySet(), locked = false).copy(
                blockedSiteCount = 0, blockAdult = true, profiles = twoProfiles, selectedProfileId = 2, selectedProfileName = "Night",
            ),
            appsCallbacks,
        )
    }

    @Test
    fun theAppsRowNamesAdultSites() {
        val base = AppCatalog.buildState(fx.apps, "", emptySet(), locked = false)
        rule.setContent { FocusCoinTheme { AppsScreen(base.copy(blockedSiteCount = 2, blockAdult = true), appsCallbacks) } }
        rule.onNodeWithText("Adult sites and 2 more blocked").assertExists()
    }

    @Test
    fun theAppsRowWithOneWebsiteAndAdultSites() {
        val base = AppCatalog.buildState(fx.apps, "", emptySet(), locked = false)
        rule.setContent { FocusCoinTheme { AppsScreen(base.copy(blockedSiteCount = 1, blockAdult = true), appsCallbacks) } }
        rule.onNodeWithText("Adult sites and 1 more blocked").assertExists()
    }

    @Test
    fun theAppsRowWithOnlyAdultSites() {
        val base = AppCatalog.buildState(fx.apps, "", emptySet(), locked = false)
        rule.setContent { FocusCoinTheme { AppsScreen(base.copy(blockedSiteCount = 0, blockAdult = true), appsCallbacks) } }
        rule.onNodeWithText("Adult sites blocked in Chrome").assertExists()
    }

    // ---- Home card and tap result ----

    private val nightStart = fx.now - (12 * 60 + 5) * 1000L
    private val home = HomeUiState(
        profiles = listOf(
            ProfileCardState(1, "Focus", apps = 5, sites = 4),
            ProfileCardState(2, "Night", locked = true, startedAtMs = nightStart, apps = 0, sites = 2, allowEmergency = false, adult = true),
        ),
        nowMs = fx.now,
        blockedCount = 5,
        blockedIcons = fx.apps.filter { it.packageName in fx.blockedSet },
        todayMs = 72 * 60_000L,
        weekMs = 572 * 60_000L,
        days = fx.days,
    )

    @Test fun home_card_adult() = rule.tabShot("home_card_adult", Routes.HOME) { HomeScreen(home, HomeCallbacks({}, {}, {}, {})) }

    @Test
    fun anIdleAdultOnlyCardIsNotNothingToBlock() {
        val card = ProfileCardState(2, "Night", apps = 0, sites = 0, adult = true)
        rule.setContent { FocusCoinTheme { HomeScreen(home.copy(profiles = listOf(home.profiles[0], card)), HomeCallbacks({}, {}, {}, {})) } }
        rule.onNodeWithText("Adult sites").assertExists()
        rule.onNodeWithText("Nothing to block yet").assertDoesNotExist()
    }

    @Test fun tap_locked_adult() = rule.shot("tap_locked_adult") {
        TapScreen(TapUiState(TapOutcome.Locked("Night", 0, 2, adult = true), multiProfile = true), TapCallbacks({}, {}, {}, {}))
    }

    @Test
    fun theTapResultSaysAdultSites() {
        rule.setContent {
            FocusCoinTheme { TapScreen(TapUiState(TapOutcome.Locked("Night", 0, 0, adult = true), multiProfile = true), TapCallbacks({}, {}, {}, {})) }
        }
        rule.onNodeWithText("Adult sites blocked. Tap a coin to unlock.", substring = true).assertExists()
    }
}
