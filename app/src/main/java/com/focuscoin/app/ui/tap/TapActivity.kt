package com.focuscoin.app.ui.tap

import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.focuscoin.app.appContainer
import com.focuscoin.app.domain.SetupProblem
import com.focuscoin.app.domain.TapOutcome
import com.focuscoin.app.nfc.NfcRouter
import com.focuscoin.app.nfc.ScannedTag
import com.focuscoin.app.nfc.TagUid
import com.focuscoin.app.ui.MainActivity
import com.focuscoin.app.ui.navigation.Routes
import com.focuscoin.app.ui.theme.FocusCoinTheme
import com.focuscoin.app.ui.theme.enableFocusCoinEdgeToEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Result screen for taps. A real NFC intent carrying EXTRA_TAG is the only thing here that changes state;
 * a display-only outcome extra (see [displayIntent]) never does.
 */
class TapActivity : ComponentActivity() {
    private var outcome by mutableStateOf<TapOutcome?>(null)
    private var multiProfile by mutableStateOf(false)
    private var closeJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableFocusCoinEdgeToEdge()
        super.onCreate(savedInstanceState)
        // A recreated result screen must not replay the NFC intent that started it.
        if (savedInstanceState != null) {
            finish()
            return
        }
        setContent {
            FocusCoinTheme {
                outcome?.let { current ->
                    TapScreen(
                        state = TapUiState(current, multiProfile),
                        callbacks = TapCallbacks(
                            onAddCoin = { openMain(Routes.ADD_COIN) },
                            // SPEC 13.5: "Choose apps" opens the Apps tab on the profile that has nothing to block.
                            onChooseApps = {
                                val profileId = (current as? TapOutcome.NeedsSetup)?.profileId
                                openMain(Routes.APPS, listOfNotNull(profileId))
                            },
                            onOpenAccessibilitySettings = {
                                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                finish()
                            },
                            onClose = { finish() },
                        ),
                    )
                }
            }
        }
        process(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        process(intent)
    }

    private fun process(intent: Intent) {
        val tag = if (intent.action in NFC_ACTIONS) intent.tagExtra() else null
        val id = tag?.id
        if (tag != null && id != null && id.isNotEmpty()) {
            // Process-lifetime scope: finishing this Activity must not cancel a tap in flight.
            appContainer.scope.launch {
                val result = appContainer.nfcRouter.route(ScannedTag(TagUid.fromBytes(id), tag))
                withContext(Dispatchers.Main.immediate) {
                    if (isDestroyed) return@withContext
                    when (result) {
                        NfcRouter.Result.ConsumedByScanner -> if (outcome == null) finish()
                        is NfcRouter.Result.Outcome -> show(result.outcome)
                    }
                }
            }
            return
        }
        val display = TapOutcomeExtras.read(intent)
        if (display != null) show(display) else if (outcome == null) finish()
    }

    private fun show(next: TapOutcome) {
        if (next is TapOutcome.Ignored) {
            if (outcome == null) finish()
            return
        }
        multiProfile = appContainer.profileRepository.isMultiProfile
        outcome = next
        haptic(next)
        closeJob?.cancel()
        if (next is TapOutcome.Locked || next is TapOutcome.Unlocked) {
            closeJob = lifecycleScope.launch {
                delay(AUTO_CLOSE_MS)
                finish()
            }
        }
    }

    private fun haptic(shown: TapOutcome) {
        val confirm = shown is TapOutcome.Locked || shown is TapOutcome.Unlocked
        val constant = if (Build.VERSION.SDK_INT >= 30) {
            if (confirm) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT
        } else {
            if (confirm) HapticFeedbackConstants.VIRTUAL_KEY else HapticFeedbackConstants.LONG_PRESS
        }
        // The view may not be attached yet; post runs once it is.
        val decor = window.decorView
        decor.post { decor.performHapticFeedback(constant) }
    }

    private fun openMain(route: String, profileIds: List<Long> = emptyList()) {
        startActivity(MainActivity.routeIntent(this, route, profileIds))
        finish()
    }

    @Suppress("DEPRECATION")
    private fun Intent.tagExtra(): Tag? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        else getParcelableExtra(NfcAdapter.EXTRA_TAG)

    companion object {
        const val AUTO_CLOSE_MS = 1600L
        private val NFC_ACTIONS = setOf(
            NfcAdapter.ACTION_NDEF_DISCOVERED,
            NfcAdapter.ACTION_TECH_DISCOVERED,
            NfcAdapter.ACTION_TAG_DISCOVERED,
        )

        /** Display-only: shows [outcome] without touching state. */
        fun displayIntent(context: Context, outcome: TapOutcome): Intent =
            TapOutcomeExtras.write(
                Intent(context, TapActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                outcome,
            )
    }
}

/** Encodes a [TapOutcome] into intent extras for display-only launches. */
internal object TapOutcomeExtras {
    private const val KIND = "outcome_kind"
    private const val VALUE = "outcome_value"
    private const val SITES = "outcome_sites"
    private const val ADULT = "outcome_adult"
    private const val PROFILE_ID = "outcome_profile_id"
    private const val PROFILE_NAME = "outcome_profile_name"

    fun write(intent: Intent, outcome: TapOutcome): Intent = when (outcome) {
        is TapOutcome.Locked -> intent.putExtra(KIND, "locked").putExtra(VALUE, outcome.appCount.toLong())
            .putExtra(SITES, outcome.siteCount).putExtra(ADULT, outcome.adult).putExtra(PROFILE_NAME, outcome.profileName)
        is TapOutcome.Unlocked -> intent.putExtra(KIND, "unlocked").putExtra(VALUE, outcome.durationMs)
            .putExtra(PROFILE_NAME, outcome.profileName)
        is TapOutcome.UnknownCoin -> intent.putExtra(KIND, if (outcome.whileLocked) "unknown_locked" else "unknown_idle")
        is TapOutcome.NeedsSetup -> intent
            .putExtra(KIND, if (outcome.problem == SetupProblem.NOTHING_TO_BLOCK) "nothing_to_block" else "service_off")
            .putExtra(PROFILE_ID, outcome.profileId).putExtra(PROFILE_NAME, outcome.profileName)
        TapOutcome.Ignored -> intent.putExtra(KIND, "ignored")
    }

    fun read(intent: Intent): TapOutcome? {
        val value = intent.getLongExtra(VALUE, 0)
        val name = intent.getStringExtra(PROFILE_NAME).orEmpty()
        val profileId = intent.getLongExtra(PROFILE_ID, 0)
        return when (intent.getStringExtra(KIND)) {
            "locked" -> TapOutcome.Locked(name, value.toInt(), intent.getIntExtra(SITES, 0), intent.getBooleanExtra(ADULT, false))
            "unlocked" -> TapOutcome.Unlocked(name, value)
            "unknown_locked" -> TapOutcome.UnknownCoin(true)
            "unknown_idle" -> TapOutcome.UnknownCoin(false)
            "nothing_to_block" -> TapOutcome.NeedsSetup(SetupProblem.NOTHING_TO_BLOCK, profileId, name)
            "service_off" -> TapOutcome.NeedsSetup(SetupProblem.SERVICE_OFF, profileId, name)
            "ignored" -> TapOutcome.Ignored
            else -> null
        }
    }
}
