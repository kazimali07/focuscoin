package com.focuscoin.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcShapes
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

enum class ChipTone { Neutral, Ok, Danger, Off }

@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier, tone: ChipTone = ChipTone.Neutral) {
    val (fg, bg) = when (tone) {
        ChipTone.Neutral -> FcColors.textSecondary to FcColors.surfaceRaised
        ChipTone.Ok -> FcColors.ok to FcColors.ok.copy(alpha = 0.14f)
        ChipTone.Danger -> FcColors.danger to FcColors.danger.copy(alpha = 0.14f)
        ChipTone.Off -> FcColors.textMuted to FcColors.surfaceRaised
    }
    Box(
        modifier
            .heightIn(min = FcSize.chipHeight)
            .clip(FcShapes.chip)
            .background(bg)
            .padding(horizontal = FcSpace.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = FcType.label, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = FcSpace.xs),
        style = FcType.label,
        color = FcColors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Centred title, body and optional action with a visual above. */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    visual: @Composable () -> Unit = {},
    action: @Composable () -> Unit = {},
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = FcSpace.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FcSpace.md),
    ) {
        visual()
        Text(title, style = FcType.title, textAlign = TextAlign.Center)
        Text(body, style = FcType.body, color = FcColors.textSecondary, textAlign = TextAlign.Center)
        action()
    }
}

/** An app icon, or a neutral tile with the app's initial when the icon is unavailable. */
@Composable
fun AppIconImage(icon: ImageBitmap?, label: String, size: Dp, modifier: Modifier = Modifier) {
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = modifier.size(size).clip(FcShapes.iconTile))
    } else {
        Box(
            modifier
                .size(size)
                .clip(FcShapes.iconTile)
                .background(FcColors.surfaceRaised),
            contentAlignment = Alignment.Center,
        ) {
            Text(label.take(1).uppercase(), style = FcType.bodyStrong, color = FcColors.textSecondary)
        }
    }
}

/** Globe glyph on a round surfaceRaised tile, the size of an app icon in a list; stands for a website. */
@Composable
fun GlobeTile(modifier: Modifier = Modifier) = IconTile(Icons.Rounded.Language, modifier)

/** A glyph on a round surfaceRaised tile, the size of an app icon in a list. */
@Composable
fun IconTile(icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(FcSize.appIcon)
            .clip(FcShapes.pill)
            .background(FcColors.surfaceRaised),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = FcColors.textSecondary, modifier = Modifier.size(FcSize.iconSmall))
    }
}

/** Overlapping app icons with a "+N" bubble when there are more than shown. */
@Composable
fun OverlappingIcons(icons: List<Pair<String, ImageBitmap?>>, extra: Int, modifier: Modifier = Modifier) {
    val count = icons.size + if (extra > 0) 1 else 0
    if (count == 0) return
    val step = FcSize.overlapStep
    Box(modifier.width(step * (count - 1) + FcSize.appIconSmall).height(FcSize.appIconSmall)) {
        icons.forEachIndexed { index, (label, bitmap) ->
            AppIconImage(
                bitmap, label, FcSize.appIconSmall,
                Modifier
                    .offset(x = step * index)
                    .border(FcSize.appIconBorder, FcColors.surface, FcShapes.iconTile),
            )
        }
        if (extra > 0) {
            Box(
                Modifier
                    .offset(x = step * icons.size)
                    .size(FcSize.appIconSmall)
                    .clip(FcShapes.iconTile)
                    .background(FcColors.surfaceRaised)
                    .border(FcSize.appIconBorder, FcColors.surface, FcShapes.iconTile),
                contentAlignment = Alignment.Center,
            ) {
                Text("+$extra", style = FcType.label, maxLines = 1)
            }
        }
    }
}

/** Segmented progress at the top of onboarding. [current] is 1-based. */
@Composable
fun SegmentedProgress(total: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpace.sm)) {
        repeat(total) { index ->
            Box(
                Modifier
                    .weight(1f)
                    .height(FcSize.progressSegment)
                    .clip(FcShapes.chip)
                    .background(if (index < current) FcColors.coin else FcColors.outline),
            )
        }
    }
}

data class ChartBar(val label: String, val valueMs: Long, val highlighted: Boolean)

/** Seven bars with a label under each. With no data the bars are flat at 2 dp. */
@Composable
fun WeekChart(bars: List<ChartBar>, modifier: Modifier = Modifier) {
    val max = bars.maxOfOrNull { it.valueMs } ?: 0L
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEach { bar ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Box(Modifier.height(FcSize.chartHeight), contentAlignment = Alignment.BottomCenter) {
                    val fraction = if (max > 0) bar.valueMs.toFloat() / max else 0f
                    val barHeight = (FcSize.chartHeight * fraction).coerceAtLeast(FcSize.chartBarMin)
                    Box(
                        Modifier
                            .width(FcSize.chartBarWidth)
                            .height(barHeight)
                            .clip(FcShapes.bar)
                            .background(if (bar.highlighted) FcColors.coin else FcColors.outline),
                    )
                }
                Spacer(Modifier.height(FcSpace.sm))
                Text(bar.label, style = FcType.label, color = FcColors.textMuted, maxLines = 1)
            }
        }
    }
}
