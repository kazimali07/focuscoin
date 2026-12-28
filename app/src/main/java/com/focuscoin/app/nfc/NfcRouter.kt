package com.focuscoin.app.nfc

import android.content.Context
import android.nfc.Tag
import com.focuscoin.app.domain.TapHandler
import com.focuscoin.app.domain.TapOutcome
import com.focuscoin.app.ui.tap.TapActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Sends every tag either to the add-coin flow (if it is waiting) or to [TapHandler]. */
class NfcRouter(private val tapHandler: TapHandler, private val holdTag: (Tag) -> Unit = {}) {
    sealed interface Result {
        /** The add-coin flow took the tag. */
        data object ConsumedByScanner : Result
        data class Outcome(val outcome: TapOutcome) : Result
    }

    /** Release with [close] when the add-coin screen leaves composition or pauses. */
    class ScannerHandle internal constructor(private val release: () -> Unit) : AutoCloseable {
        override fun close() = release()
    }

    private var scanner: ((ScannedTag) -> Unit)? = null

    /** The add-coin screen calls this to receive the next tags (main thread). Replaces any earlier scanner. */
    fun registerScanner(listener: (ScannedTag) -> Unit): ScannerHandle {
        scanner = listener
        return ScannerHandle { if (scanner === listener) scanner = null }
    }

    /** Ask the adapter to ignore [tag] for a moment (no-op for null/simulated tags). */
    fun hold(tag: Tag?) {
        if (tag != null) holdTag(tag)
    }

    suspend fun route(tag: ScannedTag): Result = withContext(Dispatchers.Main.immediate) {
        val current = scanner
        if (current != null) {
            current(tag)
            Result.ConsumedByScanner
        } else {
            val outcome = tapHandler.handle(tag.uidHex)
            if (outcome is TapOutcome.Locked || outcome is TapOutcome.Unlocked) hold(tag.tag)
            Result.Outcome(outcome)
        }
    }

    /** [route], then show the outcome with TapActivity (display-only). Used by reader mode and the debug hook. */
    suspend fun dispatch(context: Context, tag: ScannedTag) {
        val result = route(tag)
        if (result is Result.Outcome && result.outcome !is TapOutcome.Ignored) {
            context.startActivity(TapActivity.displayIntent(context, result.outcome))
        }
    }
}
