package com.focuscoin.app.robo

import android.content.Intent
import android.os.Looper
import android.view.WindowManager
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.focuscoin.app.R
import com.focuscoin.app.data.Coin
import com.focuscoin.app.data.PinStore
import com.focuscoin.app.debug.DebugActivity
import com.focuscoin.app.nfc.ScannedTag
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.navigation.Routes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

/**
 * SPEC 14.5–14.9 app PIN on the real MainActivity, container, DataStore and Room: the Settings flows,
 * FLAG_SECURE (P6), a persisted wait (P4), the coin reset (P5) and the debug hooks (14.8).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = Shots.PIXEL_6)
class AppPinTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null
    private val container get() = RoboSupport.container
    private val app get() = RoboSupport.app
    private val deskUid = "04A1B2C3D4E5F6"
    private val pin = "1234"

    @After
    fun tearDown() {
        scenario?.close()
        runBlocking { container.pinStore.clear() }
        container.setSecureDisabled(false)
    }

    // ---- helpers ----

    private fun str(@StringRes id: Int, vararg args: Any) = app.getString(id, *args)

    private fun pump(ms: Long = 100) {
        rule.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    }

    // Short on purpose: a miss fails in seconds instead of hanging the run.
    private fun waitFor(what: String, timeoutMs: Long = 8_000, condition: () -> Boolean) {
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

    private fun click(text: String) {
        waitForText(text)
        rule.onNodeWithText(text).performClick()
        pump(400)
    }

    private fun enterPin(digits: String) {
        digits.forEach { d ->
            waitFor("key $d enabled") { runCatching { rule.onNodeWithText(d.toString()).assertIsEnabled() }.isSuccess }
            rule.onNodeWithText(d.toString()).performClick()
            pump(50)
        }
        pump(300)
    }

    private fun seed(locked: Boolean = false): Coin {
        runBlocking { container.prefs.setOnboardingComplete(true) }
        waitFor("prefs") { container.prefs.onboardingComplete.value }
        val coin = runBlocking {
            val added = container.coinRepository.add(deskUid, "Desk coin", true, RoboSupport.FOCUS).coin!!
            container.blockedAppRepository.add(RoboSupport.FOCUS, "com.google.android.youtube")
            if (locked) container.sessionRepository.start(RoboSupport.FOCUS, added.id)
            added
        }
        RoboSupport.enableService()
        return coin
    }

    private fun launch(route: String? = null) {
        rule.mainClock.autoAdvance = false
        val intent = Intent(app, MainActivity::class.java)
        if (route != null) intent.putExtra(MainActivity.EXTRA_ROUTE, route)
        scenario = ActivityScenario.launch(intent)
        pump(600)
    }

    private fun secure(): Boolean {
        var on = false
        scenario!!.onActivity { on = (it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0 }
        return on
    }

    private fun lockWithPin() {
        assertTrue(runBlocking { container.pinStore.set(pin) })
        container.appLock.relock()
    }

    /**
     * A tap from reader mode. Never `runBlocking` here: on this (main) thread a tap that reaches TapHandler
     * resumes from Room by posting to the main looper, which a blocked main thread never runs.
     */
    private fun scan(uid: String) {
        val job = container.scope.launch { container.nfcRouter.dispatch(app, ScannedTag(uid, null)) }
        waitFor("tap $uid to be handled", timeoutMs = 5_000) { job.isCompleted }
        pump(300)
    }

    private fun drainStartedActivities() {
        while (shadowOf(app).nextStartedActivity != null) Unit
    }

    // ---- Settings (SPEC 14.7) and FLAG_SECURE (P6) ----

    /** P7: a PIN can be set while a profile is LOCKED; it does not lock the app; FLAG_SECURE comes on at once. */
    @Test
    fun setPinFromSettingsDuringASession() {
        seed(locked = true)
        launch(Routes.SETTINGS)
        waitForText(str(R.string.settings_section_privacy))
        waitForText(str(R.string.settings_app_pin))
        assertFalse("no PIN, no FLAG_SECURE", secure())
        click(str(R.string.pin_action_set))
        waitForText(str(R.string.pin_choose_title))
        waitForText(str(R.string.pin_choose_body))
        enterPin(pin)
        waitForText(str(R.string.pin_confirm_title))
        assertFalse("nothing is saved before the second entry", container.pinStore.isSet.value)
        enterPin(pin)
        waitForText(str(R.string.pin_snackbar_set))
        waitForText(str(R.string.pin_forget_caption))
        assertTrue(container.pinStore.isSet.value)
        assertTrue("FLAG_SECURE right after the PIN is set", secure())
        assertFalse("P7: setting a PIN does not lock the app", container.appLock.locked.value)
        assertNotNull("the session is untouched", container.sessionRepository.activeFor(RoboSupport.FOCUS))
    }

    @Test
    fun aMismatchGoesBackToChooseWithTheError() {
        seed()
        launch(Routes.SETTINGS)
        click(str(R.string.pin_action_set))
        enterPin(pin)
        waitForText(str(R.string.pin_confirm_title))
        enterPin("4321")
        waitForText(str(R.string.pin_mismatch))
        waitForText(str(R.string.pin_choose_title))
        assertFalse(container.pinStore.isSet.value)
        enterPin("2468")
        enterPin("2468")
        waitForText(str(R.string.pin_snackbar_set))
        assertEquals(PinStore.Result.Ok, runBlocking { container.pinStore.verify("2468") })
    }

    @Test
    fun changeAsksForTheCurrentPinThenANewOne() {
        seed()
        assertTrue(runBlocking { container.pinStore.set(pin) })
        launch(Routes.SETTINGS)
        assertTrue(secure())
        click(str(R.string.pin_action_change))
        waitForText(str(R.string.pin_current_title))
        enterPin("0000")
        waitForText(str(R.string.pin_wrong))
        enterPin(pin)
        waitForText(str(R.string.pin_choose_title))
        enterPin("5678")
        enterPin("5678")
        waitForText(str(R.string.pin_snackbar_changed))
        assertEquals(PinStore.Result.Ok, runBlocking { container.pinStore.verify("5678") })
        assertTrue(secure())
    }

    @Test
    fun turnOffRemovesThePinAndFlagSecure() {
        seed()
        assertTrue(runBlocking { container.pinStore.set(pin) })
        launch(Routes.SETTINGS)
        assertTrue(secure())
        click(str(R.string.pin_action_turn_off))
        waitForText(str(R.string.pin_current_title))
        enterPin(pin)
        waitForText(str(R.string.pin_snackbar_off))
        assertFalse(container.pinStore.isSet.value)
        waitFor("FLAG_SECURE cleared") { !secure() }
        waitForText(str(R.string.pin_action_set))
    }

    @Test
    fun closingAFlowChangesNothing() {
        seed()
        assertTrue(runBlocking { container.pinStore.set(pin) })
        launch(Routes.SETTINGS)
        click(str(R.string.pin_action_turn_off))
        waitForText(str(R.string.pin_current_title))
        rule.onNodeWithContentDescription(str(R.string.cd_close)).performClick()
        pump(400)
        waitForText(str(R.string.pin_forget_caption))
        assertTrue(container.pinStore.isSet.value)
    }

    @Test
    fun theDebugSecureHookDropsFlagSecureUntilTurnedBackOn() {
        seed()
        lockWithPin()
        launch()
        waitForText(str(R.string.pin_enter_title))
        assertTrue(secure())
        debug("secure", Intent().putExtra("on", false))
        waitFor("FLAG_SECURE dropped") { !secure() }
        debug("secure", Intent().putExtra("on", true))
        waitFor("FLAG_SECURE back") { secure() }
    }

    // ---- P4: the wait survives a restart ----

    @Test
    fun aWaitStartedBeforeLaunchDisablesTheKeypad() {
        seed()
        lockWithPin()
        repeat(4) { assertEquals(PinStore.Result.Wrong, runBlocking { container.pinStore.verify("0000") }) }
        assertTrue(runBlocking { container.pinStore.verify("0000") } is PinStore.Result.Wait)
        launch()
        waitFor("wait line") { rule.onAllNodesWithText("Try again in", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("1").assertIsNotEnabled()
        rule.onNodeWithContentDescription(str(R.string.cd_pin_delete)).assertIsNotEnabled()
        assertTrue(container.appLock.locked.value)
    }

    @Test
    fun theFifthWrongEntryOnThePinScreenStartsTheWait() {
        seed()
        lockWithPin()
        launch()
        repeat(4) {
            enterPin("0000")
            waitForText(str(R.string.pin_wrong))
        }
        enterPin("0000")
        waitFor("wait line") { rule.onAllNodesWithText("Try again in", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("5").assertIsNotEnabled()
        assertEquals(5, runBlocking { container.pinStore.wrongCount() })
    }

    // ---- P5: the coin reset ----

    /** SPEC 14.9: a coin on the reset screen leaves every profile's state and the session table unchanged. */
    @Test
    fun aRegisteredCoinOnTheResetScreenWritesNoSessionAndChangesNoProfile() {
        val coin = seed(locked = true)
        lockWithPin()
        launch()
        click(str(R.string.pin_forgot))
        waitForText(str(R.string.pin_reset_title))
        val sessions = runBlocking { container.database.sessionDao().observeAll().first() }
        val profiles = container.profileRepository.profiles.value
        val blocks = container.activeBlocks.value
        val coins = runBlocking { container.coinRepository.coins.first() }
        drainStartedActivities()

        scan(coin.uidHex)
        waitForText(str(R.string.pin_choose_title))

        assertNull("no tap result", shadowOf(app).nextStartedActivity)
        assertEquals(sessions, runBlocking { container.database.sessionDao().observeAll().first() })
        assertEquals(profiles, container.profileRepository.profiles.value)
        assertEquals("Focus is still LOCKED", blocks, container.activeBlocks.value)
        assertNotNull(container.sessionRepository.activeFor(RoboSupport.FOCUS))
        assertEquals("not even the coin's last use changes", coins, runBlocking { container.coinRepository.coins.first() })
        assertTrue(container.appLock.locked.value)
    }

    @Test
    fun anUnregisteredCoinOnTheResetScreenChangesNothing() {
        seed()
        lockWithPin()
        launch()
        click(str(R.string.pin_forgot))
        waitForText(str(R.string.pin_reset_title))
        val sessions = runBlocking { container.database.sessionDao().observeAll().first() }
        val profiles = container.profileRepository.profiles.value
        val coins = runBlocking { container.coinRepository.coins.first() }
        drainStartedActivities()

        scan("04FFFFFFFFFFFF")
        waitForText(str(R.string.pin_reset_unregistered))

        assertNull("no tap result", shadowOf(app).nextStartedActivity)
        assertTrue(shown(str(R.string.pin_reset_title)))
        assertEquals(sessions, runBlocking { container.database.sessionDao().observeAll().first() })
        assertEquals(profiles, container.profileRepository.profiles.value)
        assertEquals(coins, runBlocking { container.coinRepository.coins.first() })
        assertEquals(PinStore.Result.Ok, runBlocking { container.pinStore.verify(pin) })
    }

    @Test
    fun cancelOnTheResetScreenReturnsToThePinScreen() {
        seed()
        lockWithPin()
        launch()
        click(str(R.string.pin_forgot))
        click(str(R.string.action_cancel))
        waitForText(str(R.string.pin_enter_title))
        // Off the reset screen a coin tap goes to TapHandler again (P3: taps work without the PIN).
        scan(deskUid)
        waitFor("coin tap to lock Focus") { container.sessionRepository.activeFor(RoboSupport.FOCUS) != null }
    }

    @Test
    fun theCoinResetClearsTheWrongCountAndTheWait() {
        seed()
        lockWithPin()
        repeat(5) { runBlocking { container.pinStore.verify("0000") } }
        launch()
        click(str(R.string.pin_forgot))
        scan(deskUid)
        waitForText(str(R.string.pin_choose_title))
        enterPin("8642")
        enterPin("8642")
        waitForText(str(R.string.pin_snackbar_changed))
        assertEquals(0, runBlocking { container.pinStore.wrongCount() })
        assertNull(container.pinStore.waitingUntil())
    }

    // ---- debug hooks (SPEC 14.8) ----

    private fun debug(cmd: String, extras: Intent = Intent()) {
        val intent = Intent(app, DebugActivity::class.java).putExtras(extras).putExtra("cmd", cmd)
        val controller = Robolectric.buildActivity(DebugActivity::class.java, intent).create()
        RoboSupport.pumpUntil(timeoutMs = 5_000, what = "debug $cmd to finish") { controller.get().isFinishing }
        pump(200)
    }

    @Test
    fun debugResetRemovesThePinAndUnlocks() {
        lockWithPin()
        debug("reset")
        assertFalse(container.pinStore.isSet.value)
        waitFor("unlocked") { !container.appLock.locked.value }
    }

    @Test
    fun debugRouteAcceptsSettings() {
        debug("route", Intent().putExtra("route", Routes.SETTINGS))
        val started = shadowOf(app).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component!!.className)
        assertEquals(Routes.SETTINGS, started.getStringExtra(MainActivity.EXTRA_ROUTE))
    }
}
