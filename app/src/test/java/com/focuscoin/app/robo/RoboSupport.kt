package com.focuscoin.app.robo

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.core.app.ApplicationProvider
import com.focuscoin.app.AppContainer
import com.focuscoin.app.appContainer
import com.focuscoin.app.blocker.BlockerAccessibilityService
import com.focuscoin.app.domain.Profiles
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

/** Shared helpers for Robolectric tests, which run against the real app container and Room database. */
object RoboSupport {
    /** Id of the first profile, "Focus", which a fresh database always has. */
    const val FOCUS = Profiles.FIRST_ID

    val app: Application get() = ApplicationProvider.getApplicationContext()
    val container: AppContainer get() = app.appContainer

    /** Runs the main looper until [condition] holds; fails after [timeoutMs]. */
    fun pumpUntil(timeoutMs: Long = 15_000, what: String = "condition", condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
        if (!condition()) throw AssertionError("Timed out waiting for $what")
    }

    /**
     * Cancels the container's process-lifetime [AppContainer.scope] and waits until every coroutine in it has
     * finished, so none of them can run during the rest of the test. That scope runs on Dispatchers.Default,
     * a real thread pool that Robolectric's looper does not control; among others it holds the R10 collector
     * from [AppContainer.start], which calls `sessionNotification.refresh()` (and so posts or cancels
     * notification 1) at a moment that depends on the machine. Use it only in tests whose subject does not
     * need that background work. Robolectric builds a new application and container for every test, so this
     * never reaches the next test.
     */
    fun stopBackgroundWork() = runBlocking { container.scope.coroutineContext.job.cancelAndJoin() }

    /** Marks our accessibility service as enabled in system settings. */
    fun enableService() {
        val name = ComponentName(app, BlockerAccessibilityService::class.java).flattenToString()
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, name)
        container.refreshServiceStatus()
        container.setServiceConnected(true)
    }

    /** A window as `getWindows()` reports it; [pkg] null means its root node is unavailable. */
    fun window(
        pkg: String?,
        type: Int = AccessibilityWindowInfo.TYPE_APPLICATION,
        pip: Boolean = false,
    ): AccessibilityWindowInfo {
        val window = AccessibilityWindowInfo.obtain()
        shadowOf(window).setType(type)
        shadowOf(window).setPictureInPicture(pip)
        if (pkg != null) shadowOf(window).setRoot(AccessibilityNodeInfo.obtain().apply { packageName = pkg })
        return window
    }

    /** Registers launchable apps with the shadow package manager. */
    fun installLauncherApps(vararg packages: String) {
        val pm = shadowOf(app.packageManager)
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        for (pkg in packages) {
            val info = ApplicationInfo().apply { packageName = pkg; name = pkg; nonLocalizedLabel = pkg }
            pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = info })
            val resolve = ResolveInfo().apply {
                activityInfo = ActivityInfo().apply {
                    packageName = pkg
                    name = "$pkg.Main"
                    applicationInfo = info
                }
                nonLocalizedLabel = pkg
            }
            pm.addResolveInfoForIntent(launcher, resolve)
        }
    }
}
