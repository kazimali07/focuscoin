package com.focuscoin.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.focuscoin.app.R
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.ui.apps.AppPicker
import com.focuscoin.app.ui.coins.AddCoinContent
import com.focuscoin.app.ui.coins.AddCoinFooter
import com.focuscoin.app.ui.coins.AddCoinStep
import com.focuscoin.app.ui.components.ChipTone
import com.focuscoin.app.ui.components.ClickableRow
import com.focuscoin.app.ui.components.CoinRing
import com.focuscoin.app.ui.components.Divider
import com.focuscoin.app.ui.components.FcCard
import com.focuscoin.app.ui.components.FullScreen
import com.focuscoin.app.ui.components.PrimaryButton
import com.focuscoin.app.ui.components.SecondaryButton
import com.focuscoin.app.ui.components.SegmentedProgress
import com.focuscoin.app.ui.components.StatusRow
import com.focuscoin.app.ui.components.TextButton
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

@Composable
fun OnboardingScreen(state: OnboardingUiState, callbacks: OnboardingCallbacks) {
    FullScreen(
        scrollable = state.step <= 2 || (state.step == 3 && state.addCoin.step == AddCoinStep.NAME),
        verticalArrangement = if (state.step == 1) Arrangement.Center else Arrangement.Top,
        horizontalAlignment = if (state.step == 1) Alignment.CenterHorizontally else Alignment.Start,
        header = {
            SegmentedProgress(
                ONBOARDING_STEPS, state.step,
                Modifier.padding(horizontal = FcSpace.screenPadding, vertical = FcSpace.lg),
            )
        },
        footer = { Footer(state, callbacks) },
    ) {
        when (state.step) {
            1 -> Welcome()
            2 -> TurnOnBlocking(state, callbacks)
            3 -> AddFirstCoin(state, callbacks)
            else -> ChooseApps(state, callbacks)
        }
    }
}

@Composable
private fun Footer(state: OnboardingUiState, callbacks: OnboardingCallbacks) {
    when (state.step) {
        1 -> PrimaryButton(stringResource(R.string.action_get_started), callbacks.onNext, Modifier.fillMaxWidth())
        2 -> {
            PrimaryButton(
                stringResource(R.string.action_continue), callbacks.onNext,
                Modifier.fillMaxWidth(), enabled = state.serviceOn,
            )
            TextButton(stringResource(R.string.action_skip), callbacks.onNext)
        }
        3 -> {
            if (state.addCoin.step == AddCoinStep.NAME) AddCoinFooter(state.addCoin, callbacks.addCoin)
            TextButton(stringResource(R.string.action_skip), callbacks.onNext)
        }
        else -> PrimaryButton(stringResource(R.string.action_finish), callbacks.onFinish, Modifier.fillMaxWidth())
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(text, style = FcType.titleXL, modifier = Modifier.padding(bottom = FcSpace.md))
}

@Composable
private fun Welcome() {
    CoinRing(locked = true, modifier = Modifier.padding(bottom = FcSpace.xl))
    Text(
        stringResource(R.string.onb_welcome_title),
        style = FcType.titleXL,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = FcSpace.xl).padding(bottom = FcSpace.md),
    )
    Text(
        stringResource(R.string.onb_welcome_body),
        style = FcType.body,
        color = FcColors.textSecondary,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun TurnOnBlocking(state: OnboardingUiState, callbacks: OnboardingCallbacks) {
    StepTitle(stringResource(R.string.onb_blocking_title))
    Text(stringResource(R.string.onb_blocking_body), style = FcType.body, color = FcColors.textSecondary)
    Spacer(Modifier.height(FcSpace.xxl))
    FcCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(FcSpace.lg)) {
            StatusRow(
                title = stringResource(R.string.settings_accessibility),
                status = stringResource(if (state.serviceOn) R.string.status_on else R.string.status_off),
                statusTone = if (state.serviceOn) ChipTone.Ok else ChipTone.Off,
                actionLabel = if (state.serviceOn) null else stringResource(R.string.action_open_settings),
                onAction = callbacks.onOpenAccessibility,
                primaryAction = true,
            )
            Column {
                ClickableRow(callbacks.onToggleHelp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.onb_help_toggle), Modifier.weight(1f), style = FcType.bodyStrong)
                        Icon(
                            if (state.helpOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = FcColors.textSecondary,
                            modifier = Modifier.size(FcSize.icon),
                        )
                    }
                }
                if (state.helpOpen) {
                    Spacer(Modifier.height(FcSpace.sm))
                    Text(stringResource(R.string.onb_help_body), style = FcType.bodySmall, color = FcColors.textSecondary)
                    Spacer(Modifier.height(FcSpace.md))
                    SecondaryButton(stringResource(R.string.action_open_app_info), callbacks.onOpenAppInfo, Modifier.fillMaxWidth(), compact = true)
                }
            }
            if (state.notificationsApplicable) {
                Divider()
                StatusRow(
                    title = stringResource(R.string.settings_notifications),
                    subtitle = stringResource(R.string.onb_notifications_body),
                    status = if (state.notificationsGranted) stringResource(R.string.status_on) else null,
                    statusTone = ChipTone.Ok,
                    actionLabel = if (state.notificationsGranted) null else stringResource(R.string.action_allow),
                    onAction = callbacks.onAllowNotifications,
                )
            }
            if (state.nfc == NfcState.OFF) {
                Divider()
                StatusRow(
                    title = stringResource(R.string.add_coin_nfc_off),
                    actionLabel = stringResource(R.string.action_turn_on),
                    onAction = callbacks.onTurnOnNfc,
                )
            }
        }
    }
    Spacer(Modifier.height(FcSpace.lg))
}

@Composable
private fun ColumnScope.AddFirstCoin(state: OnboardingUiState, callbacks: OnboardingCallbacks) {
    StepTitle(
        stringResource(if (state.addCoin.step == AddCoinStep.SCAN) R.string.onb_coin_title else R.string.add_coin_name_title),
    )
    AddCoinContent(state.addCoin, callbacks.addCoin)
    Spacer(Modifier.height(FcSpace.lg))
}

@Composable
private fun ColumnScope.ChooseApps(state: OnboardingUiState, callbacks: OnboardingCallbacks) {
    StepTitle(stringResource(R.string.onb_apps_title))
    AppPicker(state.apps, callbacks.apps, Modifier.weight(1f))
}
