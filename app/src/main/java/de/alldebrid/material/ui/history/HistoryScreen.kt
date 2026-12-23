package de.alldebrid.material.ui.history

import android.widget.Toast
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.alldebrid.material.R
import de.alldebrid.material.data.model.UserLinkItem
import de.alldebrid.material.data.repository.AuthState
import de.alldebrid.material.ui.components.EmptyStateCard
import de.alldebrid.material.ui.components.ErrorBanner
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
    modifier: Modifier = Modifier
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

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
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 12.dp + LocalBottomBarSpace.current
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.errorMessage != null) {
                item(key = "error") {
                    ErrorBanner(
                        message = uiState.errorMessage!!,
                        onDismiss = viewModel::dismissError
                    )
                }
            }

            item(key = "subtabs_and_search") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val tabs = HistorySubTab.entries
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        tabs.forEachIndexed { index, tab ->
                            val label = when (tab) {
                                HistorySubTab.SAVED -> stringResource(R.string.history_tab_saved, uiState.savedLinks.size)
                                HistorySubTab.HISTORY -> stringResource(R.string.history_tab_recent, uiState.historyLinks.size)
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
            }

            val itemsList = uiState.displayedItems
            if (itemsList.isEmpty() && !uiState.isLoading) {
                item(key = "empty") {
                    if (uiState.selectedTab == HistorySubTab.SAVED) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Bookmarks,
                            title = stringResource(R.string.history_saved_empty_title),
                            subtitle = stringResource(R.string.history_saved_empty_subtitle)
                        )
                    } else {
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
                }
            } else {
                items(items = itemsList, key = { "${uiState.selectedTab}_${it.link}_${it.date}" }) { item ->
                    UserLinkCard(
                        item = item,
                        isSavedTab = uiState.selectedTab == HistorySubTab.SAVED,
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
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
