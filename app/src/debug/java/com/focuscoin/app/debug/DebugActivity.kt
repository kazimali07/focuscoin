package com.focuscoin.app.debug

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.appContainer
import com.focuscoin.app.data.BlockedApp
import com.focuscoin.app.data.BlockedSite
import com.focuscoin.app.data.Coin
import com.focuscoin.app.data.Profile
import com.focuscoin.app.data.Session
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.domain.Profiles
import com.focuscoin.app.domain.Websites
import com.focuscoin.app.nfc.ScannedTag
import com.focuscoin.app.nfc.TagUid
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.navigation.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * QA hooks (debug builds only). No UI: acts, then finishes.
 * adb shell am start -n com.focuscoin.app/.debug.DebugActivity --es cmd <cmd> [extras]
 */
class DebugActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cmd = intent.getStringExtra("cmd")
        lifecycleScope.launch {
            try {
                run(cmd)
            } catch (e: Exception) {
                Log.e(TAG, "cmd $cmd failed", e)
            } finally {
                finish()
            }
        }
    }

    private suspend fun run(cmd: String?) {
        val container = appContainer
        when (cmd) {
            "tap" -> {
                val uid = TagUid.normalize(intent.getStringExtra("uid").orEmpty())
                if (uid == null) Log.w(TAG, "tap needs --es uid <HEX>")
                else container.nfcRouter.dispatch(this, ScannedTag(uid, null))
            }
            "seed" -> seed(container)
            "seed2" -> seed2(container)
            "reset" -> reset(container)
            "route" -> route(container)
            "secure" -> secure(container)
            else -> Log.w(TAG, "unknown cmd $cmd; use tap, seed, seed2, reset, route or secure")
        }
    }

    /**
     * SPEC 13.6: `--es route <route>`, plus `--el profileId <id>` for `profile` (required) and for `apps`
     * and `websites` (optional; without it they open on the first profile).
     */
    private fun route(container: AppContainer) {
        val route = intent.getStringExtra("route")
        if (route == null || route !in Routes.ALL) {
            Log.w(TAG, "route must be one of ${Routes.ALL}")
            return
        }
        val profileId = if (intent.hasExtra(EXTRA_PROFILE_ID)) intent.getLongExtra(EXTRA_PROFILE_ID, 0) else null
        if (profileId == null && route in Routes.NEED_PROFILE) {
            Log.w(TAG, "route $route needs --el $EXTRA_PROFILE_ID <id>")
            return
        }
        if (profileId != null && route !in Routes.NEED_PROFILE && route !in Routes.TAKE_PROFILE) {
            Log.w(TAG, "route $route takes no $EXTRA_PROFILE_ID")
            return
        }
        if (profileId != null && container.profileRepository.find(profileId) == null) {
            Log.w(TAG, "no profile with id $profileId")
            return
        }
        startActivity(MainActivity.routeIntent(this, route, listOfNotNull(profileId)))
    }

    /**
     * SPEC 14.8: `--ez on false` drops FLAG_SECURE from MainActivity until the process ends, so screens can
     * be captured while a PIN is set; `--ez on true` restores it.
     */
    private fun secure(container: AppContainer) {
        if (!intent.hasExtra("on")) {
            Log.w(TAG, "secure needs --ez on <true|false>")
            return
        }
        container.setSecureDisabled(!intent.getBooleanExtra("on", true))
    }

    /** First-launch state: one empty profile "Focus" with the default website list, no app PIN (SPEC 13.6, 14.8). */
    private suspend fun reset(container: AppContainer) {
        container.pinStore.clear()
        withContext(Dispatchers.IO) { container.database.clearAllTables() }
        val now = container.clock.now()
        val db = container.database
        db.profileDao().insert(Profile(id = Profiles.FIRST_ID, name = Profiles.FIRST_NAME, allowEmergency = true, createdAt = now, blockAdult = false))
        Websites.DEFAULT_SITES.forEach { db.blockedSiteDao().insert(BlockedSite(Profiles.FIRST_ID, it, now)) }
        container.prefs.setOnboardingComplete(false)
        container.loadAll()
        container.tapHandler.clearDebounce()
    }

    /** SPEC 9 data, everything in the profile "Focus". */
    private suspend fun seed(container: AppContainer) {
        reset(container)
        val now = container.clock.now()
        val db = container.database
        val focus = Profiles.FIRST_ID

        val desk = db.coinDao().insert(
            Coin(uidHex = "04A1B2C3D4E5F6", name = "Desk coin", createdAt = now - 5 * DAY, launchRecordWritten = true, profileId = focus),
        )
        val bag = db.coinDao().insert(
            Coin(uidHex = "04112233445566", name = "Bag coin", createdAt = now - 3 * DAY, launchRecordWritten = false, profileId = focus),
        )

        val installed = container.installedApps.load().map { it.packageName }
        val preferred = listOf("com.google.android.youtube", "com.android.chrome").filter { it in installed }
        val others = installed.filter { it !in preferred }.take(4)
        (preferred + others).forEachIndexed { i, pkg -> db.blockedAppDao().insert(BlockedApp(focus, pkg, now - (10 - i) * MIN)) }

        // (minutes ago the session started, length in minutes, reason, blocked attempts); none overlap.
        data class Seed(val startAgo: Long, val length: Long, val reason: EndReason, val attempts: Int)
        listOf(
            Seed(240, 60, EndReason.COIN, 2),
            Seed(1500, 150, EndReason.COIN, 5),
            Seed(1900, 45, EndReason.COIN, 0),
            Seed(2900, 200, EndReason.EMERGENCY, 7),
            Seed(4400, 90, EndReason.COIN, 1),
            Seed(5800, 120, EndReason.COIN, 0),
            Seed(7300, 30, EndReason.COIN, 3),
            Seed(8800, 180, EndReason.COIN, 4),
            Seed(10000, 75, EndReason.COIN, 0),
        ).forEach { s ->
            val start = now - s.startAgo * MIN
            db.sessionDao().insert(
                Session(
                    startedAt = start,
                    endedAt = start + s.length * MIN,
                    endReason = s.reason,
                    startCoinId = desk,
                    endCoinId = if (s.reason == EndReason.COIN) bag else null,
                    blockedAttempts = s.attempts,
                    profileId = focus,
                    profileName = Profiles.FIRST_NAME,
                ),
            )
        }
        container.prefs.setOnboardingComplete(true)
        container.loadAll()
    }

    /**
     * SPEC 13.6, 14.8: `seed`, then the profile "Night" (no emergency unlock, adult sites blocked) with its
     * coin and two websites, no apps.
     */
    private suspend fun seed2(container: AppContainer) {
        seed(container)
        val now = container.clock.now()
        val db = container.database
        // SPEC 14.8: Night blocks adult sites; Focus (from seed and reset) keeps the switch off.
        val night = db.profileDao().insert(Profile(name = NIGHT_NAME, allowEmergency = false, createdAt = now - DAY, blockAdult = true))
        db.coinDao().insert(Coin(uidHex = "04AABBCCDDEEFF", name = "Night coin", createdAt = now - DAY, launchRecordWritten = true, profileId = night))
        listOf("example.com", "example.org").forEach { db.blockedSiteDao().insert(BlockedSite(night, it, now - DAY)) }
        container.loadAll()
    }

    private companion object {
        const val TAG = "FocusCoinDebug"
        const val EXTRA_PROFILE_ID = "profileId"
        const val NIGHT_NAME = "Night"
        const val MIN = 60_000L
        const val DAY = 24 * 60 * MIN
    }
}
