package com.focuscoin.app.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Contactless
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.focuscoin.app.R
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcType

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val Tabs = listOf(
    Tab(Routes.HOME, R.string.nav_home, Icons.Rounded.Home),
    Tab(Routes.APPS, R.string.nav_apps, Icons.Rounded.Apps),
    Tab(Routes.COINS, R.string.nav_coins, Icons.Rounded.Contactless),
    Tab(Routes.HISTORY, R.string.nav_history, Icons.Rounded.History),
)

/** Material 3 bar: surface container, coin selection, labels always visible. */
@Composable
fun FocusCoinBottomBar(selected: String, onSelect: (String) -> Unit) {
    NavigationBar(containerColor = FcColors.surface, contentColor = FcColors.textSecondary) {
        Tabs.forEach { tab ->
            NavigationBarItem(
                selected = tab.route == selected,
                onClick = { onSelect(tab.route) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(stringResource(tab.label), style = FcType.label, maxLines = 1) },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = FcColors.coin,
                    selectedTextColor = FcColors.coin,
                    indicatorColor = FcColors.coin.copy(alpha = 0.16f),
                    unselectedIconColor = FcColors.textMuted,
                    unselectedTextColor = FcColors.textMuted,
                ),
            )
        }
    }
}

/**
 * Page frame shared by the app and the screenshot tests: background, optional bottom bar, content, and the
 * snackbars of [snackbarHostState] (SPEC 14.7), above the bottom bar or the navigation bar.
 */
@Composable
fun MainScaffold(
    showBottomBar: Boolean,
    selected: String,
    onSelect: (String) -> Unit,
    snackbarHostState: SnackbarHostState? = null,
    content: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        containerColor = FcColors.bg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { if (showBottomBar) FocusCoinBottomBar(selected, onSelect) },
        snackbarHost = {
            if (snackbarHostState != null) {
                SnackbarHost(
                    snackbarHostState,
                    if (showBottomBar) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                ) { data ->
                    Snackbar(data, containerColor = FcColors.surfaceRaised, contentColor = FcColors.textPrimary)
                }
            }
        },
    ) { padding -> content(Modifier.padding(padding)) }
}
