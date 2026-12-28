package com.focuscoin.app.ui.coins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import com.focuscoin.app.R
import com.focuscoin.app.domain.Profiles
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.ui.components.BackTopBar
import com.focuscoin.app.ui.components.CoinRing
import com.focuscoin.app.ui.components.FcCard
import com.focuscoin.app.ui.components.FcSwitch
import com.focuscoin.app.ui.components.FcSelectAllTextField
import com.focuscoin.app.ui.components.FcTextField
import com.focuscoin.app.ui.components.RadioRow
import com.focuscoin.app.ui.components.SectionHeader
import com.focuscoin.app.ui.components.FullScreen
import com.focuscoin.app.ui.components.PrimaryButton
import com.focuscoin.app.ui.components.SecondaryButton
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

/** Full-screen add-coin route (no bottom bar). */
@Composable
fun AddCoinScreen(state: AddCoinUiState, callbacks: AddCoinCallbacks) {
    FullScreen(
        scrollable = state.step == AddCoinStep.NAME,
        header = {
            BackTopBar(
                title = stringResource(if (state.step == AddCoinStep.SCAN) R.string.add_coin_title else R.string.add_coin_name_title),
                onBack = callbacks.onClose,
                close = true,
            )
        },
        footer = if (state.step == AddCoinStep.NAME) {
            { AddCoinFooter(state, callbacks) }
        } else null,
    ) {
        AddCoinContent(state, callbacks)
    }
}

/** Pinned primary action of the name step. */
@Composable
fun AddCoinFooter(state: AddCoinUiState, callbacks: AddCoinCallbacks) {
    PrimaryButton(
        stringResource(R.string.action_save_coin),
        callbacks.onSave,
        Modifier.fillMaxWidth(),
        enabled = CoinName.isValid(state.name) && !state.saving,
    )
}

/** Body of the flow, without title or footer, so onboarding can embed it. */
@Composable
fun ColumnScope.AddCoinContent(state: AddCoinUiState, callbacks: AddCoinCallbacks) {
    when (state.step) {
        AddCoinStep.SCAN -> ScanStep(state, callbacks)
        AddCoinStep.NAME -> NameStep(state, callbacks)
    }
}

@Composable
private fun ColumnScope.ScanStep(state: AddCoinUiState, callbacks: AddCoinCallbacks) {
    FcCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpace.md)) {
            Text(stringResource(R.string.add_coin_switch), Modifier.weight(1f), style = FcType.bodyStrong)
            FcSwitch(state.setupAnyScreen, callbacks.onSetupChange)
        }
        Spacer(Modifier.height(FcSpace.sm))
        Text(stringResource(R.string.add_coin_switch_caption), style = FcType.bodySmall, color = FcColors.textSecondary)
    }
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FcSpace.lg),
        ) {
            CoinRing(locked = false, size = FcSize.ringPrompt)
            when (state.nfc) {
                NfcState.UNSUPPORTED -> Text(
                    stringResource(R.string.nfc_unsupported),
                    style = FcType.body, color = FcColors.textSecondary, textAlign = TextAlign.Center,
                )
                NfcState.OFF -> {
                    Text(
                        stringResource(R.string.add_coin_nfc_off),
                        style = FcType.body, color = FcColors.textSecondary, textAlign = TextAlign.Center,
                    )
                    SecondaryButton(stringResource(R.string.action_turn_on), callbacks.onTurnOnNfc, compact = true)
                }
                NfcState.ON -> Text(
                    stringResource(R.string.add_coin_prompt),
                    style = FcType.body, color = FcColors.textPrimary, textAlign = TextAlign.Center,
                )
            }
            if (state.duplicateName != null) {
                Text(
                    stringResource(R.string.add_coin_duplicate, state.duplicateName),
                    style = FcType.bodySmall, color = FcColors.danger, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun NameStep(state: AddCoinUiState, callbacks: AddCoinCallbacks) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpace.lg)) {
        FcSelectAllTextField(
            value = state.name,
            onValueChange = callbacks.onNameChange,
            label = stringResource(R.string.add_coin_name_label),
            supporting = stringResource(R.string.add_coin_name_counter, state.name.length, CoinName.MAX_LENGTH),
            isError = state.name.isBlank(),
            onDone = { if (CoinName.isValid(state.name)) callbacks.onSave() },
        )
        if (state.writeFailed) {
            Text(stringResource(R.string.add_coin_write_failed), style = FcType.bodySmall, color = FcColors.danger)
        }
        if (state.showProfileGroup) ProfileGroup(state, callbacks)
    }
}

/** "Profile" group (SPEC 13.5): one radio row per profile (LOCKED ones disabled), then "New profile". */
@Composable
private fun ProfileGroup(state: AddCoinUiState, callbacks: AddCoinCallbacks) {
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(stringResource(R.string.add_coin_profile_group))
        Column(Modifier.fillMaxWidth().selectableGroup()) {
            state.profileOptions.forEach { option ->
                RadioRow(
                    title = option.name,
                    selected = state.selectedProfileId == option.id,
                    onSelect = { callbacks.onSelectProfile(option.id) },
                    enabled = !option.locked,
                    trailing = if (option.locked) stringResource(R.string.profile_status_locked) else null,
                )
            }
            RadioRow(
                title = stringResource(R.string.add_coin_new_profile),
                selected = state.newProfileChosen,
                onSelect = { callbacks.onSelectProfile(null) },
            )
        }
        if (state.newProfileChosen) {
            Spacer(Modifier.height(FcSpace.sm))
            FcTextField(
                value = state.newProfileName,
                onValueChange = callbacks.onNewProfileNameChange,
                label = stringResource(R.string.profile_name_label),
                supporting = when (val error = state.profileNameError) {
                    ProfileNameError.Empty -> stringResource(R.string.profile_name_empty)
                    is ProfileNameError.Duplicate -> stringResource(R.string.profile_name_duplicate, error.name)
                    null -> stringResource(R.string.add_coin_name_counter, state.newProfileName.length, Profiles.MAX_NAME_LENGTH)
                },
                isError = state.profileNameError != null,
                onDone = callbacks.onSave,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            )
        }
    }
}
