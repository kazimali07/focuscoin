package com.focuscoin.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSize

private const val REFERENCE_DP = 176f
private const val RIPPLE_DP = 216f
private const val FILL_MS = 400
private const val RIPPLE_MS = 2400
private const val SCALE_FROM = 0.94f

/**
 * The app's signature element (SPEC section 7). Idle: outline ring, contactless glyph and an expanding ripple.
 * Locked: amber coin with inner ring, lock glyph and glow. All dimensions scale with [size], where
 * [size] is the diameter of the coin itself (176 dp by default).
 */
@Composable
fun CoinRing(
    locked: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = FcSize.ringIdle,
) {
    val unit = size / REFERENCE_DP
    val progress by animateFloatAsState(if (locked) 1f else 0f, tween(FILL_MS), label = "coinFill")

    // Scale 0.94 -> 1 whenever the state changes (not on first composition).
    val scale = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(locked) {
        if (first[0]) {
            first[0] = false
        } else {
            scale.snapTo(SCALE_FROM)
            scale.animateTo(1f, tween(FILL_MS))
        }
    }

    val ripple = rememberInfiniteTransition(label = "ripple").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(RIPPLE_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "rippleT",
    )

    Box(
        modifier
            .size(unit * RIPPLE_DP)
            .scale(scale.value),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(unit * RIPPLE_DP)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val u = unit.toPx()
            val p = progress
            val idleAlpha = 1f - p

            // Ripple (idle only): 176 -> 216 dp while fading 25% -> 0%.
            if (idleAlpha > 0f) {
                val t = ripple.value
                val radius = lerp(REFERENCE_DP, RIPPLE_DP, t) / 2f * u
                drawCircle(
                    color = FcColors.textSecondary.copy(alpha = 0.25f * (1f - t) * idleAlpha),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 2f * u),
                )
            }
            // Glow behind the locked coin.
            if (p > 0f) {
                val glowRadius = RIPPLE_DP / 2f * u
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(FcColors.coin.copy(alpha = 0.18f * p), FcColors.transparent),
                        center = center,
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = center,
                )
            }
            val coinRadius = REFERENCE_DP / 2f * u
            // Idle outline ring.
            if (idleAlpha > 0f) {
                drawCircle(
                    color = FcColors.outline.copy(alpha = idleAlpha),
                    radius = coinRadius - 1f * u,
                    center = center,
                    style = Stroke(width = 2f * u),
                )
            }
            // Locked fill and inner ring.
            if (p > 0f) {
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(FcColors.coinLight.copy(alpha = p), FcColors.coinDeep.copy(alpha = p)),
                        startY = center.y - coinRadius,
                        endY = center.y + coinRadius,
                    ),
                    radius = coinRadius,
                    center = center,
                )
                drawCircle(
                    color = FcColors.onCoin.copy(alpha = 0.2f * p),
                    radius = 156f / 2f * u,
                    center = center,
                    style = Stroke(width = 1.5f * u),
                )
            }
        }
        ContactlessGlyph(unit * 40f, FcColors.textSecondary, Modifier.alpha(1f - progress))
        Icon(
            Icons.Rounded.Lock,
            contentDescription = null,
            tint = FcColors.onCoin,
            modifier = Modifier.size(unit * 44f).alpha(progress),
        )
    }
}
