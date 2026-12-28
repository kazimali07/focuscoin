package com.focuscoin.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Spacing on the 4 dp grid. */
object FcSpace {
    val zero = 0.dp
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    val huge = 48.dp

    val screenPadding = 20.dp
    val cardPadding = 16.dp
    val sectionGap = 24.dp
}

/** Fixed component dimensions. */
object FcSize {
    val button = 52.dp
    val touchTarget = 48.dp
    val cardRadius = 20.dp
    val accentBar = 3.dp
    val divider = 1.dp
    val appIcon = 40.dp
    val appIconSmall = 28.dp
    val appIconHero = 72.dp
    val globeHero = 36.dp
    val iconSmall = 20.dp
    val icon = 24.dp
    val coinGlyph = 40.dp
    val chartHeight = 96.dp
    val chartBarMin = 2.dp
    val chartBarWidth = 20.dp
    val progressSegment = 4.dp
    val ringIdle = 176.dp
    val ringSmall = 112.dp
    val ringPrompt = 144.dp
    val countdown = 160.dp
    val countdownStroke = 8.dp
    val countdownGlyph = 56.dp
    val lockBadge = 28.dp
    val lockBadgeGlyph = 14.dp
    val badgeBorder = 2.dp
    val overlapStep = 20.dp
    val appIconBorder = 2.dp
    val chipHeight = 24.dp
}

object FcShapes {
    val card = RoundedCornerShape(FcSize.cardRadius)
    val pill = CircleShape
    val chip = RoundedCornerShape(50)
    val bar = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
    val iconTile = RoundedCornerShape(10.dp)
    val accent = RoundedCornerShape(2.dp)
}
