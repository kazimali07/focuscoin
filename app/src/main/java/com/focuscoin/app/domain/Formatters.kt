package com.focuscoin.app.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The words [Formatters.blockList], [Formatters.blockCount] and [Formatters.profileNames] join, read
 * from strings.xml by `ui.common.ProfileText` so no user-facing text lives in Kotlin.
 * [both] is "%1$s, %2$s" (apps then websites), [blocked] is "%1$s blocked", [separator] is ", " and
 * [lastPair] is "%1$s and %2$s". SPEC 14.3: [withAdult] is "%1$s, adult sites" and [adultOnly] is
 * "Adult sites".
 */
class ListWords(
    val apps: (Int) -> String,
    val websites: (Int) -> String,
    val both: String,
    val blocked: String,
    val separator: String,
    val lastPair: String,
    val withAdult: String,
    val adultOnly: String,
)

object Formatters {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE

    /** "2h 28m", "45m", "<1m", "0m" for zero (6.10). */
    fun duration(ms: Long): String {
        if (ms <= 0) return "0m"
        if (ms < MINUTE) return "<1m"
        val hours = ms / HOUR
        val minutes = (ms % HOUR) / MINUTE
        return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
    }

    /** HH:MM:SS; hours grow past two digits if needed. */
    fun timer(ms: Long): String {
        val total = (ms.coerceAtLeast(0)) / 1000
        return "%02d:%02d:%02d".format(Locale.ROOT, total / 3600, (total % 3600) / 60, total % 60)
    }

    /** "27 Nov". */
    fun shortDate(epochMs: Long, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern("d MMM", locale).format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /** Clock time following the device 12/24-hour setting. */
    fun clockTime(epochMs: Long, zone: ZoneId, is24Hour: Boolean, locale: Locale = Locale.getDefault()): String {
        val pattern = if (is24Hour) "HH:mm" else "h:mm a"
        return DateTimeFormatter.ofPattern(pattern, locale).format(Instant.ofEpochMilli(epochMs).atZone(zone))
    }

    /**
     * SPEC 13.4 `blockList`: "4 apps", "4 apps, 2 websites", "1 website". A zero count is left out; the
     * result for both zero is the empty string (callers never ask for it). The words come from
     * strings.xml through [ListWords].
     */
    fun blockList(apps: Int, sites: Int, words: ListWords): String {
        val parts = buildList {
            if (apps > 0) add(words.apps(apps))
            if (sites > 0) add(words.websites(sites))
        }
        return when (parts.size) {
            0 -> ""
            1 -> parts[0]
            else -> words.both.format(Locale.ROOT, parts[0], parts[1])
        }
    }

    /**
     * SPEC 14.3 `blockList(apps, sites, adult)`: the v1.2 text followed by ", adult sites" when [adult];
     * "Adult sites" when [adult] with no apps and no websites. "4 apps, 2 websites, adult sites".
     */
    fun blockList(apps: Int, sites: Int, adult: Boolean, words: ListWords): String {
        val base = blockList(apps, sites, words)
        return when {
            !adult -> base
            base.isEmpty() -> words.adultOnly
            else -> words.withAdult.format(Locale.ROOT, base)
        }
    }

    /** SPEC 13.4 `blockCount`: [blockList] followed by " blocked", for example "4 apps, 2 websites blocked". */
    fun blockCount(apps: Int, sites: Int, words: ListWords): String =
        words.blocked.format(Locale.ROOT, blockList(apps, sites, words))

    /** SPEC 14.3 `blockCount` with `adult`: "1 website, adult sites blocked", "Adult sites blocked". */
    fun blockCount(apps: Int, sites: Int, adult: Boolean, words: ListWords): String =
        words.blocked.format(Locale.ROOT, blockList(apps, sites, adult, words))

    /** SPEC 13.4 `profileNames`: "Focus", "Focus and Night", "Focus, Night and Work". Empty for no names. */
    fun profileNames(names: List<String>, words: ListWords): String = when (names.size) {
        0 -> ""
        1 -> names[0]
        else -> words.lastPair.format(Locale.ROOT, names.dropLast(1).joinToString(words.separator), names.last())
    }

    /** "just now", "5m ago", "3h ago", "2d ago". */
    fun relativeAgo(thenMs: Long, nowMs: Long): String {
        val diff = (nowMs - thenMs).coerceAtLeast(0)
        return when {
            diff < MINUTE -> "just now"
            diff < HOUR -> "${diff / MINUTE}m ago"
            diff < 24 * HOUR -> "${diff / HOUR}h ago"
            else -> "${diff / (24 * HOUR)}d ago"
        }
    }
}
