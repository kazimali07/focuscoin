package com.focuscoin.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.focuscoin.app.R
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

private val TabInsets @Composable get() =
    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

/**
 * Container for a tab screen (the bottom bar lives outside it and handles the bottom inset).
 * Content scrolls when it does not fit.
 */
@Composable
fun TabScreen(
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(TabInsets)
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = FcSpace.screenPadding),
        content = content,
    )
}

/**
 * Container for full-screen routes: safe-drawing insets (bars, cutout, keyboard), an optional pinned
 * [header], scrolling content and an optional pinned [footer] that stays above the keyboard.
 * Scrolling content is at least as tall as the available space so it can be centred.
 */
@Composable
fun FullScreen(
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    header: (@Composable ColumnScope.() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        header?.invoke(this)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val minHeight = maxHeight
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (scrollable) Modifier.verticalScroll(rememberScrollState()).heightIn(min = minHeight)
                        else Modifier.fillMaxHeight(),
                    )
                    .padding(horizontal = FcSpace.screenPadding),
                verticalArrangement = verticalArrangement,
                horizontalAlignment = horizontalAlignment,
                content = content,
            )
        }
        if (footer != null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FcSpace.screenPadding, vertical = FcSpace.lg),
                verticalArrangement = Arrangement.spacedBy(FcSpace.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = footer,
            )
        }
    }
}

/** Title row for tab screens. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = FcSize.touchTarget + FcSpace.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = FcType.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

@Composable
fun IconAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, modifier = modifier.size(FcSize.touchTarget), enabled = enabled) {
        Icon(icon, description, tint = if (enabled) FcColors.textSecondary else FcColors.textMuted)
    }
}

@Composable
fun SettingsAction(onClick: () -> Unit) =
    IconAction(Icons.Rounded.Settings, stringResource(R.string.cd_settings), onClick)

/** Top bar for pushed screens: back arrow or close icon, then the title, with an optional [label] above the title. */
@Composable
fun BackTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    close: Boolean = false,
    label: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = FcSpace.xs, vertical = FcSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FcSpace.xs),
    ) {
        if (close) {
            IconAction(Icons.Rounded.Close, stringResource(R.string.cd_close), onBack)
        } else {
            IconAction(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), onBack)
        }
        Column(Modifier.weight(1f)) {
            if (label != null) {
                Text(label, style = FcType.label, color = FcColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(title, style = FcType.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
