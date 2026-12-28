package com.focuscoin.app.ui.coins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.focuscoin.app.R
import com.focuscoin.app.ui.common.dateText
import com.focuscoin.app.ui.common.relativeAgoText
import com.focuscoin.app.ui.components.CoinRing
import com.focuscoin.app.ui.components.CoinRow
import com.focuscoin.app.ui.components.EmptyState
import com.focuscoin.app.ui.components.FcSelectAllTextField
import com.focuscoin.app.ui.components.NoticeBanner
import com.focuscoin.app.ui.components.PrimaryButton
import com.focuscoin.app.ui.components.ScreenTitle
import com.focuscoin.app.ui.components.SectionHeader
import com.focuscoin.app.ui.components.TabScreen
import com.focuscoin.app.ui.components.TextButton
import com.focuscoin.app.ui.theme.FcColors
import com.focuscoin.app.ui.theme.FcShapes
import com.focuscoin.app.ui.theme.FcSize
import com.focuscoin.app.ui.theme.FcSpace
import com.focuscoin.app.ui.theme.FcType

private const val NO_COIN = -1L

@Composable
fun CoinsScreen(state: CoinsUiState, callbacks: CoinsCallbacks) {
    var renameId by rememberSaveable { mutableLongStateOf(NO_COIN) }
    var deleteId by rememberSaveable { mutableLongStateOf(NO_COIN) }

    TabScreen {
        ScreenTitle(stringResource(R.string.coins_title))
        Column(verticalArrangement = Arrangement.spacedBy(FcSpace.md)) {
            if (state.anyLocked) NoticeBanner(stringResource(R.string.coins_locked_notice))
            if (state.coins.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.coins_empty_title),
                    body = stringResource(R.string.coins_empty_body),
                    visual = { CoinRing(locked = false, size = FcSize.ringSmall) },
                    action = {
                        Spacer(Modifier.height(FcSpace.xs))
                        PrimaryButton(stringResource(R.string.coins_empty_action), callbacks.onAddCoin)
                    },
                )
            } else {
                state.sections.forEach { section ->
                    if (state.multiProfile) SectionHeader(section.profileName, Modifier.padding(top = FcSpace.xs))
                    section.coins.forEach { coin ->
                        CoinRow(
                            name = coin.name,
                            meta = if (coin.lastUsedAt != null) {
                                stringResource(R.string.coin_meta, dateText(coin.createdAt), relativeAgoText(coin.lastUsedAt, state.nowMs))
                            } else {
                                stringResource(R.string.coin_meta_never, dateText(coin.createdAt))
                            },
                            caption = stringResource(
                                if (coin.launchRecordWritten) R.string.coin_caption_any_screen else R.string.coin_caption_app_open,
                            ),
                            deleteEnabled = coin.deleteEnabled,
                            onRename = { renameId = coin.id },
                            onDelete = { deleteId = coin.id },
                        )
                    }
                }
                Spacer(Modifier.height(FcSpace.xs))
                // Always enabled: a coin can always go to a new profile (SPEC 13.5).
                PrimaryButton(stringResource(R.string.action_add_coin), callbacks.onAddCoin, Modifier.fillMaxWidth())
                Spacer(Modifier.height(FcSpace.xs))
            }
        }
    }

    state.coins.firstOrNull { it.id == renameId }?.let { coin ->
        RenameDialog(
            initial = coin.name,
            onConfirm = { callbacks.onRename(coin.id, it); renameId = NO_COIN },
            onDismiss = { renameId = NO_COIN },
        )
    }
    state.coins.firstOrNull { it.id == deleteId && it.deleteEnabled }?.let { coin ->
        DeleteDialog(
            name = coin.name,
            onConfirm = { callbacks.onDelete(coin.id); deleteId = NO_COIN },
            onDismiss = { deleteId = NO_COIN },
        )
    }
}

@Composable
private fun RenameDialog(initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FcColors.surface,
        shape = FcShapes.card,
        title = { Text(stringResource(R.string.coin_rename_title), style = FcType.title) },
        text = {
            FcSelectAllTextField(
                value = text,
                onValueChange = { text = it.take(CoinName.MAX_LENGTH) },
                label = stringResource(R.string.coin_rename_label),
                onDone = { if (CoinName.isValid(text)) onConfirm(text) },
            )
        },
        confirmButton = {
            TextButton(stringResource(R.string.action_save), { onConfirm(text) }, enabled = CoinName.isValid(text), color = FcColors.coin)
        },
        dismissButton = { TextButton(stringResource(R.string.action_cancel), onDismiss) },
    )
}

@Composable
private fun DeleteDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FcColors.surface,
        shape = FcShapes.card,
        title = {
            Text(stringResource(R.string.coin_delete_title, name), style = FcType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        text = { Text(stringResource(R.string.coin_delete_body), style = FcType.body, color = FcColors.textSecondary) },
        confirmButton = { TextButton(stringResource(R.string.coin_delete), onConfirm, color = FcColors.danger) },
        dismissButton = { TextButton(stringResource(R.string.action_cancel), onDismiss) },
    )
}
