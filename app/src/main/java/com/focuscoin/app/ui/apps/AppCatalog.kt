package com.focuscoin.app.ui.apps

import androidx.compose.ui.graphics.ImageBitmap
import com.focuscoin.app.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** An installed app as shown in a list. [icon] is null when it cannot be loaded. */
data class AppEntry(val packageName: String, val label: String, val icon: ImageBitmap?)

/** A row of the app picker. */
data class AppRowState(val entry: AppEntry, val checked: Boolean, val enabled: Boolean)

/** A profile as the Apps tab's chips list it. */
data class ProfileChoice(val id: Long, val name: String)

/**
 * State of the app picker, shared by the Apps tab and onboarding step 4. [locked] is the selected
 * profile's state. [blockedSiteCount], [profiles] and the selected profile are shown only by the Apps
 * tab (SPEC 13.5): the chips (multi-profile), the websites row and the profile settings row.
 */
data class AppsUiState(
    val loading: Boolean = true,
    val locked: Boolean = false,
    val query: String = "",
    val blocked: List<AppRowState> = emptyList(),
    val others: List<AppRowState> = emptyList(),
    val blockedSiteCount: Int = 0,
    /** The selected profile's "Block adult sites" switch, for the websites row (SPEC 14.4). */
    val blockAdult: Boolean = false,
    /** Every profile in profile order. */
    val profiles: List<ProfileChoice> = emptyList(),
    val selectedProfileId: Long = 0L,
    val selectedProfileName: String = "",
) {
    val multiProfile: Boolean get() = profiles.size >= 2
}

/** [onOpenWebsites], [onOpenProfileSettings] and [onSelectProfile] are used only by the Apps tab; onboarding has none of them. */
data class AppsCallbacks(
    val onQueryChange: (String) -> Unit,
    val onToggle: (packageName: String, checked: Boolean) -> Unit,
    val onOpenWebsites: () -> Unit = {},
    val onOpenProfileSettings: () -> Unit = {},
    val onSelectProfile: (profileId: Long) -> Unit = {},
)

/** Loads the installed-app list (with icons) once, off the main thread. */
class AppCatalog(private val container: AppContainer, scope: CoroutineScope) {
    private val _entries = MutableStateFlow<List<AppEntry>?>(null)

    /** Null until loaded. Sorted alphabetically. */
    val entries: StateFlow<List<AppEntry>?> = _entries

    init {
        scope.launch(Dispatchers.Default) {
            _entries.value = container.installedApps.load().map {
                AppEntry(it.packageName, it.label, container.appIcons.bitmap(it.packageName, ICON_PX))
            }
        }
    }

    companion object {
        private const val ICON_PX = 128

        /** [checked] is the set of ticked packages. While [locked], ticked apps cannot be unticked. */
        fun buildState(entries: List<AppEntry>?, query: String, checked: Set<String>, locked: Boolean): AppsUiState {
            if (entries == null) return AppsUiState(loading = true, locked = locked, query = query)
            val needle = query.trim()
            val visible = if (needle.isEmpty()) entries else entries.filter { it.label.contains(needle, ignoreCase = true) }
            val (on, off) = visible.partition { it.packageName in checked }
            return AppsUiState(
                loading = false,
                locked = locked,
                query = query,
                blocked = on.map { AppRowState(it, checked = true, enabled = !locked) },
                others = off.map { AppRowState(it, checked = false, enabled = true) },
            )
        }
    }
}
