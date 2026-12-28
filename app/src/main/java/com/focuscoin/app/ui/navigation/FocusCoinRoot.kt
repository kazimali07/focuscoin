package com.focuscoin.app.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.focuscoin.app.AppContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.focuscoin.app.ui.apps.AppsRoute
import com.focuscoin.app.ui.coins.AddCoinRoute
import com.focuscoin.app.ui.coins.CoinsRoute
import com.focuscoin.app.ui.emergency.EmergencyPass
import com.focuscoin.app.ui.emergency.EmergencyRoute
import com.focuscoin.app.ui.history.HistoryRoute
import com.focuscoin.app.ui.home.HomeRoute
import com.focuscoin.app.ui.onboarding.OnboardingRoute
import com.focuscoin.app.ui.pin.PinGate
import com.focuscoin.app.ui.profile.ProfileSettingsRoute
import com.focuscoin.app.ui.settings.SettingsRoute
import com.focuscoin.app.ui.theme.FocusCoinTheme
import com.focuscoin.app.ui.websites.WebsitesRoute

private const val FADE_MS = 200
private val TAB_ROUTES = listOf(Routes.HOME, Routes.APPS, Routes.COINS, Routes.HISTORY)

/**
 * Single entry of the app UI: first-launch routing, the bottom bar and every route.
 *
 * SPEC 14.5 P2/P3: while [AppContainer.appLock] is locked the navigation graph is not composed at all, so
 * no screen behind the PIN can show or run; the PIN gate shows instead, or the Emergency unlock screen
 * when [emergencyPass] holds a request that arrived while locked. Route requests that arrive while locked
 * wait and are applied once the right PIN is entered.
 */
@Composable
fun FocusCoinRoot(
    container: AppContainer,
    routeRequest: RouteRequest?,
    emergencyPass: EmergencyPass? = null,
    onEmergencyPassChange: (EmergencyPass?) -> Unit = {},
) {
    val navController = rememberNavController()
    // Read once: onboarding completes while this root is alive and must not restart the graph.
    val startRoute = remember { if (container.prefs.onboardingComplete.value) Routes.HOME else Routes.ONBOARDING }
    val locked by container.appLock.locked.collectAsState()

    // Profile the Apps tab should select when it next shows (SPEC 13.5); consumed by AppsRoute.
    var appsSelection by rememberSaveable { mutableStateOf<Long?>(null) }
    val openApps: (Long?) -> Unit = { profileId ->
        if (profileId != null) appsSelection = profileId
        navController.openRoute(Routes.APPS)
    }
    val firstProfileId = { container.profileRepository.first()?.id }

    // The graph leaves composition while locked and comes back on unlock; a request is applied only once.
    var appliedRequestId by remember { mutableLongStateOf(-1L) }

    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (Int) -> Unit = remember(snackbar, scope, context) {
        { id ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(context.getString(id))
            }
        }
    }

    LaunchedEffect(locked) {
        if (!locked) {
            if (emergencyPass != null) onEmergencyPassChange(null)
            return@LaunchedEffect
        }
        // P3: locked again while the Emergency unlock screen was open: keep that screen, without the PIN.
        val entry = navController.currentBackStackEntry
        if (emergencyPass == null && entry?.destination?.route == Routes.EMERGENCY_PATTERN) {
            val candidates = Routes.parseCandidates(entry.arguments?.getString(Routes.ARG_CANDIDATES))
            navController.popBackStack()
            onEmergencyPassChange(EmergencyPass(candidates, SystemClock.elapsedRealtimeNanos()))
        }
    }

    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    FocusCoinTheme {
        MainScaffold(
            showBottomBar = !locked && currentRoute in TAB_ROUTES,
            selected = currentRoute.orEmpty(),
            onSelect = { navController.openRoute(it) },
            snackbarHostState = snackbar,
        ) { contentModifier ->
            when {
                locked && emergencyPass != null -> Box(contentModifier) {
                    // Leaving it for any other screen while locked shows the PIN screen (P3).
                    BackHandler { onEmergencyPassChange(null) }
                    EmergencyRoute(onClose = { onEmergencyPassChange(null) }, pass = emergencyPass)
                }
                locked -> Box(contentModifier) { PinGate(onMessage = showMessage) }
                else -> {
                    LaunchedEffect(routeRequest?.id) {
                        val request = routeRequest ?: return@LaunchedEffect
                        if (request.id == appliedRequestId) return@LaunchedEffect
                        // The graph is attached by NavHost below; wait for it before navigating (cold start from a tap or debug hook).
                        navController.currentBackStackEntryFlow.first()
                        val profileId = request.profileIds.firstOrNull()?.takeIf { id -> container.profileRepository.find(id) != null }
                        when (request.route) {
                            Routes.EMERGENCY -> navController.openRoute(Routes.emergency(request.profileIds))
                            Routes.APPS -> openApps(profileId)
                            Routes.WEBSITES -> (profileId ?: firstProfileId())?.let { id -> navController.openRoute(Routes.websites(id)) }
                            Routes.PROFILE -> profileId?.let { id -> navController.openRoute(Routes.profile(id)) }
                            else -> navController.openRoute(request.route)
                        }
                        appliedRequestId = request.id
                    }
                    AppNavHost(container, navController, startRoute, contentModifier, appsSelection, { appsSelection = null }, openApps, firstProfileId, showMessage)
                }
            }
        }
    }
}

