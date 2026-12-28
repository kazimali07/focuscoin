package com.focuscoin.app.data

import android.content.Context
import android.util.Log
import com.focuscoin.app.domain.AdultSiteMatcher
import java.io.FileNotFoundException
import java.io.InputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The built-in adult list (SPEC 14.2), read from the APK's assets off the main thread. [matcher] is null
 * until [ensureLoaded] has been called and the read has finished. The container calls [ensureLoaded] at
 * process start when any profile has `blockAdult` on and whenever a switch is turned on; loading happens
 * once per process. Nothing read is logged.
 *
 * [open] returns the stream of a named asset, or null when it does not exist. Debug builds ship one more
 * asset, [DEBUG_ASSET], holding the test domain `focuscoin-adult-test.example`.
 */
class AdultSiteList(
    private val scope: CoroutineScope,
    private val open: (String) -> InputStream?,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    constructor(context: Context, scope: CoroutineScope) : this(scope, assetOpener(context))

    private val started = AtomicBoolean(false)
    private val _matcher = MutableStateFlow<AdultSiteMatcher?>(null)

    val matcher: StateFlow<AdultSiteMatcher?> = _matcher

    /** Starts reading the list unless it has already been started. Safe from any thread. */
    fun ensureLoaded() {
        if (!started.compareAndSet(false, true)) return
        scope.launch(io) {
            try {
                _matcher.value = read()
            } catch (e: Exception) {
                Log.w(TAG, "adult list could not be read: ${e.javaClass.simpleName}")
                started.set(false)
            }
        }
    }

    private fun read(): AdultSiteMatcher {
        val streams = ASSETS.mapNotNull(open)
        try {
            val lines = streams.asSequence().flatMap { it.bufferedReader(Charsets.US_ASCII).lineSequence() }
            return AdultSiteMatcher.from(lines)
        } finally {
            streams.forEach { runCatching { it.close() } }
        }
    }

    companion object {
        private const val TAG = "AdultSiteList"

        /** The list shipped in every build (SPEC 14.2). */
        const val ASSET = "adult_domains.txt"

        /** Debug builds only: the test domain, so device checks never open a real adult site. */
        const val DEBUG_ASSET = "adult_domains_debug.txt"

        private val ASSETS = listOf(ASSET, DEBUG_ASSET)

        fun assetOpener(context: Context): (String) -> InputStream? {
            val assets = context.applicationContext.assets
            return { name ->
                try {
                    assets.open(name)
                } catch (e: FileNotFoundException) {
                    null
                }
            }
        }
    }
}
