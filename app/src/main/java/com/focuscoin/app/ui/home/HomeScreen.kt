package com.focuscoin.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.focuscoin.app.R
import com.focuscoin.app.domain.Formatters
import com.focuscoin.app.ui.components.AlertCard
import com.focuscoin.app.ui.components.ChartBar
import com.focuscoin.app.ui.components.CoinRing
import com.focuscoin.app.ui.components.FcCard
import com.focuscoin.app.ui.components.OverlappingIcons
import com.focuscoin.app.ui.components.ScreenTitle
import com.focuscoin.app.ui.components.SettingsAction
import com.focuscoin.app.ui.components.StatTile
import com.focuscoin.app.ui.components.TabScreen
import com.focuscoin.app.ui.components.TextButton
import com.focuscoin.app.ui.common.rememberProfileText
import com.focuscoin.app.ui.common.clockText
import com.focuscoin.app.ui.components.WeekChart
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HomeScreen(state: HomeUiState, callbacks: HomeCallbacks) {
    TabScreen {
        ScreenTitle(stringResource(R.string.home_title), trailing = { SettingsAction(callbacks.onOpenSettings) })
        Column(verticalArrangement = Arrangement.spacedBy(FcSpace.sectionGap)) {
            if (state.alerts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(FcSpace.md)) {
                    state.alerts.forEach { alert ->
                        HomeAlertCard(alert, state.nothingToBlock?.name.orEmpty()) { callbacks.onAlertAction(alert) }
                    }
                }
            }
            Hero(state, callbacks)
            if (state.multiProfile) {
                Column(verticalArrangement = Arrangement.spacedBy(FcSpace.md)) {
                    state.profiles.forEach { profile -> ProfileCard(state, profile, callbacks) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(FcSpace.md)) {
                StatTile(stringResource(R.string.stat_today), Formatters.duration(state.todayMs), Modifier.weight(1f))
                StatTile(stringResource(R.string.stat_week), Formatters.duration(state.weekMs), Modifier.weight(1f))
            }
            ChartCard(state)
            BlockedAppsRow(state) { callbacks.onOpenApps(null) }
            Spacer(Modifier.height(FcSpace.xs))
        }
    }
}

@Composable
private fun HomeAlertCard(alert: HomeAlert, nothingToBlockName: String, onAction: () -> Unit) {
    when (alert) {
        HomeAlert.SERVICE_OFF ->
            AlertCard(stringResource(R.string.alert_service_title), stringResource(R.string.alert_service_body), stringResource(R.string.action_fix), onAction)
        HomeAlert.NFC_OFF ->
            AlertCard(stringResource(R.string.alert_nfc_title), stringResource(R.string.alert_nfc_body), stringResource(R.string.action_turn_on), onAction)
        HomeAlert.NO_COINS ->
            AlertCard(stringResource(R.string.alert_coins_title), stringResource(R.string.alert_coins_body), stringResource(R.string.action_add_coin), onAction)
        HomeAlert.NOTHING_TO_BLOCK -> AlertCard(
            stringResource(R.string.alert_nothing_title),
            stringResource(R.string.alert_nothing_body, nothingToBlockName),
            stringResource(R.string.action_choose),
            onAction,
        )
    }
}

@Composable
private fun Hero(state: HomeUiState, callbacks: HomeCallbacks) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FcSpace.md),
    ) {
        CoinRing(locked = state.locked, modifier = Modifier.padding(vertical = FcSpace.sm))
        val single = state.single
        if (state.locked && state.multiProfile) {
            // SPEC 13.5: multi-profile the hero keeps only the ring and the title; the cards carry the rest.
            Text(stringResource(R.string.home_locked_title), style = FcType.titleXL)
        } else if (state.locked && single != null) {
            Text(stringResource(R.string.home_locked_title), style = FcType.titleXL)
            Text(Formatters.timer(state.elapsedMs(single)), style = FcType.display, maxLines = 1)
            Text(
                startedLine(single),
                style = FcType.bodySmall,
                color = FcColors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Text(stringResource(R.string.home_locked_hint), style = FcType.body, color = FcColors.textSecondary)
            if (single.allowEmergency) {
                TextButton(
                    stringResource(R.string.action_emergency_unlock),
                    { callbacks.onEmergencyUnlock(single.id) },
                    color = FcColors.danger,
                )
            }
        } else {
            Text(stringResource(R.string.home_idle_title), style = FcType.titleXL)
            Text(
                stringResource(R.string.home_idle_body),
                style = FcType.body,
                color = FcColors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = FcSpace.md),
            )
        }
    }
}

/** "Started {time} · {blockCount}" for a LOCKED profile. */
@Composable
private fun startedLine(profile: ProfileCardState): String {
    val text = rememberProfileText()
    return stringResource(R.string.home_started_line, clockText(profile.startedAtMs), text.blockCount(profile.apps, profile.sites, profile.adult))
}

/** One profile on multi-profile Home (SPEC 13.5). Tapping it opens the Apps tab on that profile. */
@Composable
private fun ProfileCard(state: HomeUiState, profile: ProfileCardState, callbacks: HomeCallbacks) {
    FcCard(Modifier.fillMaxWidth(), onClick = { callbacks.onOpenApps(profile.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpace.md)) {
            Text(profile.name, Modifier.weight(1f), style = FcType.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(if (profile.locked) R.string.profile_status_locked else R.string.profile_status_unlocked),
                style = FcType.label,
                color = if (profile.locked) FcColors.coin else FcColors.textSecondary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(FcSpace.xs))
        if (profile.locked) {
            Text(Formatters.timer(state.elapsedMs(profile)), style = FcType.bodyTabular, maxLines = 1)
            Text(startedLine(profile), style = FcType.bodySmall, color = FcColors.textSecondary)
            if (profile.allowEmergency) {
                TextButton(
                    stringResource(R.string.action_emergency_unlock),
                    { callbacks.onEmergencyUnlock(profile.id) },
                    modifier = Modifier.offset(x = -FcSpace.md),
                    color = FcColors.danger,
                )
            }
        } else {
            val text = rememberProfileText()
            Text(
                when {
                    !profile.hasCoin -> stringResource(R.string.profile_card_no_coin)
                    profile.listEmpty -> stringResource(R.string.profile_card_nothing)
                    else -> text.blockList(profile.apps, profile.sites, profile.adult)
                },
                style = FcType.bodySmall,
                color = FcColors.textSecondary,
            )
        }
    }
}

@Composable
private fun ChartCard(state: HomeUiState) {
    val bars = state.days.mapIndexed { index, day ->
        ChartBar(
            label = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
            valueMs = day.focusMs,
            highlighted = index == state.days.lastIndex,
        )
    }
    FcCard(Modifier.fillMaxWidth()) { WeekChart(bars) }
}

@Composable
private fun BlockedAppsRow(state: HomeUiState, onClick: () -> Unit) {
    FcCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpace.md)) {
            OverlappingIcons(
                icons = state.blockedIcons.map { it.label to it.icon },
                extra = (state.blockedCount - state.blockedIcons.size).coerceAtLeast(0),
            )
            Text(
                pluralStringResource(R.plurals.apps_blocked_count, state.blockedCount, state.blockedCount),
                Modifier.weight(1f),
                style = FcType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                tint = FcColors.textMuted,
            )
        }
    }
}
