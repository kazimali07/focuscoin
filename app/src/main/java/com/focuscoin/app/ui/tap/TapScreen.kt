package com.focuscoin.app.ui.tap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.focuscoin.app.R
import com.focuscoin.app.domain.Formatters
import com.focuscoin.app.domain.SetupProblem
import com.focuscoin.app.domain.TapOutcome
import com.focuscoin.app.ui.common.rememberProfileText
import com.focuscoin.app.ui.components.CoinRing
import com.focuscoin.app.ui.components.FullScreen
import com.focuscoin.app.ui.components.PrimaryButton
import com.focuscoin.app.ui.components.TextButton
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

/**
 * What the result screen shows. [TapOutcome.Ignored] is never displayed. [multiProfile] switches the
 * Locked and Unlocked titles to "{profile} locked" / "{profile} unlocked" (SPEC 13.5).
 */
data class TapUiState(val outcome: TapOutcome, val multiProfile: Boolean = false)

data class TapCallbacks(
    val onAddCoin: () -> Unit,
    val onChooseApps: () -> Unit,
    val onOpenAccessibilitySettings: () -> Unit,
    val onClose: () -> Unit,
)

/** Result screen for one tap (SPEC 6.7, 13.5). */
@Composable
fun TapScreen(state: TapUiState, callbacks: TapCallbacks) {
    val outcome = state.outcome
    // Locked animates idle -> locked; Unlocked animates locked -> idle.
    var ringLocked by remember(outcome) { mutableStateOf(outcome is TapOutcome.Unlocked) }
    LaunchedEffect(outcome) { ringLocked = outcome is TapOutcome.Locked }

    FullScreen(
        scrollable = true,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        footer = { Buttons(outcome, callbacks) },
    ) {
        CoinRing(locked = ringLocked, modifier = Modifier.padding(bottom = FcSpace.xxl))
        when (outcome) {
            is TapOutcome.Locked -> Message(
                if (state.multiProfile) stringResource(R.string.tap_locked_title_profile, outcome.profileName)
                else stringResource(R.string.tap_locked_title),
                stringResource(R.string.tap_locked_body, rememberProfileText().blockCount(outcome.appCount, outcome.siteCount, outcome.adult)),
            )
            is TapOutcome.Unlocked -> Message(
                if (state.multiProfile) stringResource(R.string.tap_unlocked_title_profile, outcome.profileName)
                else stringResource(R.string.tap_unlocked_title),
                stringResource(R.string.tap_unlocked_body, Formatters.duration(outcome.durationMs)),
            )
            is TapOutcome.UnknownCoin -> Message(
                stringResource(R.string.tap_unknown_title),
                stringResource(if (outcome.whileLocked) R.string.tap_unknown_body_locked else R.string.tap_unknown_body_idle),
            )
            is TapOutcome.NeedsSetup -> if (outcome.problem == SetupProblem.NOTHING_TO_BLOCK) {
                Message(stringResource(R.string.tap_no_apps_title), stringResource(R.string.tap_no_apps_body, outcome.profileName))
            } else {
                Message(stringResource(R.string.tap_service_off_title), stringResource(R.string.tap_service_off_body))
            }
            TapOutcome.Ignored -> Unit
        }
    }
}

@Composable
private fun Message(title: String, body: String) {
    Text(title, style = FcType.titleXL, textAlign = TextAlign.Center)
    Text(
        body,
        modifier = Modifier.padding(top = FcSpace.md),
        style = FcType.body,
        color = FcColors.textSecondary,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun Buttons(outcome: TapOutcome, callbacks: TapCallbacks) {
    when (outcome) {
        is TapOutcome.UnknownCoin -> {
            if (!outcome.whileLocked) {
                PrimaryButton(stringResource(R.string.action_add_coin), callbacks.onAddCoin, Modifier.fillMaxWidth())
            }
            TextButton(stringResource(R.string.action_close), callbacks.onClose)
        }
        is TapOutcome.NeedsSetup -> {
            if (outcome.problem == SetupProblem.NOTHING_TO_BLOCK) {
                PrimaryButton(stringResource(R.string.action_choose_apps), callbacks.onChooseApps, Modifier.fillMaxWidth())
            } else {
                PrimaryButton(stringResource(R.string.action_open_settings), callbacks.onOpenAccessibilitySettings, Modifier.fillMaxWidth())
            }
            TextButton(stringResource(R.string.action_close), callbacks.onClose)
        }
        else -> Unit
    }
}
