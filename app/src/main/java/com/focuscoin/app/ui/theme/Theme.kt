package com.focuscoin.app.ui.theme

import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

private val FcColorScheme = darkColorScheme(
    primary = FcColors.coin,
    onPrimary = FcColors.onCoin,
    secondary = FcColors.surfaceRaised,
    onSecondary = FcColors.textPrimary,
    background = FcColors.bg,
    onBackground = FcColors.textPrimary,
    surface = FcColors.surface,
    onSurface = FcColors.textPrimary,
    surfaceVariant = FcColors.surfaceRaised,
    onSurfaceVariant = FcColors.textSecondary,
    surfaceContainer = FcColors.surfaceRaised,
    surfaceContainerHigh = FcColors.surfaceRaised,
    outline = FcColors.outline,
    outlineVariant = FcColors.outline,
    error = FcColors.danger,
    onError = FcColors.onCoin,
)

/** Dark theme only, regardless of the system setting. */
@Composable
fun FocusCoinTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = FcColorScheme, typography = FcMaterialTypography) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = FcColors.bg,
            contentColor = FcColors.textPrimary,
            content = content,
        )
    }
}

/** Transparent system bars with light icons; used by every activity. */
fun ComponentActivity.enableFocusCoinEdgeToEdge() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
    )
    if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
}
