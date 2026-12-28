package com.focuscoin.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Type tokens (SPEC section 7), system default font. */
object FcType {
    val display = TextStyle(
        fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Medium,
        letterSpacing = (-0.5).sp, fontFeatureSettings = "tnum",
    )
    val titleXL = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
    val title = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal)
    val bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val label = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp)

    /** Body weight used for button captions and row titles. */
    val bodyStrong = body.copy(fontWeight = FontWeight.SemiBold)

    /** Body with tabular figures, for text that ticks. */
    val bodyTabular = body.copy(fontFeatureSettings = "tnum")
}

internal val FcMaterialTypography = Typography(
    displayLarge = FcType.display,
    headlineLarge = FcType.titleXL,
    titleLarge = FcType.title,
    titleMedium = FcType.bodyStrong,
    bodyLarge = FcType.body,
    bodyMedium = FcType.bodySmall,
    bodySmall = FcType.label,
    labelLarge = FcType.bodyStrong,
    labelMedium = FcType.label,
    labelSmall = FcType.label,
)
