package com.focuscoin.app.robo

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.ui.pin.PinCallbacks
import com.focuscoin.app.ui.pin.PinScreen
import com.focuscoin.app.ui.pin.PinTitle
import com.focuscoin.app.ui.pin.PinUiState
import com.focuscoin.app.ui.pin.ResetCallbacks
import com.focuscoin.app.ui.pin.ResetPinScreen
import com.focuscoin.app.ui.pin.ResetUiState
import com.focuscoin.app.ui.settings.SettingsCallbacks
import com.focuscoin.app.ui.settings.SettingsScreen
import com.focuscoin.app.ui.settings.SettingsUiState
import com.focuscoin.app.ui.theme.FocusCoinTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** SPEC 14.9 pictures of the app PIN screens (14.7), plus their copy and keypad states. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = Shots.PIXEL_6)
class PinScreensScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val pinCallbacks = PinCallbacks({}, {})
    private val resetCallbacks = ResetCallbacks({}, {})
    private val locked = PinUiState(PinTitle.ENTER, showForgot = true)
    private val settings = SettingsUiState(
        serviceOn = true, notificationsGranted = true,
        emergencyLeft = 2, resetDate = LocalDate.of(2026, 12, 1), versionName = "1.3.0",
    )

    // ---- Settings ----

    @Test fun settings_pin_off() = rule.shot("settings_pin_off") { SettingsScreen(settings, SettingsCallbacks({}, {}, {}, {})) }

    @Test fun settings_pin_on() = rule.shot("settings_pin_on") { SettingsScreen(settings.copy(pinSet = true), SettingsCallbacks({}, {}, {}, {})) }

    @Test
    fun settingsPinButtonsCallBack() {
        val calls = mutableListOf<String>()
        val callbacks = SettingsCallbacks({}, {}, {}, {}, onSetPin = { calls += "set" }, onChangePin = { calls += "change" }, onTurnOffPin = { calls += "off" })
        var state by androidx.compose.runtime.mutableStateOf(settings)
        rule.setContent { FocusCoinTheme { SettingsScreen(state, callbacks) } }
        rule.onNodeWithText("Privacy").assertExists()
        rule.onNodeWithText("Set PIN").performClick()
        state = settings.copy(pinSet = true)
        rule.waitForIdle()
        rule.onNodeWithText("If you forget it, a tap of one of your coins resets it.").assertExists()
        rule.onNodeWithText("Change").performClick()
        rule.onNodeWithText("Turn off").performClick()
        assertEquals(listOf("set", "change", "off"), calls)
    }

    // ---- PIN screen ----

    @Test fun pin_empty() = rule.shot("pin_empty") { PinScreen(locked, pinCallbacks) }

    @Test fun pin_two_digits() = rule.shot("pin_two_digits") { PinScreen(locked.copy(digits = 2), pinCallbacks) }

    @Test fun pin_wrong() = rule.shot("pin_wrong") { PinScreen(locked.copy(wrong = true), pinCallbacks) }

    @Test fun pin_waiting() = rule.shot("pin_waiting") { PinScreen(locked.copy(waitSeconds = 27), pinCallbacks) }

    @Test fun pin_choose() = rule.shot("pin_choose") { PinScreen(PinUiState(PinTitle.CHOOSE, showClose = true), pinCallbacks) }

    @Test fun pin_confirm() = rule.shot("pin_confirm") { PinScreen(PinUiState(PinTitle.CONFIRM, digits = 1, showClose = true), pinCallbacks) }

    @Test fun pin_mismatch() = rule.shot("pin_mismatch") { PinScreen(PinUiState(PinTitle.CHOOSE, mismatch = true, showClose = true), pinCallbacks) }

    @Test
    fun theKeypadTypesDeletesAndForgets() {
        val typed = mutableListOf<Int>()
        var deleted = 0
        var forgot = 0
        rule.setContent { FocusCoinTheme { PinScreen(locked, PinCallbacks({ typed += it }, { deleted++ }, { forgot++ })) } }
        rule.onNodeWithText("Enter your PIN").assertExists()
        (0..9).forEach { rule.onNodeWithText(it.toString()).performClick() }
        rule.onNodeWithContentDescription("Delete").performClick()
        rule.onNodeWithText("Forgot PIN?").performClick()
        assertEquals((0..9).toList(), typed)
        assertEquals(1, deleted)
        assertEquals(1, forgot)
    }

    @Test
    fun waitingDisablesTheKeypadAndShowsTheCountdown() {
        val typed = mutableListOf<Int>()
        rule.setContent { FocusCoinTheme { PinScreen(locked.copy(waitSeconds = 12), PinCallbacks({ typed += it }, {})) } }
        rule.onNodeWithText("Try again in 12 s").assertExists()
        rule.onNodeWithText("7").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Delete").assertIsNotEnabled()
        rule.onNodeWithText("7").performClick()
        assertEquals(emptyList<Int>(), typed)
    }

    @Test
    fun settingsFlowsHaveNoForgotButtonAndTheirOwnTitles() {
        var state by androidx.compose.runtime.mutableStateOf(PinUiState(PinTitle.CURRENT, showClose = true))
        rule.setContent { FocusCoinTheme { PinScreen(state, pinCallbacks) } }
        rule.onNodeWithText("Enter your current PIN").assertExists()
        rule.onNodeWithText("Forgot PIN?").assertDoesNotExist()
        rule.onNodeWithContentDescription("Close").assertExists()
        state = PinUiState(PinTitle.CHOOSE, mismatch = true, showClose = true)
        rule.waitForIdle()
        rule.onNodeWithText("Choose a PIN").assertExists()
        rule.onNodeWithText("4 digits. You'll enter it each time you open FocusCoin.").assertExists()
        rule.onNodeWithText("Those didn't match. Try again.").assertExists()
        state = PinUiState(PinTitle.CONFIRM, showClose = true)
        rule.waitForIdle()
        rule.onNodeWithText("Enter it again").assertExists()
        rule.onNodeWithText("1").assertIsEnabled()
    }

    // ---- Reset ----

    @Test fun pin_reset_waiting() = rule.shot("pin_reset_waiting") { ResetPinScreen(ResetUiState(), resetCallbacks) }

    @Test fun pin_reset_unregistered() = rule.shot("pin_reset_unregistered") { ResetPinScreen(ResetUiState(unregistered = true), resetCallbacks) }

    @Test fun pin_reset_nfc_off() = rule.shot("pin_reset_nfc_off") { ResetPinScreen(ResetUiState(nfc = NfcState.OFF), resetCallbacks) }

    @Test
    fun resetCopyAndButtons() {
        var cancelled = 0
        var nfc = 0
        var state by androidx.compose.runtime.mutableStateOf(ResetUiState())
        rule.setContent { FocusCoinTheme { ResetPinScreen(state, ResetCallbacks({ cancelled++ }, { nfc++ })) } }
        rule.onNodeWithText("Reset your PIN").assertExists()
        rule.onNodeWithText("Hold one of your coins to the back of the phone.").assertExists()
        rule.onNodeWithText("Cancel").performClick()
        state = ResetUiState(unregistered = true)
        rule.waitForIdle()
        rule.onNodeWithText("That coin isn't registered.").assertExists()
        state = ResetUiState(nfc = NfcState.OFF)
        rule.waitForIdle()
        rule.onNodeWithText("Turn on NFC to reset your PIN with a coin.").assertExists()
        rule.onNodeWithText("Open NFC settings").performClick()
        assertEquals(1, cancelled)
        assertEquals(1, nfc)
    }
}
