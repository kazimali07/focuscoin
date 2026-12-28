package com.focuscoin.app.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.appContainer
import com.focuscoin.app.nfc.NfcReader
import com.focuscoin.app.ui.emergency.EmergencyPass
import com.focuscoin.app.ui.navigation.FocusCoinRoot
import com.focuscoin.app.ui.navigation.RouteRequest
import com.focuscoin.app.ui.navigation.Routes
import com.focuscoin.app.ui.theme.enableFocusCoinEdgeToEdge
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var routeRequest by mutableStateOf<RouteRequest?>(null)
    private var nextRequestId = 0L

    /** SPEC 14.5 P3: an Emergency unlock request that arrived while the app was locked. */
    private var emergencyPass by mutableStateOf<EmergencyPass?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableFocusCoinEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = appContainer
        // P6: FLAG_SECURE whenever a PIN is set, from the first frame, and as soon as one is set or removed.
        applySecure(secureWanted(container))
        lifecycleScope.launch {
            combine(container.pinStore.isSet, container.secureDisabled) { set, disabled -> set && !disabled }
                .collect(::applySecure)
        }
        // Only the first creation honours the intent; a recreation keeps its own saved state.
        if (savedInstanceState == null) {
            readRoute(intent)
        } else {
            savedInstanceState.getLongArray(STATE_PASS)?.let { emergencyPass = EmergencyPass(it.toList(), savedInstanceState.getLong(STATE_PASS_KEY)) }
        }
        setContent { FocusCoinRoot(container, routeRequest, emergencyPass) { emergencyPass = it } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readRoute(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        emergencyPass?.let {
            outState.putLongArray(STATE_PASS, it.candidates.toLongArray())
            outState.putLong(STATE_PASS_KEY, it.key)
        }
    }

    override fun onResume() {
        super.onResume()
        val container = appContainer
        container.refreshServiceStatus()
        container.sessionNotification.refresh()
        NfcReader.enable(this) { tag ->
            val appContext = applicationContext
            container.scope.launch { container.nfcRouter.dispatch(appContext, tag) }
        }
    }

    override fun onPause() {
        NfcReader.disable(this)
        super.onPause()
    }

    private fun readRoute(intent: Intent?) {
        val route = intent?.getStringExtra(EXTRA_ROUTE)
        if (route != null && route in Routes.ALL) {
            val profileIds = intent.getLongArrayExtra(EXTRA_PROFILE_IDS)?.toList().orEmpty()
            if (appContainer.appLock.locked.value) {
                // P3: Emergency unlock shows without the PIN; any other route waits behind the PIN screen.
                if (route == Routes.EMERGENCY) {
                    emergencyPass = EmergencyPass(profileIds, SystemClock.elapsedRealtimeNanos())
                    return
                }
                emergencyPass = null
            }
            routeRequest = RouteRequest(route, nextRequestId++, profileIds)
        }
    }

    private fun secureWanted(container: AppContainer) = container.pinStore.isSet.value && !container.secureDisabled.value

    private fun applySecure(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    companion object {
        /** String extra naming a route from [Routes]; also used by the debug `route` command. */
        const val EXTRA_ROUTE = "route"

        /**
         * Long-array extra with the route's profile ids, in profile order: the selected profile for
         * `apps`, `websites` and `profile`, and the candidate profiles for `emergency` (SPEC 13.5).
         */
        const val EXTRA_PROFILE_IDS = "profileIds"

        private const val STATE_PASS = "emergencyPass"
        private const val STATE_PASS_KEY = "emergencyPassKey"

        fun routeIntent(context: Context, route: String, profileIds: List<Long> = emptyList()): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_ROUTE, route)
                .apply { if (profileIds.isNotEmpty()) putExtra(EXTRA_PROFILE_IDS, profileIds.toLongArray()) }
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
