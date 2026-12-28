package com.focuscoin.app.robo

import android.content.Intent
import android.os.Looper
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import com.focuscoin.app.R
import com.focuscoin.app.data.Coin
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.nfc.ScannedTag
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.navigation.Routes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

/** Drives the real MainActivity, navigation, ViewModels and Room database. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = Shots.PIXEL_6)
class NavigationFlowTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null
    private val container get() = RoboSupport.container
    private val app get() = RoboSupport.app

    private val youtube = "com.google.android.youtube"
    private val instagram = "com.instagram.android"
    private val other = "com.example.other"
    private val deskUid = "04A1B2C3D4E5F6"

    @After
    fun tearDown() {
        scenario?.close()
        // The DataStore outlives a test: never leave a PIN behind for the next one (SPEC 14.9).
        runBlocking { container.pinStore.clear() }
    }

    // ---- helpers ----

    private fun str(@StringRes id: Int, vararg args: Any) = app.getString(id, *args)

    private fun pump(ms: Long = 100) {
        rule.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    }

    private fun waitFor(what: String, timeoutMs: Long = 20_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            pump(50)
            if (condition()) return
            Thread.sleep(15)
        }
        pump(50)
        if (!condition()) throw AssertionError("Timed out waiting for $what")
    }

    private fun shown(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun waitForText(text: String) = waitFor("text \"$text\"") { shown(text) }

    private fun waitGone(text: String) = waitFor("text \"$text\" to disappear") { !shown(text) }

    private fun node(text: String): SemanticsNodeInteraction = rule.onNodeWithText(text)

    private fun click(text: String) {
        waitForText(text)
        node(text).performClick()
        pump(500)
    }

    private fun setOnboardingComplete(value: Boolean) {
        runBlocking { container.prefs.setOnboardingComplete(value) }
        waitFor("prefs to settle") { container.prefs.onboardingComplete.value == value }
    }

    private fun launch(route: String? = null, profileIds: List<Long> = emptyList()) {
        rule.mainClock.autoAdvance = false
        val intent = Intent(app, MainActivity::class.java)
        if (route != null) intent.putExtra(MainActivity.EXTRA_ROUTE, route)
        if (profileIds.isNotEmpty()) intent.putExtra(MainActivity.EXTRA_PROFILE_IDS, profileIds.toLongArray())
        scenario = ActivityScenario.launch(intent)
        pump(600)
    }

    private fun seed(locked: Boolean = false, blocked: Set<String> = setOf(youtube)): Coin {
        RoboSupport.installLauncherApps(youtube, instagram, other)
        setOnboardingComplete(true)
        val coin = runBlocking {
            val added = container.coinRepository.add(deskUid, "Desk coin", true, RoboSupport.FOCUS).coin!!
            blocked.forEach { container.blockedAppRepository.add(RoboSupport.FOCUS, it) }
            if (locked) container.sessionRepository.start(RoboSupport.FOCUS, added.id)
            added
        }
        RoboSupport.enableService()
        return coin
    }

    private fun goToOnboardingStep4() {
        click(str(R.string.action_get_started))
        click(str(R.string.action_skip))
        click(str(R.string.action_skip))
        waitForText(str(R.string.onb_apps_title))
    }

    // ---- onboarding ----

    @Test
    fun firstLaunchShowsOnboardingAndSkippingReachesHome() {
        setOnboardingComplete(false)
        launch()
        waitForText(str(R.string.onb_welcome_title))
        click(str(R.string.action_get_started))
        waitForText(str(R.string.onb_blocking_title))
        click(str(R.string.action_skip))
        waitForText(str(R.string.onb_coin_title))
        click(str(R.string.action_skip))
        waitForText(str(R.string.onb_apps_title))
        click(str(R.string.action_finish))
        waitForText(str(R.string.home_idle_title))
        assertTrue(container.prefs.onboardingComplete.value)
    }

    @Test
    fun onboardingFinishWritesSelectedAppsAndNothingBefore() {
        setOnboardingComplete(false)
        // YouTube and Instagram are installed; LinkedIn and Facebook (also suggested) are not.
        RoboSupport.installLauncherApps(youtube, instagram, other)
        launch()
        goToOnboardingStep4()
        waitForText(youtube)

        node(youtube).assertIsOn()
        node(instagram).assertIsOn()
        node(other).assertIsOff()
        assertTrue(container.blockedAppRepository.blockedPackages.value.isEmpty())

        node(instagram).performClick()
        node(other).performClick()
        pump(300)
        assertTrue("nothing is written before Finish", container.blockedAppRepository.blockedPackages.value.isEmpty())
        assertFalse(container.prefs.onboardingComplete.value)

        click(str(R.string.action_finish))
        waitFor("onboarding to complete") { container.prefs.onboardingComplete.value }
        assertEquals(setOf(youtube, other), container.blockedAppRepository.blockedPackages.value)
    }

    // ---- tabs and settings ----

    @Test
    fun tabsShowTheirTitlesAndSettingsOpensAndReturns() {
        seed()
        launch()
        waitForText(str(R.string.home_idle_title))

        click(str(R.string.nav_apps))
        waitForText(str(R.string.apps_title))
        click(str(R.string.nav_coins))
        waitFor("Coins title") { rule.onAllNodesWithText(str(R.string.coins_title)).fetchSemanticsNodes().size == 2 }
        click(str(R.string.nav_history))
        waitFor("History title") { rule.onAllNodesWithText(str(R.string.history_title)).fetchSemanticsNodes().size == 2 }
        click(str(R.string.nav_home))
        waitForText(str(R.string.home_idle_title))

        rule.onNodeWithContentDescription(str(R.string.cd_settings)).performClick()
        pump(500)
        waitForText(str(R.string.settings_section_blocking))
        rule.onNodeWithContentDescription(str(R.string.cd_back)).performClick()
        pump(500)
        waitForText(str(R.string.home_idle_title))
    }

    // ---- websites ----

    @Test
    fun appsOpensWebsitesAndBackReturns() {
        seed()
        launch(Routes.APPS)
        waitForText(str(R.string.apps_title))
        waitForText(app.resources.getQuantityString(R.plurals.apps_websites_count, 4, 4))
        click(str(R.string.apps_websites_row))
        waitForText(str(R.string.websites_title))
        waitForText("youtube.com")
        assertFalse("no bottom bar", shown(str(R.string.nav_coins)))
        rule.onNodeWithContentDescription(str(R.string.cd_back)).performClick()
        pump(500)
        waitForText(str(R.string.apps_title))
        waitGone(str(R.string.websites_title))
    }

    @Test
    fun websitesAddsRejectsAndRemovesWhenIdle() {
        seed()
        launch(Routes.WEBSITES)
        waitForText(str(R.string.websites_title))
        node(str(R.string.websites_add)).assertIsNotEnabled()

        rule.onNode(hasSetTextAction()).performTextReplacement("https://www.Reddit.com/r/all")
        pump(300)
        click(str(R.string.websites_add))
        waitFor("site to be added") { "reddit.com" in container.blockedSiteRepository.blockedDomains.value }
        waitForText("reddit.com")

        rule.onNode(hasSetTextAction()).performTextReplacement("youtube.com")
        pump(300)
        click(str(R.string.websites_add))
        waitForText(str(R.string.websites_error_duplicate, "youtube.com"))

        rule.onNode(hasSetTextAction()).performTextReplacement("not a site")
        pump(300)
        click(str(R.string.websites_add))
        waitForText(str(R.string.websites_error_invalid))

        rule.onNodeWithContentDescription(str(R.string.websites_remove, "reddit.com")).performClick()
        waitFor("site to be removed") { "reddit.com" !in container.blockedSiteRepository.blockedDomains.value }
    }

    @Test
    fun websitesWhileLockedCannotRemoveButCanAdd() {
        seed(locked = true)
        launch(Routes.WEBSITES)
        waitForText(str(R.string.websites_locked_notice))
        rule.onNodeWithContentDescription(str(R.string.websites_remove, "youtube.com")).assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextReplacement("reddit.com")
        pump(300)
        click(str(R.string.websites_add))
        waitFor("site to be added") { "reddit.com" in container.blockedSiteRepository.blockedDomains.value }
        assertTrue("youtube.com" in container.blockedSiteRepository.blockedDomains.value)
    }

    @Test
    fun websitesLeftOpenDoesNotReturnWhenCoinsTabIsSelected() =
        leftOpenRouteIsGoneAfterTabSelect(Routes.WEBSITES, str(R.string.websites_title))

    // ---- emergency unlock ----

    @Test
    fun emergencyUnlockAfterCountdownEndsSessionAsEmergencyAndCloses() {
        seed(locked = true)
        launch(Routes.EMERGENCY)
        click(str(R.string.emergency_start, 60))
        waitForText(str(R.string.emergency_stay))
        // The countdown reads the real clock (Robolectric does not advance System.currentTimeMillis), so wait it out.
        waitFor("countdown to finish", timeoutMs = 120_000) { shown(str(R.string.emergency_unlock_now)) }
        click(str(R.string.emergency_unlock_now))
        waitFor("session to end") { container.sessionRepository.activeFor(RoboSupport.FOCUS) == null }
        val ended = runBlocking { container.sessionRepository.sessions.first() }.first()
        assertEquals(EndReason.EMERGENCY, ended.endReason)
        waitGone(str(R.string.emergency_unlock_now))
        waitForText(str(R.string.home_idle_title))
    }

    @Test
    fun pausingDuringCountdownResetsIt() {
        seed(locked = true)
        launch(Routes.EMERGENCY)
        click(str(R.string.emergency_start, 60))
        repeat(5) { pump(1_000) }
        waitForText(str(R.string.emergency_stay))

        scenario!!.moveToState(Lifecycle.State.STARTED)
        pump(300)
        scenario!!.moveToState(Lifecycle.State.RESUMED)
        pump(600)

        waitForText(str(R.string.emergency_start, 60))
        assertFalse(shown(str(R.string.emergency_stay)))
        assertTrue(shown("60"))
    }

    @Test
    fun coinUnlockWhileEmergencyOpenClosesWithoutUsingAllowance() {
        val coin = seed(locked = true)
        launch(Routes.EMERGENCY)
        waitForText(str(R.string.emergency_start, 60))
        runBlocking { container.sessionRepository.end(RoboSupport.FOCUS, EndReason.COIN, coin.id) }
        waitForText(str(R.string.home_idle_title))
        waitGone(str(R.string.emergency_start, 60))
        val status = runBlocking { container.sessionRepository.emergencyStatus.first() }
        assertEquals(0, status.used)
        assertNull(container.sessionRepository.activeFor(RoboSupport.FOCUS))
    }

    // ---- guards while locked ----

    @Test
    fun appsWhileLockedCannotRemoveButCanAdd() {
        seed(locked = true)
        launch(Routes.APPS)
        waitForText(youtube)
        node(str(R.string.apps_locked_notice)).assertExists()
        node(youtube).assertIsOn().assertIsNotEnabled()
        node(youtube).performClick()
        pump(300)
        assertTrue(youtube in container.blockedAppRepository.blockedPackages.value)

        node(other).assertIsOff()
        node(other).performClick()
        waitFor("app to be added") { other in container.blockedAppRepository.blockedPackages.value }
        assertTrue(youtube in container.blockedAppRepository.blockedPackages.value)
    }

    // v1.2 (SPEC 13.5): "Add coin" stays enabled while locked, because a coin can always go to a new profile.
    @Test
    fun coinsWhileLockedDisableDeleteButAddAndRenameStayAvailable() {
        val coin = seed(locked = true)
        launch(Routes.COINS)
        waitForText("Desk coin")
        waitForText(str(R.string.coins_locked_notice))
        node(str(R.string.action_add_coin)).assertIsEnabled()

        rule.onNodeWithContentDescription(str(R.string.cd_more)).performClick()
        pump(300)
        waitForText(str(R.string.coin_delete))
        node(str(R.string.coin_delete)).assertIsNotEnabled()
        node(str(R.string.coin_rename)).assertIsEnabled()

        // A text field inside a dialog window never becomes idle under Robolectric, so the dialog itself is not
        // driven here; the rename the dialog triggers is exercised through the screen's ViewModel instead.
        val vm = com.focuscoin.app.ui.coins.CoinsViewModel(app, container)
        vm.rename(coin.id, "Renamed")
        waitFor("coin to be renamed") {
            runBlocking { container.coinRepository.coins.first() }.single { it.id == coin.id }.name == "Renamed"
        }
        vm.delete(coin.id)
        pump(500)
        assertEquals(1, runBlocking { container.coinRepository.coins.first() }.size)
    }

    // ---- add coin ----

    private fun scan(uid: String) {
        runBlocking { container.nfcRouter.route(ScannedTag(uid, null)) }
        pump(300)
    }

    @Test
    fun addCoinNewUidGoesToNameStepAndSaves() {
        seed()
        launch(Routes.ADD_COIN)
        waitForText(str(R.string.add_coin_title))
        scan("04AABBCCDDEEFF")
        waitForText(str(R.string.add_coin_name_title))
        waitForText(str(R.string.add_coin_write_failed)) // simulated tags cannot be written
        node(str(R.string.action_save_coin)).performClick()
        waitFor("coin to be saved") { runBlocking { container.coinRepository.coins.first() }.size == 2 }
        val saved = runBlocking { container.coinRepository.coins.first() }.last()
        assertEquals("04AABBCCDDEEFF", saved.uidHex)
        assertEquals(str(R.string.add_coin_default_name, 2), saved.name)
        assertFalse(saved.launchRecordWritten)
        waitForText(str(R.string.home_idle_title))
    }

    @Test
    fun addCoinRegisteredUidShowsDuplicateMessage() {
        seed()
        launch(Routes.ADD_COIN)
        waitForText(str(R.string.add_coin_title))
        scan(deskUid)
        waitForText(str(R.string.add_coin_duplicate, "Desk coin"))
        assertFalse(shown(str(R.string.add_coin_name_title)))
        assertEquals(1, runBlocking { container.coinRepository.coins.first() }.size)
    }

    @Test
    fun addCoinBlankNameCannotBeSaved() {
        seed()
        launch(Routes.ADD_COIN)
        waitForText(str(R.string.add_coin_title))
        scan("04AABBCCDDEEFF")
        waitForText(str(R.string.add_coin_name_title))
        rule.onNode(hasSetTextAction()).performTextReplacement("   ")
        pump(300)
        node(str(R.string.action_save_coin)).assertIsNotEnabled()
        assertEquals(1, runBlocking { container.coinRepository.coins.first() }.size)
        rule.onAllNodesWithText(str(R.string.action_save_coin)).assertCountEquals(1)
    }

    // ---- full-screen routes never survive a tab switch or a session ----

    private fun requestRoute(route: String) {
        scenario!!.onActivity {
            MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java)
                .apply { isAccessible = true }
                .invoke(it, MainActivity.routeIntent(it, route))
        }
        pump(500)
    }

    private fun leftOpenRouteIsGoneAfterTabSelect(route: String, title: String) {
        seed()
        launch()
        waitForText(str(R.string.home_idle_title))
        requestRoute(route)
        waitForText(title)
        requestRoute(Routes.HOME)
        waitGone(title)
        waitForText(str(R.string.home_idle_title))
        node(str(R.string.nav_coins)).performClick()
        pump(500)
        waitForText("Desk coin")
        assertFalse(shown(title))
    }

    @Test
    fun addCoinLeftOpenDoesNotReturnWhenCoinsTabIsSelected() =
        leftOpenRouteIsGoneAfterTabSelect(Routes.ADD_COIN, str(R.string.add_coin_title))

    @Test
    fun settingsLeftOpenDoesNotReturnWhenCoinsTabIsSelected() =
        leftOpenRouteIsGoneAfterTabSelect(Routes.SETTINGS, str(R.string.settings_title))

    @Test
    fun emergencyLeftOpenDoesNotReturnWhenCoinsTabIsSelected() =
        leftOpenRouteIsGoneAfterTabSelect(Routes.EMERGENCY, str(R.string.emergency_title))

    private fun routeGoesToTapHandler(): Boolean {
        val result = kotlinx.coroutines.CompletableDeferred<com.focuscoin.app.nfc.NfcRouter.Result>()
        container.scope.launch { result.complete(container.nfcRouter.route(ScannedTag("04FFFFFFFFFFFF", null))) }
        waitFor("route result") { result.isCompleted }
        return result.getCompleted() is com.focuscoin.app.nfc.NfcRouter.Result.Outcome
    }

    // v1.1 closed add coin while LOCKED. v1.2 (R6, SPEC 13.5): it opens and holds the scanner, the LOCKED
    // profile's row is disabled with "Locked", and "New profile" is the default because no profile is idle.
    @Test
    fun addCoinRequestedWhileLockedOffersOnlyANewProfile() {
        seed(locked = true)
        launch()
        waitForText(str(R.string.home_locked_title))
        requestRoute(Routes.ADD_COIN)
        waitForText(str(R.string.add_coin_title))
        scan("04AABBCCDDEEFF")
        waitForText(str(R.string.add_coin_profile_group))
        assertFalse("the scanner holds taps while add coin is open", routeGoesToTapHandler())
        radio("Focus").assertIsNotEnabled()
        waitForText(str(R.string.profile_status_locked))
        radio(str(R.string.add_coin_new_profile)).assertIsSelected()
        waitForText(str(R.string.profile_name_label))
    }

    // v1.1 closed add coin when a session started. v1.2: the screen stays, the profile that just locked is
    // disabled and the choice falls back to the default ("New profile", as no profile is idle).
    @Test
    fun sessionStartingWhileAddCoinIsOpenDisablesThatProfile() {
        val coin = seed()
        launch(Routes.ADD_COIN)
        waitForText(str(R.string.add_coin_title))
        scan("04AABBCCDDEEFF")
        waitForText(str(R.string.add_coin_profile_group))
        radio("Focus").assertIsSelected().assertIsEnabled()
        runBlocking { container.sessionRepository.start(RoboSupport.FOCUS, coin.id) }
        waitFor("Focus row to be disabled") { runCatching { radio("Focus").assertIsNotEnabled() }.isSuccess }
        radio(str(R.string.add_coin_new_profile)).assertIsSelected()
        assertTrue(shown(str(R.string.add_coin_name_title)))
        assertFalse("the scanner is still held", routeGoesToTapHandler())
    }

    // ---- profiles (SPEC 13.5, 13.7) ----

    private val nightUid = "04AABBCCDDEEFF"

    /** The `seed2` shape: a second profile "Night" with its switch off, the coin "Night coin" and two websites. */
    private fun seedNight(locked: Boolean = false): Long = runBlocking {
        val added = container.coinRepository.addToNewProfile(nightUid, "Night coin", true, "Night").coin!!
        val night = added.profileId
        container.profileRepository.setAllowEmergency(night, false)
        container.blockedSiteRepository.add(night, "example.com")
        container.blockedSiteRepository.add(night, "example.org")
        if (locked) container.sessionRepository.start(night, added.id)
        night
    }

    private fun radio(text: String): SemanticsNodeInteraction =
        rule.onNode(hasText(text) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))

    private fun switchNode(): SemanticsNodeInteraction =
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch) and hasClickAction())

    @Test
    fun appsOpensProfileSettingsForTheSelectedProfileAndBackReturns() {
        seed()
        val night = seedNight()
        launch(Routes.APPS)
        waitForText(str(R.string.apps_title))
        radio("Night").performClick()
        pump(500)
        radio("Night").assertIsSelected()
        click(str(R.string.apps_profile_settings_row))
        waitForText(str(R.string.profile_rename))
        assertTrue(shown(str(R.string.profile_emergency_off)))
        assertFalse("no bottom bar", shown(str(R.string.nav_coins)))
        assertEquals(night, container.profileRepository.find(night)?.id)
        rule.onNodeWithContentDescription(str(R.string.cd_back)).performClick()
        pump(500)
        waitGone(str(R.string.profile_rename))
        waitForText(str(R.string.apps_title))
        radio("Night").assertIsSelected()
    }

    @Test
    fun addCoinIntoANewProfileOpensTheAppsTabOnThatProfile() {
        seed()
        launch(Routes.ADD_COIN)
        waitForText(str(R.string.add_coin_title))
        scan(nightUid)
        waitForText(str(R.string.add_coin_profile_group))
        radio(str(R.string.add_coin_new_profile)).performClick()
        pump(300)
        waitForText(str(R.string.profile_name_label))
        rule.onAllNodes(hasSetTextAction())[1].performTextReplacement("Night")
        pump(300)
        node(str(R.string.action_save_coin)).performClick()
        waitFor("profile and coin to be saved") { container.profileRepository.profiles.value.size == 2 }
        val night = container.profileRepository.profiles.value.last()
        assertEquals("Night", night.name)
        assertEquals(night.id, runBlocking { container.coinRepository.findByUid(nightUid) }!!.profileId)
        waitForText(str(R.string.apps_title))
        waitFor("Night chip to be selected") { runCatching { radio("Night").assertIsSelected() }.isSuccess }
        waitForText(str(R.string.apps_websites_none))
        assertTrue(container.blockedAppRepository.packagesOf(night.id).isEmpty())
    }

    @Test
    fun addCoinNewProfileNameErrorsAreShownOnSaveAndCreateNothing() {
        seed()
        launch(Routes.ADD_COIN)
        waitForText(str(R.string.add_coin_title))
        scan(nightUid)
        waitForText(str(R.string.add_coin_profile_group))
        radio(str(R.string.add_coin_new_profile)).performClick()
        pump(300)
        node(str(R.string.action_save_coin)).performClick()
        pump(300)
        waitForText(str(R.string.profile_name_empty))
        rule.onAllNodes(hasSetTextAction())[1].performTextReplacement("  focus ")
        pump(300)
        node(str(R.string.action_save_coin)).performClick()
        waitForText(str(R.string.profile_name_duplicate, "Focus"))
        assertEquals(1, container.profileRepository.profiles.value.size)
        assertNull(runBlocking { container.coinRepository.findByUid(nightUid) })
    }

    @Test
    fun addCoinDefaultsToTheFirstIdleProfileAndSavesThere() {
        seed(locked = true)
        val night = seedNight()
        launch(Routes.ADD_COIN)
        waitForText(str(R.string.add_coin_title))
        scan("04CAFEBABE0001")
        waitForText(str(R.string.add_coin_profile_group))
        radio("Focus").assertIsNotEnabled()
        radio("Night").assertIsSelected()
        node(str(R.string.action_save_coin)).performClick()
        waitFor("coin to be saved") { runBlocking { container.coinRepository.findByUid("04CAFEBABE0001") } != null }
        assertEquals(night, runBlocking { container.coinRepository.findByUid("04CAFEBABE0001") }!!.profileId)
        waitGone(str(R.string.add_coin_name_title))
    }

    @Test
    fun appsChipsSelectAProfileAndTheListActsOnIt() {
        seed()
        val night = seedNight()
        launch(Routes.APPS)
        waitForText(youtube)
        node(youtube).assertIsOn()
        radio("Focus").assertIsSelected()
        radio("Night").performClick()
        pump(500)
        waitForText(app.resources.getQuantityString(R.plurals.apps_websites_count, 2, 2))
        node(youtube).assertIsOff()
        node(other).performClick()
        waitFor("app to be added to Night") { other in container.blockedAppRepository.packagesOf(night) }
        assertEquals(setOf(youtube), container.blockedAppRepository.packagesOf(RoboSupport.FOCUS))
    }

    @Test
    fun websitesRouteActsOnTheGivenProfileAndNamesIt() {
        seed()
        val night = seedNight()
        launch(Routes.WEBSITES, listOf(night))
        waitForText(str(R.string.websites_title))
        waitForText("example.org")
        assertTrue("profile name above the title", shown("Night"))
        assertFalse(shown("youtube.com"))
    }

    @Test
    fun profileSettingsSwitchCannotBeTurnedOnAndDeleteIsRefusedWhileLocked() {
        seed()
        val night = seedNight(locked = true)
        launch(Routes.PROFILE, listOf(night))
        waitForText(str(R.string.profile_emergency_locked))
        switchNode().assertIsOff().assertIsNotEnabled()
        node(str(R.string.profile_delete)).assertIsNotEnabled()
        waitForText(str(R.string.profile_delete_locked))
        switchNode().performClick()
        pump(300)
        assertFalse(container.profileRepository.find(night)!!.allowEmergency)
    }

    @Test
    fun profileSettingsSwitchTogglesWhenIdleAndTheOnlyProfileCannotBeDeleted() {
        seed()
        launch(Routes.PROFILE, listOf(RoboSupport.FOCUS))
        waitForText(str(R.string.profile_emergency_on))
        waitForText(str(R.string.profile_delete_only))
        node(str(R.string.profile_delete)).assertIsNotEnabled()
        switchNode().assertIsOn().performClick()
        waitFor("switch off") { container.profileRepository.find(RoboSupport.FOCUS)?.allowEmergency == false }
        waitForText(str(R.string.profile_emergency_off))
    }

    @Test
    fun deletingAProfileReturnsToTheAppsTabOnTheFirstProfile() {
        seed()
        val night = seedNight()
        launch(Routes.PROFILE, listOf(night))
        click(str(R.string.profile_delete))
        waitForText(str(R.string.profile_delete_body))
        click(str(R.string.coin_delete))
        waitFor("profile to be deleted") { container.profileRepository.find(night) == null }
        waitForText(str(R.string.apps_title))
        waitForText(youtube)
        node(youtube).assertIsOn()
        assertNull(runBlocking { container.coinRepository.findByUid(nightUid) })
        assertTrue("single-profile: no chips", rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun homeMultiProfileShowsACardPerProfileAndACardOpensAppsOnIt() {
        seed()
        seedNight()
        launch()
        waitForText("Night")
        waitForText("1 app, 4 websites")
        waitForText("2 websites")
        assertTrue("the unlocked multi-profile hero keeps its body", shown(str(R.string.home_idle_body)))
        click("Night")
        waitForText(str(R.string.apps_title))
        waitFor("Night chip to be selected") { runCatching { radio("Night").assertIsSelected() }.isSuccess }
    }

    @Test
    fun homeCardEmergencyUnlockOpensTheScreenForThatProfileOnly() {
        seed(locked = true)
        seedNight(locked = true)
        launch()
        waitForText("Night")
        // Focus allows emergency unlock, Night does not, and the multi-profile hero has none of its own.
        rule.onAllNodesWithText(str(R.string.action_emergency_unlock)).assertCountEquals(1)
        assertFalse(shown(str(R.string.home_locked_hint)))
        click(str(R.string.action_emergency_unlock))
        waitForText(str(R.string.emergency_ends_profile, "Focus"))
        assertFalse(shown(str(R.string.emergency_which_profile)))
    }

    @Test
    fun emergencyFromTheBlockScreenOffersEveryBlockingProfileWithTheSwitchedOffOneDisabled() {
        seed(locked = true)
        val night = seedNight(locked = true)
        launch(Routes.EMERGENCY, listOf(RoboSupport.FOCUS, night))
        waitForText(str(R.string.emergency_which_profile))
        radio("Focus").assertIsSelected().assertIsEnabled()
        radio("Night").assertIsNotEnabled()
        waitForText(str(R.string.emergency_profile_off))
        waitForText(str(R.string.emergency_ends_profile, "Focus"))
        click(str(R.string.emergency_start, 60))
        waitForText(str(R.string.emergency_stay))
        radio("Focus").assertIsNotEnabled()
        // "Keep session locked" returns to the choice instead of closing.
        click(str(R.string.emergency_keep))
        waitForText(str(R.string.emergency_start, 60))
        radio("Focus").assertIsEnabled()
        assertTrue(shown(str(R.string.emergency_which_profile)))
    }

    @Test
    fun debugRouteProfileOpensProfileSettings() {
        seed()
        val night = seedNight()
        assertTrue(Routes.PROFILE in Routes.ALL)
        val intent = Intent(app, com.focuscoin.app.debug.DebugActivity::class.java)
            .putExtra("cmd", "route").putExtra("route", Routes.PROFILE).putExtra("profileId", night)
        val controller = org.robolectric.Robolectric.buildActivity(com.focuscoin.app.debug.DebugActivity::class.java, intent).create()
        RoboSupport.pumpUntil(what = "debug route to finish") { controller.get().isFinishing }
        val started = shadowOf(app).nextStartedActivity
        assertEquals(Routes.PROFILE, started.getStringExtra(MainActivity.EXTRA_ROUTE))
        rule.mainClock.autoAdvance = false
        scenario = ActivityScenario.launch(started.setClass(app, MainActivity::class.java))
        pump(600)
        waitForText(str(R.string.profile_rename))
        waitForText("Night")
    }

    // ---- app PIN (SPEC 14.5, 14.9) ----

    private val pin = "1234"

    /** A PIN is set and the app has left the foreground once (P2). */
    private fun lockWithPin() {
        assertTrue(runBlocking { container.pinStore.set(pin) })
        container.appLock.relock()
        assertTrue(container.appLock.locked.value)
    }

    /** Short waits for the PIN cases, so a miss fails in seconds. */
    private fun waitShort(text: String) = waitFor("text \"$text\"", timeoutMs = 8_000) { shown(text) }

    /** A tap that may reach TapHandler: launched off the blocked main thread (see AppPinTest.scan). */
    private fun tap(uid: String) {
        val job = container.scope.launch { container.nfcRouter.route(ScannedTag(uid, null)) }
        waitFor("tap $uid to be handled", timeoutMs = 5_000) { job.isCompleted }
        pump(300)
    }

    private fun enterPin(digits: String) {
        digits.forEach { d ->
            waitFor("key $d enabled", timeoutMs = 5_000) { runCatching { node(d.toString()).assertIsEnabled() }.isSuccess }
            node(d.toString()).performClick()
            pump(50)
        }
        pump(300)
    }

    private fun assertNothingBehindThePin() {
        assertFalse("no bottom bar", shown(str(R.string.nav_home)))
        assertFalse(shown(str(R.string.home_idle_title)))
        assertFalse(shown(str(R.string.home_locked_title)))
        assertFalse(shown(str(R.string.apps_title)))
        assertFalse(shown(str(R.string.settings_title)))
    }

    @Test
    fun lockedAppShowsThePinScreenAndTheRightPinOpensHome() {
        seed()
        lockWithPin()
        launch()
        waitShort(str(R.string.pin_enter_title))
        waitShort(str(R.string.pin_forgot))
        assertNothingBehindThePin()
        enterPin("1111")
        waitShort(str(R.string.pin_wrong))
        assertTrue(container.appLock.locked.value)
        assertNothingBehindThePin()
        enterPin(pin)
        waitShort(str(R.string.home_idle_title))
        assertFalse(container.appLock.locked.value)
        assertFalse(shown(str(R.string.pin_enter_title)))
    }

    @Test
    fun anAppsRequestWhileLockedShowsThePinScreenThenApps() {
        seed()
        lockWithPin()
        launch(Routes.APPS)
        waitShort(str(R.string.pin_enter_title))
        assertNothingBehindThePin()
        enterPin(pin)
        waitShort(str(R.string.apps_title))
        waitShort(youtube)
    }

    /** The tap result's "Add coin" while locked: the PIN screen shows and the add-coin scanner is never registered. */
    @Test
    fun aTapResultRequestWhileLockedWaitsBehindThePin() {
        seed()
        launch()
        waitShort(str(R.string.home_idle_title))
        container.appLock.relock() // no PIN yet: nothing happens
        assertFalse(container.appLock.locked.value)
        lockWithPin()
        pump(300)
        waitShort(str(R.string.pin_enter_title))
        requestRoute(Routes.ADD_COIN)
        assertTrue(shown(str(R.string.pin_enter_title)))
        assertFalse(shown(str(R.string.add_coin_title)))
        assertTrue("add coin is not composed, so its scanner is not registered", routeGoesToTapHandler())
        enterPin(pin)
        waitShort(str(R.string.add_coin_title))
        // The scanner registers once the add-coin entry is resumed, after the screen's fade-in.
        waitFor("now the scanner holds taps", timeoutMs = 8_000) { !routeGoesToTapHandler() }
    }

    @Test
    fun emergencyWhileLockedShowsWithoutThePinAndClosingItShowsThePinScreen() {
        seed(locked = true)
        lockWithPin()
        launch(Routes.EMERGENCY)
        waitShort(str(R.string.emergency_start, 60))
        assertFalse(shown(str(R.string.pin_enter_title)))
        assertFalse("no bottom bar", shown(str(R.string.nav_home)))
        rule.onNodeWithContentDescription(str(R.string.cd_close)).performClick()
        pump(500)
        waitShort(str(R.string.pin_enter_title))
        assertNothingBehindThePin()
        enterPin(pin)
        waitShort(str(R.string.home_locked_title))
        assertFalse("the emergency request is not replayed", shown(str(R.string.emergency_start, 60)))
    }

    @Test
    fun forgotPinThenACoinThenANewPinOpensTheApp() {
        seed()
        lockWithPin()
        launch()
        click(str(R.string.pin_forgot))
        waitShort(str(R.string.pin_reset_title))
        val sessionsBefore = runBlocking { container.database.sessionDao().observeAll().first() }
        val profilesBefore = container.profileRepository.profiles.value

        tap("04FFFFFFFFFFFF")
        waitShort(str(R.string.pin_reset_unregistered))
        tap(deskUid)
        waitShort(str(R.string.pin_choose_title))
        assertNull("the coin tap locked nothing", container.sessionRepository.activeFor(RoboSupport.FOCUS))
        assertEquals(sessionsBefore, runBlocking { container.database.sessionDao().observeAll().first() })
        assertEquals(profilesBefore, container.profileRepository.profiles.value)
        assertEquals("the old PIN is still valid", com.focuscoin.app.data.PinStore.Result.Ok, runBlocking { container.pinStore.verify(pin) })

        enterPin("5678")
        waitShort(str(R.string.pin_confirm_title))
        enterPin("5678")
        waitShort(str(R.string.home_idle_title))
        waitShort(str(R.string.pin_snackbar_changed))
        assertFalse(container.appLock.locked.value)
        assertEquals(com.focuscoin.app.data.PinStore.Result.Ok, runBlocking { container.pinStore.verify("5678") })
        assertEquals(com.focuscoin.app.data.PinStore.Result.Wrong, runBlocking { container.pinStore.verify(pin) })
    }
}
