package com.focuscoin.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcShapes
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

@Composable
private fun FcButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    container: Color,
    content: Color,
    height: Dp,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(height),
        enabled = enabled,
        shape = FcShapes.pill,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = FcColors.surfaceRaised,
            disabledContentColor = FcColors.textMuted,
        ),
        contentPadding = PaddingValues(horizontal = FcSpace.xxl),
    ) {
        Text(text, style = FcType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Coin fill, onCoin text. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    FcButton(text, onClick, modifier, enabled, FcColors.coin, FcColors.onCoin, FcSize.button)

/** surfaceRaised fill. [compact] uses the 48 dp touch target height for inline row actions. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) = FcButton(
    text, onClick, modifier, enabled, FcColors.surfaceRaised, FcColors.textPrimary,
    if (compact) FcSize.touchTarget else FcSize.button,
)

/** Danger fill for destructive confirmations such as the emergency unlock. */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    FcButton(text, onClick, modifier, enabled, FcColors.danger, FcColors.onCoin, FcSize.button)

@Composable
fun TextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = FcColors.textSecondary,
) {
    androidx.compose.material3.TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = FcSize.touchTarget),
        enabled = enabled,
        shape = FcShapes.pill,
        colors = ButtonDefaults.textButtonColors(contentColor = color, disabledContentColor = FcColors.textMuted),
    ) {
        Text(text, style = FcType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
