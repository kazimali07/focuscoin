package com.focuscoin.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.focuscoin.app.R
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.Formatters
import com.focuscoin.app.ui.common.clockText
import com.focuscoin.app.ui.common.dateText
import com.focuscoin.app.ui.components.ChipTone
import com.focuscoin.app.ui.components.Divider
import com.focuscoin.app.ui.components.EmptyState
import com.focuscoin.app.ui.components.FcCard
import com.focuscoin.app.ui.components.ScreenTitle
import com.focuscoin.app.ui.components.SectionHeader
import com.focuscoin.app.ui.components.StatusChip
import com.focuscoin.app.ui.components.TabScreen
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

@Composable
fun HistoryScreen(state: HistoryUiState) {
    TabScreen(scrollable = false) {
        ScreenTitle(stringResource(R.string.history_title))
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = FcSpace.xxl),
            verticalArrangement = Arrangement.spacedBy(FcSpace.sm),
        ) {
            item(key = "summary") { SummaryCard(state) }
            if (state.groups.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = stringResource(R.string.history_empty_title),
                        body = stringResource(R.string.history_empty_body),
                    )
                }
            }
            items(state.groups, key = { it.dayStartMs }) { group ->
                Column(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(FcSpace.sm))
                    SectionHeader(
                        when (group.kind) {
                            DayKind.TODAY -> stringResource(R.string.history_today)
                            DayKind.YESTERDAY -> stringResource(R.string.history_yesterday)
                            DayKind.DATE -> dateText(group.dayStartMs)
                        },
                    )
                    Spacer(Modifier.height(FcSpace.xs))
                    FcCard(contentPadding = PaddingValues(horizontal = FcSpace.cardPadding)) {
                        group.rows.forEachIndexed { index, row ->
                            if (index > 0) Divider()
                            SessionRow(row, state.showProfile)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(state: HistoryUiState) {
    FcCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.history_week_label), style = FcType.label, color = FcColors.textSecondary)
        Spacer(Modifier.height(FcSpace.xs))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(FcSpace.md)) {
            Text(Formatters.duration(state.weekMs), style = FcType.titleXL, maxLines = 1)
            Text(
                pluralStringResource(R.plurals.history_sessions, state.sessionCount, state.sessionCount),
                Modifier.weight(1f),
                style = FcType.bodySmall,
                color = FcColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(FcSpace.md))
        Text(
            stringResource(R.string.history_emergency_used, state.emergencyUsed, state.emergencyAllowance),
            style = FcType.bodySmall,
            color = FcColors.textSecondary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionRow(row: HistoryRow, showProfile: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = FcSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FcSpace.md),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FcSpace.xs)) {
            val start = clockText(row.startMs)
            Text(
                if (row.endMs != null) stringResource(R.string.history_range, start, clockText(row.endMs))
                else stringResource(R.string.history_range_active, start),
                style = FcType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Wraps rather than truncating when a long profile name and the attempts do not fit on one line.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(FcSpace.sm),
                verticalArrangement = Arrangement.spacedBy(FcSpace.xs),
            ) {
                if (showProfile) StatusChip(row.profileName, Modifier.align(Alignment.CenterVertically))
                when (row.reason) {
                    EndReason.COIN -> StatusChip(stringResource(R.string.chip_coin), Modifier.align(Alignment.CenterVertically))
                    EndReason.EMERGENCY ->
                        StatusChip(stringResource(R.string.chip_emergency), Modifier.align(Alignment.CenterVertically), tone = ChipTone.Danger)
                    null -> Unit
                }
                if (row.blockedAttempts > 0) {
                    Text(
                        pluralStringResource(R.plurals.history_attempts, row.blockedAttempts, row.blockedAttempts),
                        Modifier.align(Alignment.CenterVertically),
                        style = FcType.bodySmall,
                        color = FcColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Text(Formatters.duration(row.durationMs), style = FcType.bodyStrong, maxLines = 1)
    }
}
