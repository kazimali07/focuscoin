package com.focuscoin.app.blocker

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.focuscoin.app.R
import com.focuscoin.app.appContainer
import com.focuscoin.app.ui.block.BlockCallbacks
import com.focuscoin.app.ui.block.BlockKind
import com.focuscoin.app.ui.block.BlockScreen
import com.focuscoin.app.ui.block.BlockUiState
import com.focuscoin.app.ui.common.rememberNowMillis
import com.focuscoin.app.ui.theme.FocusCoinTheme

/**
 * The block screen as a `TYPE_ACCESSIBILITY_OVERLAY` window (SPEC 5, 6.8, 12.6), covering either a
 * blocked app or a blocked website. [context] must be the accessibility service, whose window manager
 * carries the token that overlay windows need.
 *
 * The primary button and the Back key run [onBackToHome] for an app target and [onLeaveSite] for a
 * site target; the target is the one shown when the button or key was pressed.
 *
 * Every [show] from hidden builds a fresh view tree with its own lifecycle, saved-state and
 * view-model owners (RESUMED while attached); [hide] removes the window, disposes the composition and
 * destroys the owners, so nothing (recomposer, composition, observers) outlives a hidden overlay.
 * Main thread only. Adding or removing the window never throws out of this class.
 */
class BlockOverlay(
    private val context: Context,
    private val onBackToHome: () -> Unit,
    private val onLeaveSite: (CoverTarget.Site) -> Unit,
    private val onEmergencyUnlock: (candidates: List<Long>) -> Unit,
) {
    private class Shown(val root: OverlayRootView, val compose: ComposeView, val owner: OverlayOwner)

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    /**
     * The cover on screen. Besides the target it carries what SPEC 13.5's block screen needs: the
     * blocking profiles' names ([Cover.profileNames]), the earliest start ([Cover.startedAt]), whether
     * emergency unlock is offered ([Cover.emergencyOffered]) and its candidates ([Cover.emergencyCandidates]).
     */
    private val coverState = mutableStateOf<Cover?>(null)
    private var shown: Shown? = null

    // Actions run after the current input event so the window is never removed while it dispatches.
    private val callbacks = BlockCallbacks(
        onPrimary = {
            when (val target = coverState.value?.target) {
                is CoverTarget.Site -> handler.post { onLeaveSite(target) }
                is CoverTarget.App, null -> handler.post(onBackToHome)
            }
        },
        onEmergencyUnlock = {
            val candidates = coverState.value?.emergencyCandidates.orEmpty()
            handler.post { onEmergencyUnlock(candidates) }
        },
    )

    val isShown: Boolean get() = shown != null

    /** The cover currently shown, or null when hidden. */
    val shownCover: Cover? get() = if (shown != null) coverState.value else null

    /** The target currently covered, or null when hidden. */
    val shownTarget: CoverTarget? get() = shownCover?.target

    /** Shows the overlay for [cover], or just updates it if already shown. Returns whether it is shown. */
    fun show(cover: Cover): Boolean {
        coverState.value = cover
        if (shown != null) return true

        val owner = OverlayOwner()
        val compose = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { OverlayContent() }
        }
        val root = OverlayRootView(context, callbacks.onPrimary).apply {
            setBackgroundColor(ContextCompat.getColor(context, R.color.bg))
            addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            if (Build.VERSION.SDK_INT < 30) {
                // Pre-R: ask for bar and cutout insets on a window laid out behind the bars.
                @Suppress("DEPRECATION")
                systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            }
        }
        try {
            windowManager.addView(root, layoutParams())
        } catch (e: RuntimeException) {
            // BadTokenException (service not connected or token revoked), InvalidDisplayException, already added.
            Log.w(TAG, "could not add block overlay", e)
            compose.disposeComposition()
            owner.destroy()
            return false
        }
        owner.resume()
        shown = Shown(root, compose, owner)
        return true
    }

    fun hide() {
        val current = shown ?: return
        shown = null
        try {
            // Immediate, so the tree is detached (composition disposed) before the owners are destroyed.
            windowManager.removeViewImmediate(current.root)
        } catch (e: RuntimeException) {
            // IllegalArgumentException when the window was already gone (for example the token was revoked).
            Log.w(TAG, "could not remove block overlay", e)
        }
        current.compose.disposeComposition()
        current.owner.destroy()
    }

    /** Hides the overlay and drops button actions not yet run. Call when the service disconnects. */
    fun release() {
        hide()
        handler.removeCallbacksAndMessages(null)
    }

    @Composable
    private fun OverlayContent() {
        val container = remember { context.appContainer }
        val cover = coverState.value ?: return
        val target = cover.target
        val now by rememberNowMillis(container.clock)
        val profiles by container.profileRepository.profiles.collectAsState()
        val subject = remember(target) {
            when (target) {
                is CoverTarget.App -> Subject(
                    container.installedApps.label(target.packageName),
                    container.appIcons.bitmap(target.packageName, ICON_PX),
                    BlockKind.APP,
                )
                is CoverTarget.Site -> Subject(target.domain, null, BlockKind.SITE)
            }
        }
        val fallbackInsets = rememberWindowMetricsInsets()
        FocusCoinTheme {
            // safeDrawing comes from the window's own insets. The union with the display's bar and cutout
            // sizes keeps the content clear of them even if an overlay window is dispatched no insets.
            Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.union(fallbackInsets))) {
                BlockScreen(
                    state = BlockUiState(
                        name = subject.name,
                        icon = subject.icon,
                        elapsedMs = now - cover.startedAt,
                        kind = subject.kind,
                        blockingProfiles = cover.profileNames,
                        multiProfile = profiles.size >= 2,
                        emergencyOffered = cover.emergencyOffered,
                    ),
                    callbacks = callbacks,
                )
            }
        }
    }

    private class Subject(val name: String, val icon: ImageBitmap?, val kind: BlockKind)

    /** System bar and cutout sizes for the current rotation, as a full-screen app window would get them. */
    @Composable
    private fun rememberWindowMetricsInsets(): WindowInsets {
        val configuration = LocalConfiguration.current
        return remember(configuration.orientation, configuration.screenWidthDp, configuration.screenHeightDp) {
            if (Build.VERSION.SDK_INT >= 30) {
                val insets = windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                    android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout(),
                )
                WindowInsets(insets.left, insets.top, insets.right, insets.bottom)
            } else {
                WindowInsets(0, 0, 0, 0)
            }
        }
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        // Focusable (no FLAG_NOT_FOCUSABLE) so it gets the Back key; touch modal over the whole display.
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.OPAQUE,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        title = WINDOW_TITLE
        if (Build.VERSION.SDK_INT >= 30) {
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    /** Root of the overlay window: swallows every touch the content does not use, maps Back to [onBack]. */
    private class OverlayRootView(context: Context, private val onBack: () -> Unit) : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) onBack()
                return true
            }
            return super.dispatchKeyEvent(event)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean = true
    }

    /** Owners Compose needs outside an Activity. One instance per shown overlay; never reused. */
    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
        override val viewModelStore = ViewModelStore()

        init {
            savedState.performRestore(null)
            registry.currentState = Lifecycle.State.CREATED
        }

        fun resume() {
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            registry.currentState = Lifecycle.State.DESTROYED
            viewModelStore.clear()
        }
    }

    companion object {
        const val WINDOW_TITLE = "FocusCoin block screen"
        private const val TAG = "BlockOverlay"
        private const val ICON_PX = 192
    }
}
