package com.focuscoin.app.ui.apps

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.focuscoin.app.R
import com.focuscoin.app.ui.components.AppRow
import com.focuscoin.app.ui.components.FcCard
import com.focuscoin.app.ui.components.FcTextField
import com.focuscoin.app.ui.components.GlobeTile
import com.focuscoin.app.ui.components.IconTile
import com.focuscoin.app.ui.components.SelectChip
import com.focuscoin.app.ui.components.NoticeBanner
import com.focuscoin.app.ui.components.ScreenTitle
import com.focuscoin.app.ui.components.SectionHeader
import com.focuscoin.app.ui.components.TabScreen
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

/**
 * Apps tab (SPEC 6.3, 12.7, 13.5): one profile at a time. Multi-profile shows a chip per profile under
 * the title; then the session notice while the selected profile is LOCKED, the Websites and Profile
 * settings rows, and the app picker for the selected profile.
 */
@Composable
fun AppsScreen(state: AppsUiState, callbacks: AppsCallbacks) {
    TabScreen(scrollable = false) {
        ScreenTitle(stringResource(R.string.apps_title))
        if (state.multiProfile) {
            ProfileChips(state.profiles, state.selectedProfileId, callbacks.onSelectProfile)
            Spacer(Modifier.height(FcSpace.sm))
        }
        if (state.locked) {
            NoticeBanner(stringResource(R.string.apps_locked_notice))
            Spacer(Modifier.height(FcSpace.md))
        }
        val count = state.blockedSiteCount
        CardRow(
            title = stringResource(R.string.apps_websites_row),
            subtitle = when {
                // SPEC 14.4: the second line mentions adult sites when the selected profile blocks them.
                state.blockAdult && count == 0 -> stringResource(R.string.apps_websites_adult_only)
                state.blockAdult -> pluralStringResource(R.plurals.apps_websites_count_adult, count, count)
                count == 0 -> stringResource(R.string.apps_websites_none)
                else -> pluralStringResource(R.plurals.apps_websites_count, count, count)
            },
            onClick = callbacks.onOpenWebsites,
            tile = { GlobeTile() },
        )
        Spacer(Modifier.height(FcSpace.sm))
        CardRow(
            title = stringResource(R.string.apps_profile_settings_row),
            subtitle = state.selectedProfileName,
            onClick = callbacks.onOpenProfileSettings,
            tile = { IconTile(Icons.Rounded.Tune) },
        )
        Spacer(Modifier.height(FcSpace.md))
        AppPicker(state, callbacks, Modifier.weight(1f))
    }
}

/** Horizontally scrolling single-select chips, one per profile (SPEC 13.5). */
@Composable
private fun ProfileChips(profiles: List<ProfileChoice>, selectedId: Long, onSelect: (Long) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(FcSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        profiles.forEach { profile ->
            SelectChip(profile.name, selected = profile.id == selectedId, onSelect = { onSelect(profile.id) })
        }
    }
}

/** Card row with a glyph tile, a title, a second line and a chevron; opens a full-screen route. */
@Composable
private fun CardRow(title: String, subtitle: String, onClick: () -> Unit, tile: @Composable () -> Unit) {
    FcCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpace.lg)) {
            tile()
            Column(Modifier.weight(1f)) {
                Text(title, style = FcType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = FcType.bodySmall,
                    color = FcColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = FcColors.textMuted)
        }
    }
}

/** Search field plus the Blocked and All apps sections. Scrolls itself. */
@Composable
fun AppPicker(state: AppsUiState, callbacks: AppsCallbacks, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        FcTextField(
            value = state.query,
            onValueChange = callbacks.onQueryChange,
            placeholder = stringResource(R.string.apps_search),
            leading = { Icon(Icons.Rounded.Search, null) },
            trailing = if (state.query.isNotEmpty()) {
                {
                    IconButton(onClick = { callbacks.onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.cd_search_clear))
                    }
                }
            } else null,
        )
        Spacer(Modifier.height(FcSpace.sm))
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(FcSize.icon),
                    color = FcColors.coin,
                    trackColor = FcColors.outline,
                    strokeWidth = FcSize.progressSegment / 2,
                )
            }
            state.blocked.isEmpty() && state.others.isEmpty() -> Text(
                stringResource(R.string.apps_no_results),
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = FcSpace.xxl),
                style = FcType.body,
                color = FcColors.textSecondary,
                textAlign = TextAlign.Center,
            )
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = FcSpace.xxl),
                verticalArrangement = Arrangement.spacedBy(FcSpace.xxs),
            ) {
                if (state.blocked.isNotEmpty()) {
                    item(key = "header_blocked") {
                        SectionHeader(stringResource(R.string.apps_section_blocked, state.blocked.size))
                    }
                    items(state.blocked, key = { "b_" + it.entry.packageName }) { row -> PickerRow(row, callbacks) }
                }
                if (state.others.isNotEmpty()) {
                    item(key = "header_all") {
                        SectionHeader(
                            stringResource(R.string.apps_section_all),
                            Modifier.padding(top = if (state.blocked.isEmpty()) FcSpace.zero else FcSpace.md),
                        )
                    }
                    items(state.others, key = { "a_" + it.entry.packageName }) { row -> PickerRow(row, callbacks) }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(row: AppRowState, callbacks: AppsCallbacks) {
    AppRow(
        icon = row.entry.icon,
        name = row.entry.label,
        checked = row.checked,
        enabled = row.enabled,
        onCheckedChange = { callbacks.onToggle(row.entry.packageName, it) },
    )
}
