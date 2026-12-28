package com.focuscoin.app.ui.emergency

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.focuscoin.app.R
import com.focuscoin.app.domain.Formatters
import com.focuscoin.app.ui.common.dateText
import com.focuscoin.app.ui.components.BackTopBar
import com.focuscoin.app.ui.components.DangerButton
import com.focuscoin.app.ui.components.FcCard
import com.focuscoin.app.ui.components.FullScreen
import com.focuscoin.app.ui.components.RadioRow
import com.focuscoin.app.ui.components.SecondaryButton
import com.focuscoin.app.ui.components.SectionHeader
import com.focuscoin.app.ui.components.TextButton
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

/**
 * Emergency unlock (SPEC 6.9, 13.5). One candidate: multi-profile adds "This ends your {profile}
 * session." under the body. Two or more: a "Which profile?" group under the allowance line, and the
 * line above the buttons follows the selection.
 */
@Composable
fun EmergencyScreen(state: EmergencyUiState, callbacks: EmergencyCallbacks) {
    val chooser = state.choosing && state.phase != EmergencyPhase.NONE
    FullScreen(
        scrollable = chooser,
        header = { BackTopBar(stringResource(R.string.emergency_title), callbacks.onClose, close = true) },
        footer = {
            val selected = state.selected
            if (chooser && selected != null) {
                Text(
                    stringResource(R.string.emergency_ends_profile, selected.name),
                    Modifier.fillMaxWidth(),
                    style = FcType.bodySmall,
                    color = FcColors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
            when (state.phase) {
                EmergencyPhase.READY -> SecondaryButton(
                    stringResource(R.string.emergency_start, state.countdownSeconds),
                    callbacks.onStart,
                    Modifier.fillMaxWidth(),
                )
                EmergencyPhase.COUNTING -> TextButton(stringResource(R.string.emergency_keep), callbacks.onKeepLocked)
                EmergencyPhase.DONE -> {
                    DangerButton(stringResource(R.string.emergency_unlock_now), callbacks.onConfirm, Modifier.fillMaxWidth())
                    TextButton(stringResource(R.string.emergency_keep), callbacks.onKeepLocked)
                }
                EmergencyPhase.NONE -> Unit
            }
        },
    ) {
        Text(
            stringResource(R.string.emergency_body, state.allowance),
            style = FcType.body,
            color = FcColors.textSecondary,
        )
        val single = state.candidates.singleOrNull()
        if (state.multiProfile && single != null) {
            Spacer(Modifier.height(FcSpace.sm))
            Text(stringResource(R.string.emergency_ends_profile, single.name), style = FcType.body, color = FcColors.textSecondary)
        }
        Spacer(Modifier.height(FcSpace.xxl))
        if (state.phase == EmergencyPhase.NONE) {
            FcCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.emergency_none_title), style = FcType.bodyStrong, color = FcColors.danger)
                Text(
                    stringResource(R.string.emergency_none_body, dateText(state.resetDate)),
                    style = FcType.bodySmall,
                    color = FcColors.textSecondary,
                )
            }
        } else {
            FcCard(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.emergency_left_line, state.allowanceLeft, state.allowance, dateText(state.resetDate)),
                    style = FcType.bodyStrong,
                )
            }
            if (chooser) {
                Spacer(Modifier.height(FcSpace.xxl))
                CandidateGroup(state, callbacks.onSelect)
                Spacer(Modifier.height(FcSpace.xxl))
                CountdownArea(state, Modifier.fillMaxWidth())
                Spacer(Modifier.height(FcSpace.lg))
            } else {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CountdownArea(state)
                }
            }
        }
    }
}

/** "Which profile?": one radio row per candidate with its timer, or "Emergency unlock is off" when its switch is off. */
@Composable
private fun CandidateGroup(state: EmergencyUiState, onSelect: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(stringResource(R.string.emergency_which_profile))
        Column(Modifier.fillMaxWidth().selectableGroup()) {
            state.candidates.forEach { candidate ->
                RadioRow(
                    title = candidate.name,
                    selected = candidate.id == state.selectedId,
                    onSelect = { onSelect(candidate.id) },
                    enabled = candidate.allowEmergency && state.choiceEnabled,
                    trailing = if (candidate.allowEmergency) Formatters.timer(state.elapsedMs(candidate))
                    else stringResource(R.string.emergency_profile_off),
                    trailingStyle = if (candidate.allowEmergency) FcType.bodyTabular else FcType.label,
                )
            }
        }
    }
}

@Composable
private fun CountdownArea(state: EmergencyUiState, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(FcSpace.xl)) {
        CountdownRing(state)
        if (state.phase == EmergencyPhase.COUNTING) {
            Text(
                stringResource(R.string.emergency_stay),
                style = FcType.body,
                color = FcColors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Ready: empty track with the full wait. Counting: remaining arc. Done: full ring with an open lock. */
@Composable
private fun CountdownRing(state: EmergencyUiState) {
    val progress = when (state.phase) {
        EmergencyPhase.READY -> 0f
        EmergencyPhase.COUNTING -> state.secondsLeft.toFloat() / state.countdownSeconds
        else -> 1f
    }
    Box(Modifier.size(FcSize.countdown), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { progress },
            modifier = Modifier.size(FcSize.countdown),
            color = FcColors.danger,
            trackColor = FcColors.outline,
            strokeWidth = FcSize.countdownStroke,
            strokeCap = StrokeCap.Butt,
        )
        when (state.phase) {
            EmergencyPhase.READY -> Text(state.countdownSeconds.toString(), style = FcType.display, color = FcColors.textSecondary, maxLines = 1)
            EmergencyPhase.COUNTING -> Text(state.secondsLeft.toString(), style = FcType.display, maxLines = 1)
            else -> Icon(Icons.Rounded.LockOpen, null, tint = FcColors.danger, modifier = Modifier.size(FcSize.countdownGlyph))
        }
    }
}
