package com.focuscoin.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.focuscoin.app.R
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.ui.common.dateText
import com.focuscoin.app.ui.components.BackTopBar
import com.focuscoin.app.ui.components.ChipTone
import com.focuscoin.app.ui.components.Divider
import com.focuscoin.app.ui.components.FcCard
import com.focuscoin.app.ui.components.FullScreen
import com.focuscoin.app.ui.components.SectionHeader
import com.focuscoin.app.ui.components.StatusRow
import com.focuscoin.app.ui.components.TextButton
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

@Composable
fun SettingsScreen(state: SettingsUiState, callbacks: SettingsCallbacks) {
    FullScreen(header = { BackTopBar(stringResource(R.string.settings_title), callbacks.onBack) }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpace.sm)) {
            SectionHeader(stringResource(R.string.settings_section_blocking))
            FcCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(FcSpace.lg)) {
                    StatusRow(
                        title = stringResource(R.string.settings_accessibility),
                        status = stringResource(if (state.serviceOn) R.string.status_on else R.string.status_off),
                        statusTone = if (state.serviceOn) ChipTone.Ok else ChipTone.Off,
                        actionLabel = if (state.serviceOn) null else stringResource(R.string.action_open_settings),
                        onAction = callbacks.onOpenAccessibility,
                    )
                    Divider()
                    StatusRow(
                        title = stringResource(R.string.settings_nfc),
                        status = stringResource(
                            when (state.nfc) {
                                NfcState.ON -> R.string.status_on
                                NfcState.OFF -> R.string.status_off
                                NfcState.UNSUPPORTED -> R.string.status_unavailable
                            },
                        ),
                        statusTone = if (state.nfc == NfcState.ON) ChipTone.Ok else ChipTone.Off,
                        actionLabel = if (state.nfc == NfcState.OFF) stringResource(R.string.action_turn_on) else null,
                        onAction = callbacks.onTurnOnNfc,
                    )
                    Divider()
                    StatusRow(
                        title = stringResource(R.string.settings_notifications),
                        status = stringResource(if (state.notificationsGranted) R.string.status_on else R.string.status_off),
                        statusTone = if (state.notificationsGranted) ChipTone.Ok else ChipTone.Off,
                        actionLabel = if (state.notificationsGranted) null else stringResource(R.string.action_allow),
                        onAction = callbacks.onAllowNotifications,
                    )
                }
            }
            Spacer(Modifier.height(FcSpace.md))
            // SPEC 14.7: "Privacy" between "Blocking" and "Emergency unlock".
            SectionHeader(stringResource(R.string.settings_section_privacy))
            FcCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(FcSpace.md)) {
                    StatusRow(
                        title = stringResource(R.string.settings_app_pin),
                        status = stringResource(if (state.pinSet) R.string.status_on else R.string.status_off),
                        statusTone = if (state.pinSet) ChipTone.Ok else ChipTone.Off,
                        actionLabel = if (state.pinSet) null else stringResource(R.string.pin_action_set),
                        onAction = callbacks.onSetPin,
                    )
                    if (state.pinSet) {
                        Text(stringResource(R.string.pin_forget_caption), style = FcType.bodySmall, color = FcColors.textSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(FcSpace.sm)) {
                            TextButton(stringResource(R.string.pin_action_change), callbacks.onChangePin, color = FcColors.coin)
                            TextButton(stringResource(R.string.pin_action_turn_off), callbacks.onTurnOffPin, color = FcColors.coin)
                        }
                    }
                }
            }
            Spacer(Modifier.height(FcSpace.md))
            SectionHeader(stringResource(R.string.settings_section_emergency))
            FcCard(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.settings_emergency_left, state.emergencyLeft, state.emergencyAllowance),
                    style = FcType.bodyStrong,
                )
                Text(
                    stringResource(R.string.settings_emergency_resets, dateText(state.resetDate)),
                    style = FcType.bodySmall,
                    color = FcColors.textSecondary,
                )
            }
            Spacer(Modifier.height(FcSpace.md))
            SectionHeader(stringResource(R.string.settings_section_about))
            FcCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.settings_version, state.versionName), style = FcType.body)
            }
            Spacer(Modifier.height(FcSpace.lg))
        }
    }
}
