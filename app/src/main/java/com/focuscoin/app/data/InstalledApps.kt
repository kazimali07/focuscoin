package com.focuscoin.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.telecom.TelecomManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppInfo(val packageName: String, val label: String)

/** R12: launchable apps, excluding this app, the default home and dialer, and system UI. */
class InstalledApps(context: Context) {
    private val context = context.applicationContext

    suspend fun load(): List<AppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val excluded = excludedPackages(pm)
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolved = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
        } else {
            pm.queryIntentActivities(launcher, 0)
        }
        resolved
            .filter { it.activityInfo.packageName !in excluded }
            .distinctBy { it.activityInfo.packageName }
            .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    /** Display name for a package, or the package name if it cannot be resolved. */
    fun label(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (_: Exception) {
        packageName
    }

    private fun excludedPackages(pm: PackageManager): Set<String> {
        val excluded = mutableSetOf(context.packageName, "com.android.systemui")
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.let { excluded += it }
        try {
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { excluded += it }
        } catch (_: Exception) {
        }
        return excluded
    }
}

/** App icons as bitmaps for Compose, cached. */
class AppIcons(context: Context) {
    private val pm = context.applicationContext.packageManager
    private val cache = object : LruCache<String, ImageBitmap>(128) {}

    /** Null if the package is not visible or not installed. Safe to call from any thread. */
    fun bitmap(packageName: String, sizePx: Int): ImageBitmap? {
        val key = "$packageName@$sizePx"
        cache.get(key)?.let { return it }
        return try {
            val drawable = pm.getApplicationIcon(packageName)
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            bmp.asImageBitmap().also { cache.put(key, it) }
        } catch (_: Exception) {
            null
        }
    }
}
