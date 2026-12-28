package com.focuscoin.app.ui.block

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.focuscoin.app.R
import com.focuscoin.app.domain.Formatters
import com.focuscoin.app.ui.common.rememberProfileText
import com.focuscoin.app.ui.components.AppIconImage
import com.focuscoin.app.ui.components.FullScreen
import com.focuscoin.app.ui.components.PrimaryButton
import com.focuscoin.app.ui.components.TextButton
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcShapes
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

/** What the block screen names: a blocked app (SPEC 6.8) or a blocked website (SPEC 12.6). */
enum class BlockKind { APP, SITE }

/**
 * [name] is the app label, or the domain for [BlockKind.SITE]. [icon] is the app icon, null if
 * unavailable; a site always shows the globe glyph. [elapsedMs] runs from the earliest start among the
 * blocking profiles; null when there is no active session (debug only).
 *
 * SPEC 13.5: [blockingProfiles] are the names of the blocking profiles in profile order; with
 * [multiProfile] the line names them and the hint asks for their coins. "Emergency unlock" shows only
 * when [emergencyOffered] (at least one blocking profile allows it).
 */
data class BlockUiState(
    val name: String,
    val icon: ImageBitmap?,
    val elapsedMs: Long?,
    val kind: BlockKind = BlockKind.APP,
    val blockingProfiles: List<String> = emptyList(),
    val multiProfile: Boolean = false,
    val emergencyOffered: Boolean = true,
)

/** [onPrimary] is "Back to home screen" for an app and "Leave this site" for a site. */
data class BlockCallbacks(val onPrimary: () -> Unit, val onEmergencyUnlock: () -> Unit)

/** Block screen (SPEC 6.8, 12.6, 13.5). */
@Composable
fun BlockScreen(state: BlockUiState, callbacks: BlockCallbacks) {
    FullScreen(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        footer = {
            val primary = if (state.kind == BlockKind.SITE) R.string.block_leave_site else R.string.block_back_home
            PrimaryButton(stringResource(primary), callbacks.onPrimary, Modifier.fillMaxWidth())
            if (state.emergencyOffered) {
                TextButton(stringResource(R.string.action_emergency_unlock), callbacks.onEmergencyUnlock, color = FcColors.danger)
            }
        },
    ) {
        Box(Modifier.padding(bottom = FcSpace.xxl)) {
            if (state.kind == BlockKind.SITE) {
                Box(
                    Modifier
                        .size(FcSize.appIconHero)
                        .clip(FcShapes.pill)
                        .background(FcColors.surfaceRaised),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Language, null, tint = FcColors.textSecondary, modifier = Modifier.size(FcSize.globeHero))
                }
            } else {
                AppIconImage(state.icon, state.name, FcSize.appIconHero)
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = FcSpace.sm, y = FcSpace.sm)
                    .size(FcSize.lockBadge)
                    .border(FcSize.badgeBorder, FcColors.bg, FcShapes.pill)
                    .clip(FcShapes.pill)
                    .background(FcColors.coin),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Lock, null, tint = FcColors.onCoin, modifier = Modifier.size(FcSize.lockBadgeGlyph))
            }
        }
        // "{App name} is locked" / "{domain} is locked": the name truncates, the rest of the sentence always stays visible.
        val suffix = stringResource(R.string.block_title_suffix)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.name,
                Modifier.weight(1f, fill = false),
                style = FcType.titleXL,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(suffix, style = FcType.titleXL, maxLines = 1)
        }
        val timer = Formatters.timer(state.elapsedMs ?: 0L)
        val multi = state.multiProfile && state.blockingProfiles.isNotEmpty()
        Text(
            if (multi) stringResource(R.string.block_session_line_multi, rememberProfileText().profileNames(state.blockingProfiles), timer)
            else stringResource(R.string.block_session_line, timer),
            modifier = Modifier.padding(top = FcSpace.md),
            style = FcType.bodyTabular,
            color = FcColors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Text(
            when {
                !multi -> stringResource(R.string.block_hint)
                state.blockingProfiles.size == 1 -> stringResource(R.string.block_hint_one_profile, state.blockingProfiles.single())
                else -> stringResource(R.string.block_hint_many_profiles)
            },
            modifier = Modifier.padding(top = FcSpace.xs),
            style = FcType.body,
            color = FcColors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}
