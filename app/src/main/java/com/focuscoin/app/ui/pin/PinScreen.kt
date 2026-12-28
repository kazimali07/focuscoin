package com.focuscoin.app.ui.pin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuscoin.app.R
import com.focuscoin.app.data.PinStore
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.ui.components.CoinRing
import com.focuscoin.app.ui.components.FullScreen
import com.focuscoin.app.ui.components.IconAction
import com.focuscoin.app.ui.components.SecondaryButton
import com.focuscoin.app.ui.components.TextButton
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcShapes
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

/** Which title the PIN screen shows (SPEC 14.7). */
enum class PinTitle { ENTER, CURRENT, CHOOSE, CONFIRM }

/**
 * The one PIN entry screen (SPEC 14.7). [digits] typed so far (0–4, never the digits themselves);
 * [waitSeconds] > 0 while a P4 wait runs, which disables the keypad.
 */
data class PinUiState(
    val title: PinTitle,
    val digits: Int = 0,
    val wrong: Boolean = false,
    val mismatch: Boolean = false,
    val waitSeconds: Int = 0,
    val showForgot: Boolean = false,
    val showClose: Boolean = false,
    val busy: Boolean = false,
) {
    val waiting: Boolean get() = waitSeconds > 0
    val keypadEnabled: Boolean get() = !waiting && !busy
}

data class PinCallbacks(
    val onDigit: (Int) -> Unit,
    val onDelete: () -> Unit,
    val onForgot: () -> Unit = {},
    val onClose: () -> Unit = {},
)

/** The reset screen (SPEC 14.7): waiting for a coin, an unregistered coin, or NFC off. */
data class ResetUiState(val nfc: NfcState = NfcState.ON, val unregistered: Boolean = false)

data class ResetCallbacks(val onCancel: () -> Unit, val onOpenNfcSettings: () -> Unit)

private val KeySize = 72.dp
private val DotSize = 14.dp

@Composable
fun PinScreen(state: PinUiState, callbacks: PinCallbacks) {
    FullScreen(
        header = if (state.showClose) {
            { Row(Modifier.padding(FcSpace.xs)) { IconAction(Icons.Rounded.Close, stringResource(R.string.cd_close), callbacks.onClose) } }
        } else null,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FcSpace.lg, Alignment.CenterVertically),
    ) {
        Spacer(Modifier.height(FcSpace.sm))
        CoinRing(locked = false, size = FcSize.ringSmall)
        Text(
            stringResource(
                when (state.title) {
                    PinTitle.ENTER -> R.string.pin_enter_title
                    PinTitle.CURRENT -> R.string.pin_current_title
                    PinTitle.CHOOSE -> R.string.pin_choose_title
                    PinTitle.CONFIRM -> R.string.pin_confirm_title
                },
            ),
            style = FcType.title,
            textAlign = TextAlign.Center,
        )
        if (state.title == PinTitle.CHOOSE) {
            Text(
                stringResource(R.string.pin_choose_body),
                style = FcType.bodySmall, color = FcColors.textSecondary, textAlign = TextAlign.Center,
            )
        }
        Dots(state.digits)
        // One line, always reserved, so the keypad does not move when a message appears.
        Box(Modifier.fillMaxWidth().heightIn(min = 20.dp), contentAlignment = Alignment.Center) {
            when {
                state.waiting -> Text(
                    stringResource(R.string.pin_wait, state.waitSeconds),
                    style = FcType.bodySmall, color = FcColors.textSecondary, textAlign = TextAlign.Center,
                )
                state.mismatch -> Text(
                    stringResource(R.string.pin_mismatch),
                    style = FcType.bodySmall, color = FcColors.danger, textAlign = TextAlign.Center,
                )
                state.wrong -> Text(
                    stringResource(R.string.pin_wrong),
                    style = FcType.bodySmall, color = FcColors.danger, textAlign = TextAlign.Center,
                )
            }
        }
        Keypad(state.keypadEnabled, callbacks)
        Box(Modifier.heightIn(min = FcSize.touchTarget), contentAlignment = Alignment.Center) {
            if (state.showForgot) TextButton(stringResource(R.string.pin_forgot), callbacks.onForgot)
        }
    }
}

@Composable
private fun Dots(filled: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(FcSpace.lg)) {
        repeat(PinStore.PIN_LENGTH) { i ->
            val on = i < filled
            Box(
                Modifier
                    .size(DotSize)
                    .clip(FcShapes.pill)
                    .then(if (on) Modifier.background(FcColors.coin) else Modifier.border(2.dp, FcColors.textMuted, FcShapes.pill)),
            )
        }
    }
}

@Composable
private fun Keypad(enabled: Boolean, callbacks: PinCallbacks) {
    val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9))
    Column(verticalArrangement = Arrangement.spacedBy(FcSpace.md), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(FcSpace.xxl)) {
                row.forEach { digit -> DigitKey(digit, enabled) { callbacks.onDigit(digit) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(FcSpace.xxl)) {
            Spacer(Modifier.size(KeySize))
            DigitKey(0, enabled) { callbacks.onDigit(0) }
            Box(
                Modifier
                    .size(KeySize)
                    .clip(FcShapes.pill)
                    .clickable(enabled = enabled, role = Role.Button, onClick = callbacks.onDelete)
                    .alpha(if (enabled) 1f else 0.4f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = stringResource(R.string.cd_pin_delete),
                    tint = FcColors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun DigitKey(digit: Int, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(KeySize)
            .clip(FcShapes.pill)
            .background(FcColors.surfaceRaised)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) {
        Text(digit.toString(), style = FcType.title.copy(fontSize = 26.sp), color = FcColors.textPrimary)
    }
}

/** "Reset your PIN" (SPEC 14.7): hold a registered coin to choose a new PIN. */
@Composable
fun ResetPinScreen(state: ResetUiState, callbacks: ResetCallbacks) {
    FullScreen(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FcSpace.lg, Alignment.CenterVertically),
        footer = { TextButton(stringResource(R.string.action_cancel), callbacks.onCancel) },
    ) {
        CoinRing(locked = false, size = FcSize.ringPrompt)
        Text(stringResource(R.string.pin_reset_title), style = FcType.title, textAlign = TextAlign.Center)
        Text(
            stringResource(
                when (state.nfc) {
                    NfcState.ON -> R.string.pin_reset_body
                    NfcState.OFF -> R.string.pin_reset_nfc_off
                    NfcState.UNSUPPORTED -> R.string.nfc_unsupported
                },
            ),
            style = FcType.body, color = FcColors.textSecondary, textAlign = TextAlign.Center,
        )
        if (state.nfc == NfcState.OFF) {
            SecondaryButton(stringResource(R.string.pin_reset_open_nfc), callbacks.onOpenNfcSettings, compact = true)
        }
        if (state.unregistered) {
            Text(
                stringResource(R.string.pin_reset_unregistered),
                style = FcType.bodySmall, color = FcColors.danger, textAlign = TextAlign.Center,
            )
        }
    }
}
