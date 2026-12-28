package com.focuscoin.app.ui.common

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.focuscoin.app.R
import com.focuscoin.app.domain.Formatters
import java.time.LocalDate
import java.time.ZoneId

/** Clock time following the device 12/24-hour setting. */
@Composable
fun clockText(epochMs: Long): String {
    val is24 = DateFormat.is24HourFormat(LocalContext.current)
    return Formatters.clockTime(epochMs, ZoneId.systemDefault(), is24)
}

fun dateText(epochMs: Long): String = Formatters.shortDate(epochMs, ZoneId.systemDefault())

fun dateText(date: LocalDate): String {
    val zone = ZoneId.systemDefault()
    return Formatters.shortDate(date.atStartOfDay(zone).toInstant().toEpochMilli(), zone)
}

@Composable
fun relativeAgoText(thenMs: Long, nowMs: Long): String {
    val diff = (nowMs - thenMs).coerceAtLeast(0)
    val minute = 60_000L
    val hour = 60 * minute
    val day = 24 * hour
    return when {
        diff < minute -> stringResource(R.string.relative_just_now)
        diff < hour -> stringResource(R.string.relative_minutes, (diff / minute).toInt())
        diff < day -> stringResource(R.string.relative_hours, (diff / hour).toInt())
        else -> stringResource(R.string.relative_days, (diff / day).toInt())
    }
}
