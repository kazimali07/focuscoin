package com.focuscoin.app.robo

import androidx.compose.ui.test.junit4.createComposeRule
import com.focuscoin.app.nfc.NfcState
import com.focuscoin.app.ui.apps.AppCatalog
import com.focuscoin.app.ui.apps.AppsCallbacks
import com.focuscoin.app.ui.coins.AddCoinCallbacks
import com.focuscoin.app.ui.onboarding.OnboardingCallbacks
import com.focuscoin.app.ui.onboarding.OnboardingScreen
import com.focuscoin.app.ui.onboarding.OnboardingUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = Shots.PIXEL_6)
class OnboardingScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val callbacks = OnboardingCallbacks(
        onNext = {}, onBack = {}, onOpenAccessibility = {}, onToggleHelp = {}, onOpenAppInfo = {},
        onAllowNotifications = {}, onTurnOnNfc = {}, onFinish = {},
        addCoin = AddCoinCallbacks({}, {}, {}, {}, {}),
        apps = AppsCallbacks({}, { _, _ -> }),
    )

    private val blocking = OnboardingUiState(step = 2, serviceOn = false, notificationsGranted = false, nfc = NfcState.OFF)

    @Test fun onboarding_1() = rule.shot("onboarding_1") { OnboardingScreen(OnboardingUiState(step = 1), callbacks) }

    @Test fun onboarding_2() = rule.shot("onboarding_2") { OnboardingScreen(blocking, callbacks) }

    @Test fun onboarding_2_ready() = rule.shot("onboarding_2_ready") {
        OnboardingScreen(
            OnboardingUiState(step = 2, serviceOn = true, notificationsGranted = true, nfc = NfcState.ON),
            callbacks,
        )
    }

    @Test fun onboarding_2_help_open() =
        rule.shot("onboarding_2_help_open") { OnboardingScreen(blocking.copy(helpOpen = true), callbacks) }

    @Test fun onboarding_3() = rule.shot("onboarding_3") { OnboardingScreen(OnboardingUiState(step = 3), callbacks) }

    @Test fun onboarding_4() = rule.shot("onboarding_4") {
        OnboardingScreen(
            OnboardingUiState(
                step = 4,
                apps = AppCatalog.buildState(ShotFixtures.apps, "", ShotFixtures.blockedSet, locked = false),
            ),
            callbacks,
        )
    }
}
