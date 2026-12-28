package com.focuscoin.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcShapes
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

@Composable
fun FcCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = FcColors.surface,
    contentPadding: PaddingValues = PaddingValues(FcSpace.cardPadding),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = FcShapes.card, color = color) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(modifier = modifier, shape = FcShapes.card, color = color) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

/** Surface with a 3 dp accent bar on the left and a trailing action. */
@Composable
fun AlertCard(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxWidth(), shape = FcShapes.card, color = FcColors.surface) {
        Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(FcSize.accentBar)
                    .background(FcColors.coin),
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = FcSpace.lg, top = FcSpace.md, bottom = FcSpace.md),
            ) {
                Text(title, style = FcType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(body, style = FcType.bodySmall, color = FcColors.textSecondary)
            }
            TextButton(
                text = actionLabel,
                onClick = onAction,
                modifier = Modifier.padding(horizontal = FcSpace.xs),
                color = FcColors.coin,
            )
        }
    }
}

/** A label above a value, e.g. total focus time. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    FcCard(modifier = modifier) {
        Text(label, style = FcType.label, color = FcColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(FcSpace.xs))
        Text(value, style = FcType.titleXL, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Notice shown while a session is active and some control is disabled. */
@Composable
fun NoticeBanner(text: String, modifier: Modifier = Modifier) {
    FcCard(modifier = modifier.fillMaxWidth(), color = FcColors.surfaceRaised) {
        Row(horizontalArrangement = Arrangement.spacedBy(FcSpace.md), verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = FcColors.coin,
                modifier = Modifier
                    .padding(top = FcSpace.xxs)
                    .size(FcSize.iconSmall),
            )
            Text(text, style = FcType.bodySmall, color = FcColors.textSecondary)
        }
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(FcSize.divider).clip(FcShapes.accent).background(FcColors.outline))
}
