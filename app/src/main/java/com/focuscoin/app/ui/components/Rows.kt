package com.focuscoin.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.focuscoin.app.R
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcShapes
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

@Composable
fun FcSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = FcColors.onCoin,
            checkedTrackColor = FcColors.coin,
            checkedBorderColor = FcColors.coin,
            uncheckedThumbColor = FcColors.textMuted,
            uncheckedTrackColor = FcColors.surfaceRaised,
            uncheckedBorderColor = FcColors.outline,
            disabledCheckedThumbColor = FcColors.onCoin.copy(alpha = 0.6f),
            disabledCheckedTrackColor = FcColors.coin.copy(alpha = 0.4f),
            disabledCheckedBorderColor = FcColors.transparent,
            disabledUncheckedThumbColor = FcColors.textMuted,
            disabledUncheckedTrackColor = FcColors.surfaceRaised,
            disabledUncheckedBorderColor = FcColors.outline,
        ),
    )
}

/** App icon, name (ellipsised) and switch. */
@Composable
fun AppRow(
    icon: ImageBitmap?,
    name: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = FcSize.touchTarget + FcSpace.sm)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FcSpace.lg),
    ) {
        AppIconImage(icon, name, FcSize.appIcon)
        Text(
            name,
            modifier = Modifier.weight(1f),
            style = FcType.body,
            color = if (enabled || !checked) FcColors.textPrimary else FcColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        FcSwitch(checked, null, enabled)
    }
}

/** A registered coin: glyph, name, meta line, caption and an overflow menu. */
@Composable
fun CoinRow(
    name: String,
    meta: String,
    caption: String,
    deleteEnabled: Boolean,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FcCard(modifier = modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = FcSpace.cardPadding, top = FcSpace.md, bottom = FcSpace.md, end = FcSpace.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpace.lg)) {
            Box(
                Modifier
                    .size(FcSize.coinGlyph)
                    .border(FcSize.badgeBorder, FcColors.outline, FcShapes.pill),
                contentAlignment = Alignment.Center,
            ) {
                ContactlessGlyph(FcSize.iconSmall, FcColors.textSecondary)
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = FcType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(meta, style = FcType.bodySmall, color = FcColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(caption, style = FcType.label, color = FcColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            var open by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { open = true }, modifier = Modifier.size(FcSize.touchTarget)) {
                    Icon(Icons.Rounded.MoreVert, stringResource(R.string.cd_more), tint = FcColors.textSecondary)
                }
                DropdownMenu(
                    expanded = open,
                    onDismissRequest = { open = false },
                    containerColor = FcColors.surfaceRaised,
                    shape = FcShapes.card,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.coin_rename), style = FcType.body) },
                        onClick = { open = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.coin_delete),
                                style = FcType.body,
                                color = if (deleteEnabled) FcColors.danger else FcColors.textMuted,
                            )
                        },
                        enabled = deleteEnabled,
                        onClick = { open = false; onDelete() },
                    )
                }
            }
        }
    }
}

/** Title with an optional subtitle, a status chip and an optional action button below. */
@Composable
fun StatusRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    status: String? = null,
    statusTone: ChipTone = ChipTone.Neutral,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    primaryAction: Boolean = false,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpace.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpace.md)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = FcType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = FcType.bodySmall, color = FcColors.textSecondary)
            }
            if (status != null) StatusChip(status, tone = statusTone)
        }
        if (actionLabel != null) {
            if (primaryAction) PrimaryButton(actionLabel, onAction, Modifier.fillMaxWidth())
            else SecondaryButton(actionLabel, onAction, Modifier.fillMaxWidth(), compact = true)
        }
    }
}

/**
 * One option of a single-choice group: radio, [title], optional [trailing] text (for example a status
 * or a timer) and optional [subtitle]. Exposes the radio-button role and the selected state; at least
 * the touch-target height. Put the rows in a parent with `Modifier.selectableGroup()`.
 */
@Composable
fun RadioRow(
    title: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailing: String? = null,
    trailingStyle: androidx.compose.ui.text.TextStyle = FcType.label,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = FcSize.touchTarget + FcSpace.sm)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FcSpace.md),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
            colors = RadioButtonDefaults.colors(
                selectedColor = FcColors.coin,
                unselectedColor = FcColors.textSecondary,
                disabledSelectedColor = FcColors.textMuted,
                disabledUnselectedColor = FcColors.outline,
            ),
        )
        Text(
            title,
            Modifier.weight(1f),
            style = FcType.body,
            color = if (enabled) FcColors.textPrimary else FcColors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) {
            Text(trailing, style = trailingStyle, color = if (enabled) FcColors.textSecondary else FcColors.textMuted, maxLines = 1)
        }
    }
}

/**
 * A single-select chip: surfaceRaised, or coin at 16% alpha with coin text when selected (as the bottom
 * bar's indicator). Exposes the radio-button role and the selected state; the tappable area is at least
 * the touch-target height. Put the chips in a parent with `Modifier.selectableGroup()`.
 */
@Composable
fun SelectChip(text: String, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = FcSize.touchTarget)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .clip(FcShapes.chip)
                .background(if (selected) FcColors.coin.copy(alpha = 0.16f) else FcColors.surfaceRaised)
                .padding(horizontal = FcSpace.lg, vertical = FcSpace.sm),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = FcType.bodySmall,
                color = if (selected) FcColors.coin else FcColors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

/** A tappable row with a trailing slot, used for expandable help. */
@Composable
fun ClickableRow(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = FcSize.touchTarget)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) { content() }
}
