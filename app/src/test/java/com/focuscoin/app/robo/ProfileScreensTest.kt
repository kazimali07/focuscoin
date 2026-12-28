package com.focuscoin.app.robo

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.SetupProblem
import com.focuscoin.app.domain.TapOutcome
import com.focuscoin.app.ui.apps.AppsCallbacks
import com.focuscoin.app.ui.apps.AppsScreen
import com.focuscoin.app.ui.apps.AppsUiState
import com.focuscoin.app.ui.apps.ProfileChoice
import com.focuscoin.app.ui.coins.AddCoinCallbacks
import com.focuscoin.app.ui.coins.AddCoinScreen
import com.focuscoin.app.ui.coins.AddCoinStep
import com.focuscoin.app.ui.coins.AddCoinUiState
import com.focuscoin.app.ui.coins.CoinItem
import com.focuscoin.app.ui.coins.CoinSection
import com.focuscoin.app.ui.coins.CoinsCallbacks
import com.focuscoin.app.ui.coins.CoinsScreen
import com.focuscoin.app.ui.coins.CoinsUiState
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
import com.focuscoin.app.ui.tap.TapCallbacks
import com.focuscoin.app.ui.tap.TapScreen
import com.focuscoin.app.ui.tap.TapUiState
import com.focuscoin.app.ui.theme.FocusCoinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SPEC 13.5 screen states and accessibility of the stateless screens: roles, selected state, enabled state, 48 dp rows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = Shots.PIXEL_6)
class ProfileScreensTest {
    @get:Rule
    val rule = createComposeRule()

