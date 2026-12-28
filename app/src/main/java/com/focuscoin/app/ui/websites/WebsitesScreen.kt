package com.focuscoin.app.ui.websites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import java.text.NumberFormat
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.focuscoin.app.R
import com.focuscoin.app.ui.components.BackTopBar
import com.focuscoin.app.ui.components.EmptyState
import com.focuscoin.app.ui.components.FcCard
import com.focuscoin.app.ui.components.FcSwitch
import com.focuscoin.app.ui.components.FcTextField
import com.focuscoin.app.ui.components.FullScreen
import com.focuscoin.app.ui.components.GlobeTile
import com.focuscoin.app.ui.components.IconAction
import com.focuscoin.app.ui.components.NoticeBanner
import com.focuscoin.app.ui.components.PrimaryButton
import com.focuscoin.app.ui.components.SectionHeader
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

private val UrlKeyboard = KeyboardOptions(
    capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Uri,
    imeAction = ImeAction.Done,
)

/** Blocked websites (SPEC 12.7), with the "Block adult sites" card (SPEC 14.4). */
@Composable
fun WebsitesScreen(state: WebsitesUiState, callbacks: WebsitesCallbacks) {
    FullScreen(header = { BackTopBar(stringResource(R.string.websites_title), callbacks.onBack, label = state.profileLabel) }) {
        Text(stringResource(R.string.websites_body), style = FcType.body, color = FcColors.textSecondary)
        if (state.locked) {
            Spacer(Modifier.height(FcSpace.lg))
            NoticeBanner(stringResource(R.string.websites_locked_notice))
        }
        Spacer(Modifier.height(FcSpace.lg))
        AdultCard(state, callbacks.onBlockAdultChange)
        Spacer(Modifier.height(FcSpace.xxl))
        FcTextField(
            value = state.input,
            onValueChange = callbacks.onInputChange,
            label = stringResource(R.string.websites_field_label),
            placeholder = stringResource(R.string.websites_field_placeholder),
            supporting = when (val error = state.error) {
                WebsiteInputError.Invalid -> stringResource(R.string.websites_error_invalid)
                is WebsiteInputError.Duplicate -> stringResource(R.string.websites_error_duplicate, error.domain)
                null -> null
            },
            isError = state.error != null,
            onDone = { if (state.canAdd) callbacks.onAdd() },
            keyboardOptions = UrlKeyboard,
        )
        Spacer(Modifier.height(FcSpace.md))
        PrimaryButton(stringResource(R.string.websites_add), callbacks.onAdd, Modifier.fillMaxWidth(), enabled = state.canAdd)
        Spacer(Modifier.height(FcSpace.xxl))
        if (state.sites.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.websites_empty_title),
                body = stringResource(R.string.websites_empty_body),
            )
        } else {
            SectionHeader(stringResource(R.string.websites_section_blocked, state.sites.size))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpace.xxs)) {
                state.sites.forEach { domain -> SiteRow(domain, removeEnabled = !state.locked, onRemove = { callbacks.onRemove(domain) }) }
            }
        }
        Spacer(Modifier.height(FcSpace.lg))
    }
}

/** SPEC 14.4: the "Block adult sites" switch, built like the emergency switch of Profile settings. */
@Composable
private fun AdultCard(state: WebsitesUiState, onChange: (Boolean) -> Unit) {
    val enabled = state.adultSwitchEnabled
    FcCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FcSize.touchTarget)
                .toggleable(value = state.blockAdult, enabled = enabled, role = Role.Switch, onValueChange = onChange),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FcSpace.md),
        ) {
            Text(
                stringResource(R.string.websites_adult_switch),
                Modifier.weight(1f),
                style = FcType.bodyStrong,
                color = if (enabled) FcColors.textPrimary else FcColors.textSecondary,
            )
            FcSwitch(state.blockAdult, null, enabled = enabled)
        }
        Spacer(Modifier.height(FcSpace.xs))
        val count = remember(state.adultCount) { NumberFormat.getIntegerInstance().format(state.adultCount) }
        Text(
            if (enabled) stringResource(R.string.websites_adult_caption, count) else stringResource(R.string.websites_adult_locked),
            style = FcType.bodySmall,
            color = FcColors.textSecondary,
        )
    }
}

@Composable
private fun SiteRow(domain: String, removeEnabled: Boolean, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FcSize.touchTarget + FcSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FcSpace.lg),
    ) {
        GlobeTile()
        Text(
            domain,
            Modifier.weight(1f),
            style = FcType.body,
            color = if (removeEnabled) FcColors.textPrimary else FcColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconAction(Icons.Rounded.Close, stringResource(R.string.websites_remove, domain), onRemove, enabled = removeEnabled)
    }
}