@Composable
private fun AppNavHost(
    container: AppContainer,
    navController: NavHostController,
    startRoute: String,
    contentModifier: Modifier,
    appsSelection: Long?,
    onAppsSelectionHandled: () -> Unit,
    openApps: (Long?) -> Unit,
    firstProfileId: () -> Long?,
    showMessage: (Int) -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = startRoute,
        modifier = contentModifier,
        enterTransition = { fadeIn(tween(FADE_MS)) },
        exitTransition = { fadeOut(tween(FADE_MS)) },
        popEnterTransition = { fadeIn(tween(FADE_MS)) },
        popExitTransition = { fadeOut(tween(FADE_MS)) },
    ) {
        composable(Routes.HOME) {
            HomeRoute(
                onOpenSettings = { navController.openRoute(Routes.SETTINGS) },
                onAddCoin = { navController.openRoute(Routes.ADD_COIN) },
                onOpenApps = openApps,
                onEmergencyUnlock = { candidates -> navController.openRoute(Routes.emergency(candidates)) },
            )
        }
        composable(Routes.APPS) {
            AppsRoute(
                requestedProfileId = appsSelection,
                onRequestHandled = onAppsSelectionHandled,
                onOpenWebsites = { id -> navController.openRoute(Routes.websites(id)) },
                onOpenProfileSettings = { id -> navController.openRoute(Routes.profile(id)) },
            )
        }
        composable(Routes.COINS) { CoinsRoute(onAddCoin = { navController.openRoute(Routes.ADD_COIN) }) }
        composable(Routes.HISTORY) { HistoryRoute() }
        composable(Routes.SETTINGS) { SettingsRoute(onBack = { navController.leave() }, onMessage = showMessage) }
        composable(
            Routes.WEBSITES_PATTERN,
            arguments = listOf(navArgument(Routes.ARG_PROFILE_ID) { type = NavType.LongType }),
        ) { WebsitesRoute(onBack = { navController.leave() }) }
        composable(
            Routes.PROFILE_PATTERN,
            arguments = listOf(navArgument(Routes.ARG_PROFILE_ID) { type = NavType.LongType }),
        ) {
            ProfileSettingsRoute(
                onBack = { navController.leave() },
                // SPEC 13.5: after a delete, return to the Apps tab on the first profile.
                onDeleted = { openApps(firstProfileId()) },
            )
        }
        composable(Routes.ADD_COIN) {
            AddCoinRoute(
                onClose = { navController.leave() },
                // SPEC 13.5: after saving into a new profile, open the Apps tab with it selected.
                onSavedToNewProfile = { id -> openApps(id) },
            )
        }
        composable(
            Routes.EMERGENCY_PATTERN,
            arguments = listOf(
                navArgument(Routes.ARG_CANDIDATES) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { EmergencyRoute(onClose = { navController.leave() }) }
        composable(Routes.ONBOARDING) {
            OnboardingRoute(
                onFinished = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}

/** Tabs switch in place and drop everything above them; every other route is pushed on top of the current one. */
private fun NavHostController.openRoute(route: String) {
    if (route in TAB_ROUTES) {
        navigate(route) {
            // Always land on the tab's root: nothing above Home is saved or restored.
            popUpTo(Routes.HOME)
            launchSingleTop = true
        }
    } else if (currentDestination?.route != route) {
        navigate(route) { launchSingleTop = true }
    }
}

/** Close a pushed route; if it was the only one (opened cold), land on Home. */
private fun NavHostController.leave() {
    if (!popBackStack()) {
        navigate(Routes.HOME) { launchSingleTop = true }
    }
}
