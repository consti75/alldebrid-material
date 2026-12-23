package de.alldebrid.material.ui.history

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.alldebrid.material.R
import de.alldebrid.material.data.local.FavoriteMagnet
import de.alldebrid.material.data.local.FavoriteMagnetsStore
import de.alldebrid.material.data.model.UserLinkItem
import de.alldebrid.material.data.repository.AuthState
import de.alldebrid.material.ui.components.EmptyStateCard
import de.alldebrid.material.ui.components.ErrorBanner
import de.alldebrid.material.ui.components.GlassBlockCard
import de.alldebrid.material.ui.components.LocalBottomBarSpace
import de.alldebrid.material.ui.components.SignInRequiredCard
import de.alldebrid.material.ui.components.StatusPill
import de.alldebrid.material.util.Formatters
import de.alldebrid.material.util.MediaActions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onNavigateToAccount: () -> Unit,
    onOpenFavoriteMagnet: (FavoriteMagnet) -> Unit,
    modifier: Modifier = Modifier
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val favStore = remember(context) { FavoriteMagnetsStore.get(context) }
    val favoriteMagnets by favStore.favorites.collectAsStateWithLifecycle()

    val filteredFavoriteMagnets = remember(favoriteMagnets, uiState.searchQuery) {
        val q = uiState.searchQuery.trim()
        if (q.isEmpty()) favoriteMagnets
        else favoriteMagnets.filter { it.filename.contains(q, ignoreCase = true) }
    }

    var showPurgeConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(authState) {
        if (authState is AuthState.LoggedIn) {
            viewModel.loadAll()
        }
    }

    LaunchedEffect(uiState.pendingAction) {
        val pending = uiState.pendingAction ?: return@LaunchedEffect
        val url = pending.unlocked.link
        val title = pending.unlocked.filename.ifBlank { pending.unlocked.originalLink }
        if (url.isNotBlank()) {
            when (pending.actionType) {
                HistoryActionType.DOWNLOAD -> {
                    MediaActions.startDownload(context, url, title, settings.downloaderPreference)
                }
                HistoryActionType.STREAM -> {
                    MediaActions.startStream(context, url, title, settings.playerPreference)
                }
                HistoryActionType.COPY -> {
                    MediaActions.copyToClipboard(context, title, url)
                }
            }
        }
        viewModel.consumePendingAction()
    }

    LaunchedEffect(uiState.savedToastName) {
        val name = uiState.savedToastName ?: return@LaunchedEffect
        Toast.makeText(context, context.getString(R.string.link_saved_toast, name), Toast.LENGTH_SHORT).show()
        viewModel.consumeSavedToast()
    }

    if (authState is AuthState.LoggedOut) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            SignInRequiredCard(onGoToAccount = onNavigateToAccount)
        }
        return
    }

    PullToRefreshBox(
        isRefreshing = uiState.isLoading,
        onRefresh = { viewModel.loadAll() },
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (uiState.errorMessage != null) {
                    ErrorBanner(
                        message = uiState.errorMessage!!,
                        onDismiss = viewModel::dismissError
                    )
                }

                val tabs = HistorySubTab.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, tab ->
                        val label = when (tab) {
                            HistorySubTab.SAVED -> stringResource(
                                R.string.history_tab_saved,
                                uiState.savedLinks.size + favoriteMagnets.size
                            )
                            HistorySubTab.HISTORY -> stringResource(
                                R.string.history_tab_recent,
                                uiState.historyLinks.size
                            )
                        }
                        SegmentedButton(
                            selected = uiState.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size)
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }

                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    placeholder = { Text(stringResource(R.string.history_search_placeholder)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (uiState.selectedTab == HistorySubTab.HISTORY && uiState.historyLinks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(onClick = { showPurgeConfirm = true }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.history_purge_button))
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = uiState.selectedTab,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    (slideInHorizontally(tween(220)) { if (forward) it / 8 else -it / 8 } + fadeIn(tween(200)))
                        .togetherWith(
                            slideOutHorizontally(tween(180)) { if (forward) -it / 8 else it / 8 } + fadeOut(tween(150))
                        )
                },
                label = "historySubTab"
            ) { currentTab ->
                val itemsList = uiState.displayedItems
                val bottomPad = 12.dp + LocalBottomBarSpace.current

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = bottomPad
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (currentTab == HistorySubTab.SAVED) {
                        if (filteredFavoriteMagnets.isEmpty() && itemsList.isEmpty() && !uiState.isLoading) {
                            item(key = "empty_saved") {
                                EmptyStateCard(
                                    icon = Icons.Rounded.Star,
                                    title = stringResource(R.string.history_saved_empty_title),
                                    subtitle = stringResource(R.string.history_saved_empty_subtitle)
                                )
                            }
                        } else {
                            if (filteredFavoriteMagnets.isNotEmpty()) {
                                item(key = "fav_magnets_header") {
                                    Text(
                                        text = stringResource(R.string.history_favorite_magnets_header),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                                items(
                                    items = filteredFavoriteMagnets,
                                    key = { "fav_magnet_${it.id}" }
                                ) { fav ->
                                    FavoriteMagnetCard(
                                        favorite = fav,
                                        onOpenFiles = { onOpenFavoriteMagnet(fav) },
                                        onRemove = {
                                            favStore.remove(fav.id)
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.magnets_favorite_removed),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                }
                            }

                            if (itemsList.isNotEmpty()) {
                                if (filteredFavoriteMagnets.isNotEmpty()) {
                                    item(key = "fav_links_header") {
                                        Text(
                                            text = stringResource(R.string.history_favorite_links_header),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(top = 8.dp)
                                        )
                                    }
                                }
                                items(
                                    items = itemsList,
                                    key = { "SAVED_${it.link}_${it.date}" }
                                ) { item ->
                                    UserLinkCard(
                                        item = item,
                                        isSavedTab = true,
                                        isBusy = uiState.busyLink == item.link,
                                        anyBusy = uiState.busyLink != null,
                                        onDownload = { viewModel.unlockAndPerform(item, HistoryActionType.DOWNLOAD) },
                                        onStream = { viewModel.unlockAndPerform(item, HistoryActionType.STREAM) },
                                        onCopy = { viewModel.unlockAndPerform(item, HistoryActionType.COPY) },
                                        onSave = { viewModel.saveFromHistory(item) },
                                        onDelete = { viewModel.deleteSavedLink(item) }
                                    )
                                }
                            }
                        }
                    } else {
                        if (itemsList.isEmpty() && !uiState.isLoading) {
                            item(key = "empty_recent") {
                                EmptyStateCard(
                                    icon = Icons.Rounded.History,
                                    title = stringResource(R.string.history_recent_empty_title),
                                    subtitle = stringResource(R.string.history_recent_empty_subtitle),
                                    actionLabel = stringResource(R.string.history_open_account_settings),
                                    onAction = {
                                        MediaActions.openInBrowser(context, "https://alldebrid.com/account/")
                                    }
                                )
                            }
                        } else {
                            items(
                                items = itemsList,
                                key = { "HISTORY_${it.link}_${it.date}" }
                            ) { item ->
                                UserLinkCard(
                                    item = item,
                                    isSavedTab = false,
                                    isBusy = uiState.busyLink == item.link,
                                    anyBusy = uiState.busyLink != null,
                                    onDownload = { viewModel.unlockAndPerform(item, HistoryActionType.DOWNLOAD) },
                                    onStream = { viewModel.unlockAndPerform(item, HistoryActionType.STREAM) },
                                    onCopy = { viewModel.unlockAndPerform(item, HistoryActionType.COPY) },
                                    onSave = { viewModel.saveFromHistory(item) },
                                    onDelete = { viewModel.deleteSavedLink(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPurgeConfirm) {
        AlertDialog(
            onDismissRequest = { showPurgeConfirm = false },
            title = { Text(stringResource(R.string.history_purge_confirm_title)) },
            text = { Text(stringResource(R.string.history_purge_confirm_message)) },
            confirmButton = {
                Button(onClick = {
                    showPurgeConfirm = false
                    viewModel.purgeHistory()
                }) {
                    Text(stringResource(R.string.history_purge_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPurgeConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun FavoriteMagnetCard(
    favorite: FavoriteMagnet,
    onOpenFiles: () -> Unit,
    onRemove: () -> Unit
) {
    GlassBlockCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenFiles)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = favorite.filename,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = stringResource(R.string.history_favorite_magnet_badge),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (favorite.size > 0L) {
                            Text(
                                text = Formatters.formatBytes(favorite.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = stringResource(R.string.magnets_favorite_remove_cd),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(
                    onClick = onOpenFiles,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.magnets_open_files))
                }
            }
        }
    }
}

@Composable
private fun UserLinkCard(
    item: UserLinkItem,
    isSavedTab: Boolean,
    isBusy: Boolean,
    anyBusy: Boolean,
    onDownload: () -> Unit,
    onStream: () -> Unit,
    onCopy: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    GlassBlockCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.filename.ifBlank { item.link },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.host.isNotBlank()) {
                            StatusPill(
                                text = item.host,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        if (item.size > 0L) {
                            Text(
                                text = Formatters.formatBytes(item.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.date > 0L) {
                            Text(
                                text = Formatters.formatUnixDate(item.date),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onDownload,
                    enabled = !anyBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_download))
                }
                OutlinedButton(
                    onClick = onStream,
                    enabled = !anyBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_stream))
                }
                IconButton(onClick = onCopy, enabled = !anyBusy) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.action_copy), modifier = Modifier.size(18.dp))
                }
                if (isSavedTab) {
                    IconButton(onClick = onDelete, enabled = !anyBusy) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(onClick = onSave, enabled = !anyBusy) {
                        Icon(
                            Icons.Rounded.BookmarkAdd,
                            contentDescription = stringResource(R.string.action_save_link),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