    private fun radio(text: String): SemanticsNodeInteraction =
        rule.onNode(hasText(text) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))

    private fun noRadios() =
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).fetchSemanticsNodes().isEmpty()

    @Test
    fun addCoinProfileRowsAreRadioButtonsWithSelectedStateAndATouchHeight() {
        var chosen: Long? = 0L
        rule.setContent {
            FocusCoinTheme {
                AddCoinScreen(
                    AddCoinUiState(
                        step = AddCoinStep.NAME,
                        name = "Coin 2",
                        showProfileGroup = true,
                        profileOptions = listOf(ProfileOption(1, "Focus", locked = true), ProfileOption(2, "Night", locked = false)),
                        selectedProfileId = 2,
                    ),
                    AddCoinCallbacks({}, {}, {}, {}, {}, onSelectProfile = { chosen = it }),
                )
            }
        }
        radio("Night").assertIsSelected().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        radio("Focus").assertIsNotSelected().assertIsNotEnabled().assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Locked").assertExists()
        radio("New profile").assertIsNotSelected().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(null, chosen)
        rule.onNodeWithText("Profile name").assertDoesNotExist()
    }

    @Test
    fun theOnboardingCoinStepHasNoProfileGroup() {
        rule.setContent {
            FocusCoinTheme { AddCoinScreen(AddCoinUiState(step = AddCoinStep.NAME, name = "Coin 1"), AddCoinCallbacks({}, {}, {}, {}, {})) }
        }
        rule.onNodeWithText("Profile").assertDoesNotExist()
        assertTrue(noRadios())
    }

    @Test
    fun appsChipsAreSingleSelectRadioButtonsWithATouchHeight() {
        var selected = 0L
        val state = AppsUiState(
            loading = false,
            profiles = listOf(ProfileChoice(1, "Focus"), ProfileChoice(2, "Night")),
            selectedProfileId = 1,
            selectedProfileName = "Focus",
        )
        rule.setContent { FocusCoinTheme { AppsScreen(state, AppsCallbacks({}, { _, _ -> }, onSelectProfile = { selected = it })) } }
        radio("Focus").assertIsSelected().assertHeightIsAtLeast(48.dp)
        radio("Night").assertIsNotSelected().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(2L, selected)
        rule.onNodeWithText("Profile settings").assertExists()
    }

    @Test
    fun singleProfileAppsTabHasNoChipsButKeepsTheProfileSettingsRow() {
        val state = AppsUiState(loading = false, profiles = listOf(ProfileChoice(1, "Focus")), selectedProfileId = 1, selectedProfileName = "Focus")
        var opened = false
        rule.setContent { FocusCoinTheme { AppsScreen(state, AppsCallbacks({}, { _, _ -> }, onOpenProfileSettings = { opened = true })) } }
        assertTrue(noRadios())
        rule.onNodeWithText("Profile settings").performClick()
        assertTrue(opened)
    }

    @Test
    fun singleProfileHomeShowsTheBlockCountAndHidesEmergencyWhenNotAllowed() {
        val now = ShotFixtures.now
        val focus = ProfileCardState(1, "Focus", locked = true, startedAtMs = now - 60_000, apps = 2, sites = 4, allowEmergency = false)
        rule.setContent { FocusCoinTheme { HomeScreen(HomeUiState(profiles = listOf(focus), nowMs = now), HomeCallbacks({}, {}, {}, {})) } }
        rule.onNodeWithText("2 apps, 4 websites blocked", substring = true).assertExists()
        rule.onNodeWithText("Tap a coin to unlock").assertExists()
        rule.onNodeWithText("Emergency unlock").assertDoesNotExist()
        rule.onNodeWithText("Focus").assertDoesNotExist()
    }

    @Test
    fun multiProfileHomeCardsShowStatusAndIdleLines() {
        val now = ShotFixtures.now
        val profiles = listOf(
            ProfileCardState(1, "Focus", locked = true, startedAtMs = now - 3_600_000, apps = 3, sites = 0),
            ProfileCardState(2, "Night", apps = 0, sites = 0),
            ProfileCardState(3, "Work", apps = 1, sites = 0, hasCoin = false),
        )
        var openedProfile: Long? = null
        rule.setContent {
            FocusCoinTheme { HomeScreen(HomeUiState(profiles = profiles, nowMs = now), HomeCallbacks({}, {}, {}, { openedProfile = it })) }
        }
        rule.onNodeWithText("01:00:00").assertExists()
        rule.onNodeWithText("3 apps blocked", substring = true).assertExists()
        rule.onNodeWithText("Nothing to block yet").assertExists()
        rule.onNodeWithText("No coin").assertExists()
        rule.onAllNodesWithText("Unlocked").fetchSemanticsNodes().let { assertEquals(2, it.size) }
        rule.onNodeWithText("Tap a coin to unlock").assertDoesNotExist()
        rule.onNodeWithText("Night").performClick()
        assertEquals(2L, openedProfile)
    }

    // Each state is set once per test: a state change after setContent can leave Compose never idle when this
    // class runs in the full suite.

    private val emergencyNow = ShotFixtures.now
    private val emergencyReady = EmergencyUiState(
        EmergencyPhase.READY,
        candidates = listOf(
            EmergencyCandidate(1, "Focus", emergencyNow - 60_000, true),
            EmergencyCandidate(2, "Night", emergencyNow - 120_000, true),
        ),
        selectedId = 2,
        multiProfile = true,
        nowMs = emergencyNow,
    )

    @Test
    fun emergencyRowsShowTimersAndTheLineFollowsTheSelection() {
        rule.setContent { FocusCoinTheme { EmergencyScreen(emergencyReady, EmergencyCallbacks({}, {}, {}, {})) } }
        rule.onNodeWithText("This ends your Night session.").assertExists()
        rule.onNodeWithText("00:02:00").assertExists()
        radio("Night").assertIsSelected().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        radio("Focus").assertIsNotSelected().assertIsEnabled()
    }

    @Test
    fun emergencyRowsAreDisabledOnceTheWaitStarts() {
        val counting = emergencyReady.copy(phase = EmergencyPhase.COUNTING, secondsLeft = 30)
        rule.setContent { FocusCoinTheme { EmergencyScreen(counting, EmergencyCallbacks({}, {}, {}, {})) } }
        radio("Night").assertIsNotEnabled()
        radio("Focus").assertIsNotEnabled()
        rule.onNodeWithText("This ends your Night session.").assertExists()
    }

    @Test
    fun singleProfileTapResultKeepsTheTitleAndCountsBoth() {
        rule.setContent { FocusCoinTheme { TapScreen(TapUiState(TapOutcome.Locked("Night", 1, 2), false), TapCallbacks({}, {}, {}, {})) } }
        rule.onNodeWithText("Locked").assertExists()
        rule.onNodeWithText("Night locked").assertDoesNotExist()
        rule.onNodeWithText("1 app, 2 websites blocked. Tap a coin to unlock.").assertExists()
    }

    @Test
    fun multiProfileTapResultNamesTheProfile() {
        rule.setContent { FocusCoinTheme { TapScreen(TapUiState(TapOutcome.Unlocked("Night", 60_000), true), TapCallbacks({}, {}, {}, {})) } }
        rule.onNodeWithText("Night unlocked").assertExists()
        rule.onNodeWithText("Session length 1m.").assertExists()
    }

    @Test
    fun nothingToBlockNamesTheProfileAndChooseAppsRuns() {
        var chose = false
        rule.setContent {
            FocusCoinTheme {
                TapScreen(
                    TapUiState(TapOutcome.NeedsSetup(SetupProblem.NOTHING_TO_BLOCK, 2, "Night"), multiProfile = true),
                    TapCallbacks({}, { chose = true }, {}, {}),
                )
            }
        }
        rule.onNodeWithText("Nothing to block yet").assertExists()
        rule.onNodeWithText("Choose apps or websites for Night, then tap your coin again.").assertExists()
        rule.onNodeWithText("Choose apps").performClick()
        assertTrue(chose)
    }

    private val historyRow = HistoryRow(1, ShotFixtures.at(0, 9, 0), ShotFixtures.at(0, 10, 0), 3_600_000, EndReason.COIN, 0, "Night")

    private fun history(show: Boolean) =
        HistoryUiState(groups = listOf(HistoryGroup(DayKind.TODAY, ShotFixtures.at(0, 0, 0), listOf(historyRow))), showProfile = show)

    @Test
    fun historyRowsHideTheProfileChipWhenNotAsked() {
        rule.setContent { FocusCoinTheme { HistoryScreen(history(false)) } }
        rule.onNodeWithText("Night").assertDoesNotExist()
        rule.onNodeWithText("Coin").assertExists()
    }

    @Test
    fun historyRowsShowTheProfileChipWhenAsked() {
        rule.setContent { FocusCoinTheme { HistoryScreen(history(true)) } }
        rule.onNodeWithText("Night").assertExists()
        rule.onNodeWithText("Coin").assertExists()
    }

    private val deskCoin = CoinItem(1, "Desk coin", ShotFixtures.at(3, 9, 0), null, true)

    @Test
    fun singleProfileCoinsHaveNoProfileHeader() {
        rule.setContent {
            FocusCoinTheme { CoinsScreen(CoinsUiState(listOf(CoinSection(1, "Focus", listOf(deskCoin))), nowMs = ShotFixtures.now), CoinsCallbacks({}, { _, _ -> }, {})) }
        }
        rule.onNodeWithText("Desk coin").assertExists()
        rule.onNodeWithText("Focus").assertDoesNotExist()
    }

    @Test
    fun multiProfileCoinsAreGroupedUnderProfileHeaders() {
        val state = CoinsUiState(
            listOf(
                CoinSection(1, "Focus", listOf(deskCoin.copy(deleteEnabled = false))),
                CoinSection(2, "Night", listOf(CoinItem(2, "Night coin", ShotFixtures.at(1, 9, 0), null, true))),
            ),
            multiProfile = true,
            anyLocked = true,
            nowMs = ShotFixtures.now,
        )
        rule.setContent { FocusCoinTheme { CoinsScreen(state, CoinsCallbacks({}, { _, _ -> }, {})) } }
        rule.onNodeWithText("Focus").assertExists()
        rule.onNodeWithText("Night").assertExists()
        rule.onNodeWithText("Session active. Coins in a locked profile can't be added or deleted until you unlock.").assertExists()
        rule.onNodeWithText("Add coin").assertIsEnabled()
    }
}
