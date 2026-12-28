package com.focuscoin.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

private const val ARC_COUNT = 4
private const val ARC_START = -40f
private const val ARC_SWEEP = 80f
private const val RADIUS_STEP = 0.18f
private const val CENTER_X = 0.071f
private const val STROKE = 0.085f

/** Four-wave contactless/NFC glyph drawn on a Canvas; scales with [size]. */
@Composable
fun ContactlessGlyph(size: Dp, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val cx = w * CENTER_X
        val cy = this.size.height / 2f
        for (i in 1..ARC_COUNT) {
            val r = w * RADIUS_STEP * i
            drawArc(
                color = color,
                startAngle = ARC_START,
                sweepAngle = ARC_SWEEP,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2, r * 2),
                style = Stroke(width = w * STROKE, cap = StrokeCap.Round),
            )
        }
    }
}
