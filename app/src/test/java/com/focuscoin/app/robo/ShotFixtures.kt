package com.focuscoin.app.robo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import com.focuscoin.app.domain.DayTotal
import com.focuscoin.app.ui.apps.AppEntry
import com.focuscoin.app.ui.coins.CoinItem
import com.focuscoin.app.ui.navigation.MainScaffold
import com.focuscoin.app.ui.theme.FocusCoinTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Fixed, realistic data for the screenshot tests. */
object ShotFixtures {
    const val LONG_APP_NAME = "Extremely Long Application Name That Must Truncate Cleanly"
    const val LONG_COIN_NAME = "Extremely Long Coin Name" // 24 characters
    const val LONG_PROFILE_NAME = "Late night wind-down" // 20 characters, the most a profile name allows

    /** Size of the built-in adult list, for the Websites caption (SPEC 14.4). */
    val ADULT_COUNT: Int get() = RoboSupport.app.resources.getInteger(com.focuscoin.app.R.integer.adult_domain_count)

    private val zone: ZoneId = ZoneId.systemDefault()
    val today: LocalDate = LocalDate.of(2026, 11, 28)

    fun at(daysAgo: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(today.minusDays(daysAgo.toLong()), java.time.LocalTime.of(hour, minute))
            .atZone(zone).toInstant().toEpochMilli()

    val now: Long = at(0, 15, 42)

    /** A plain coloured tile with a lighter dot, standing in for an app icon. */
    fun icon(color: Int): ImageBitmap {
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(color)
        canvas.drawCircle(48f, 48f, 22f, Paint().apply { this.color = Color.argb(90, 255, 255, 255) })
        return bmp.asImageBitmap()
    }

    val apps: List<AppEntry> = listOf(
        AppEntry("com.android.chrome", "Chrome", icon(Color.rgb(66, 133, 244))),
        AppEntry("com.facebook.katana", "Facebook", icon(Color.rgb(24, 119, 242))),
        AppEntry("com.instagram.android", "Instagram", icon(Color.rgb(193, 53, 132))),
        AppEntry("com.linkedin.android", "LinkedIn", icon(Color.rgb(10, 102, 194))),
        AppEntry("com.google.android.apps.maps", "Maps", icon(Color.rgb(52, 168, 83))),
        AppEntry("com.reddit.frontpage", "Reddit", icon(Color.rgb(255, 87, 34))),
        AppEntry("com.long.name", LONG_APP_NAME, icon(Color.rgb(120, 90, 200))),
        AppEntry("com.spotify.music", "Spotify", icon(Color.rgb(30, 215, 96))),
        AppEntry("org.telegram.messenger", "Telegram", icon(Color.rgb(34, 158, 217))),
        AppEntry("com.google.android.youtube", "YouTube", icon(Color.rgb(230, 30, 30))),
    )

    val blockedSet = setOf(
        "com.facebook.katana", "com.instagram.android", "com.linkedin.android",
        "com.google.android.youtube", "com.long.name",
    )

    val days: List<DayTotal> = listOf(95, 40, 130, 0, 75, 160, 72).mapIndexed { i, minutes ->
        DayTotal(today.minusDays((6 - i).toLong()), minutes * 60_000L)
    }

    val coins = listOf(
        CoinItem(1, "Desk coin", at(21, 9, 0), at(0, 9, 30), launchRecordWritten = true),
        CoinItem(2, LONG_COIN_NAME, at(14, 18, 20), at(2, 21, 5), launchRecordWritten = false),
        CoinItem(3, "Bag coin", at(1, 8, 15), null, launchRecordWritten = true),
    )
}

/** Renders [content] in the app theme, lets the animations settle, and captures `qa/shots/<name>.png`. */
fun ComposeContentTestRule.shot(name: String, settleMs: Long = 900, content: @Composable () -> Unit) {
    mainClock.autoAdvance = false
    setContent { FocusCoinTheme { content() } }
    mainClock.advanceTimeBy(settleMs)
    Shots.capture(this, name)
}

/** As [shot] but inside the page frame with the bottom bar, as a tab appears in the app. */
fun ComposeContentTestRule.tabShot(name: String, selected: String, content: @Composable () -> Unit) =
    shot(name) {
        MainScaffold(showBottomBar = true, selected = selected, onSelect = {}) { modifier ->
            androidx.compose.foundation.layout.Box(modifier) { content() }
        }
    }
