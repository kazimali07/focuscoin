package com.focuscoin.app.ui.common

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.focuscoin.app.R
import com.focuscoin.app.domain.Formatters
import com.focuscoin.app.domain.ListWords

/**
 * SPEC 13.4 formatters with their words from strings.xml: `blockList(apps, sites)` gives "4 apps",
 * "4 apps, 2 websites" or "1 website"; `blockCount` adds " blocked"; `profileNames` gives "Focus",
 * "Focus and Night", "Focus, Night and Work". Used by the notification and by screens.
 */
class ProfileText(context: Context) {
    private val res = context.applicationContext.resources

    val words = ListWords(
        apps = { n -> res.getQuantityString(R.plurals.count_apps, n, n) },
        websites = { n -> res.getQuantityString(R.plurals.count_websites, n, n) },
        both = res.getString(R.string.block_list_both),
        blocked = res.getString(R.string.block_count),
        separator = res.getString(R.string.names_separator),
        lastPair = res.getString(R.string.names_last_pair),
        withAdult = res.getString(R.string.block_list_with_adult),
        adultOnly = res.getString(R.string.block_list_adult_only),
    )

    /** SPEC 14.3: with [adult], ", adult sites" is added ("Adult sites" alone with nothing else). */
    fun blockList(apps: Int, sites: Int, adult: Boolean = false): String = Formatters.blockList(apps, sites, adult, words)

    fun blockCount(apps: Int, sites: Int, adult: Boolean = false): String = Formatters.blockCount(apps, sites, adult, words)

    fun profileNames(names: List<String>): String = Formatters.profileNames(names, words)
}

/** [ProfileText] for the current composition's context. */
@Composable
fun rememberProfileText(): ProfileText {
    val context = LocalContext.current
    return remember(context) { ProfileText(context) }
}
