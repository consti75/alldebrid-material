package de.alldebrid.material.ui.magnets

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.alldebrid.material.R
import de.alldebrid.material.data.model.FlattenedMagnetFile
import de.alldebrid.material.data.model.MagnetFileNode
import de.alldebrid.material.data.model.MagnetStatus
import de.alldebrid.material.data.repository.AuthState
import de.alldebrid.material.ui.components.EmptyStateCard
import de.alldebrid.material.ui.components.ErrorBanner
import de.alldebrid.material.ui.components.SignInRequiredCard
import de.alldebrid.material.ui.components.StatusPill
import de.alldebrid.material.util.Formatters
import de.alldebrid.material.util.MediaActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MagnetsScreen(
    viewModel: MagnetsViewModel,
    onNavigateToAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var magnetToDelete by remember { mutableStateOf<MagnetStatus?>(null) }

    val torrentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val filePayload = readTorrentUri(context, uri)
                if (filePayload != null) {
                    viewModel.uploadTorrentFile(filePayload.first, filePayload.second)
                } else {
                    Toast.makeText(context, context.getString(R.string.magnets_torrent_read_error), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(authState) {
        if (authState is AuthState.LoggedIn) {
            viewModel.loadMagnets()
        }
    }

    LaunchedEffect(uiState.pendingFileAction) {
        val pending = uiState.pendingFileAction ?: return@LaunchedEffect
        val url = pending.unlocked.link
        val title = pending.unlocked.filename.ifBlank { pending.unlocked.originalLink }
        if (url.isNotBlank()) {
            when (pending.actionType) {
                MagnetFileActionType.DOWNLOAD -> {
                    MediaActions.startDownload(context, url, title, settings.downloaderPreference)
                }
                MagnetFileActionType.STREAM -> {
                    MediaActions.startStream(context, url, title, settings.playerPreference)
                }
                MagnetFileActionType.COPY -> {
                    MediaActions.copyToClipboard(context, title, url)
                }
            }
        }
        viewModel.consumePendingFileAction()
    }

    LaunchedEffect(uiState.infoMessage) {
        val msg = uiState.infoMessage ?: return@LaunchedEffect
        Toast.makeText(context, context.getString(R.string.link_saved_toast, msg), Toast.LENGTH_SHORT).show()
        viewModel.consumeInfoMessage()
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
        onRefresh = { viewModel.loadMagnets() },
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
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

            item(key = "actions_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.openAddDialog() },
                        enabled = !uiState.isUploading,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (uiState.isUploading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.magnets_add_magnet), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            torrentPickerLauncher.launch(arrayOf("application/x-bittorrent", "application/octet-stream", "*/*"))
                        },
                        enabled = !uiState.isUploading,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.magnets_upload_torrent), maxLines = 1)
                    }
                }
            }

            item(key = "search_and_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::updateSearchQuery,
                        placeholder = { Text(stringResource(R.string.magnets_search_placeholder)) },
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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MagnetFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                MagnetFilter.ALL -> uiState.magnets.size
                                MagnetFilter.ACTIVE -> uiState.magnets.count { it.isProcessing }
                                MagnetFilter.READY -> uiState.magnets.count { it.isReady }
                                MagnetFilter.ERROR -> uiState.magnets.count { it.isError }
                            }
                            val label = when (filter) {
                                MagnetFilter.ALL -> stringResource(R.string.filter_all)
                                MagnetFilter.ACTIVE -> stringResource(R.string.magnets_filter_active)
                                MagnetFilter.READY -> stringResource(R.string.magnets_filter_ready)
                                MagnetFilter.ERROR -> stringResource(R.string.magnets_filter_error)
                            }
                            FilterChip(
                                selected = uiState.filter == filter,
                                onClick = { viewModel.setFilter(filter) },
                                label = { Text("$label ($count)") }
                            )
                        }
                    }
                }
            }

            val itemsList = uiState.filteredMagnets
            if (itemsList.isEmpty() && !uiState.isLoading) {
                item(key = "empty") {
                    EmptyStateCard(
                        icon = Icons.Rounded.CloudDownload,
                        title = stringResource(R.string.magnets_empty_title),
                        subtitle = stringResource(R.string.magnets_empty_subtitle)
                    )
                }
            } else {
                items(items = itemsList, key = { it.id }) { magnet ->
                    MagnetStatusCard(
                        magnet = magnet,
                        onOpenFiles = { viewModel.openMagnetFiles(magnet) },
                        onRestart = { viewModel.restartMagnet(magnet.id) },
                        onDelete = { magnetToDelete = magnet }
                    )
                }
            }
        }
    }

    if (uiState.showAddDialog) {
        AlertDialog(
            onDismissRequest = viewModel::closeAddDialog,
            title = { Text(stringResource(R.string.magnets_add_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = uiState.addMagnetInput,
                        onValueChange = viewModel::updateAddMagnetInput,
                        label = { Text(stringResource(R.string.magnets_add_input_label)) },
                        placeholder = { Text("magnet:?xt=urn:btih:…") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                if (!clip.isNullOrBlank()) {
                                    viewModel.updateAddMagnetInput(clip)
                                }
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = stringResource(R.string.action_paste))
                            }
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::uploadMagnetsFromInput,
                    enabled = uiState.addMagnetInput.isNotBlank()
                ) {
                    Text(stringResource(R.string.magnets_add_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::closeAddDialog) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (magnetToDelete != null) {
        val target = magnetToDelete!!
        AlertDialog(
            onDismissRequest = { magnetToDelete = null },
            title = { Text(stringResource(R.string.magnets_delete_confirm_title)) },
            text = { Text(target.filename.ifBlank { "#${target.id}" }) },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteMagnet(target.id)
                    magnetToDelete = null
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { magnetToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (uiState.selectedMagnetForFiles != null) {
        MagnetFilesBottomSheet(
            magnet = uiState.selectedMagnetForFiles!!,
            nodes = uiState.selectedMagnetFiles,
            isLoading = uiState.isLoadingFiles,
            unlockingLink = uiState.unlockingFileLink,
            onDownload = { viewModel.unlockAndPerformFileAction(it, MagnetFileActionType.DOWNLOAD) },
            onStream = { viewModel.unlockAndPerformFileAction(it, MagnetFileActionType.STREAM) },
            onCopy = { viewModel.unlockAndPerformFileAction(it, MagnetFileActionType.COPY) },
            onSave = { viewModel.saveMagnetFileLink(it) },
            onDismiss = viewModel::closeMagnetFiles
        )
    }
}

@Composable
private fun MagnetStatusCard(
    magnet: MagnetStatus,
    onOpenFiles: () -> Unit,
    onRestart: () -> Unit,
    onDelete: () -> Unit
) {
    val (pillBg, pillFg) = when {
        magnet.isReady -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        magnet.isProcessing -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = magnet.isReady, onClick = onOpenFiles),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = magnet.filename.ifBlank { "#${magnet.id}" },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = magnet.status.ifBlank { "#${magnet.statusCode}" },
                            containerColor = pillBg,
                            contentColor = pillFg
                        )
                        if (magnet.size > 0L) {
                            Text(
                                text = Formatters.formatBytes(magnet.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (magnet.isProcessing) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (magnet.size > 0L) {
                        LinearProgressIndicator(
                            progress = { magnet.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${(magnet.progress * 100).toInt()}% • ${Formatters.formatSpeed(magnet.downloadSpeed)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.magnets_seeders, magnet.seeders),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val dateTs = if (magnet.completionDate > 0L) magnet.completionDate else magnet.uploadDate
                Text(
                    text = Formatters.formatUnixDate(dateTs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (magnet.isReady) {
                        FilledTonalButton(
                            onClick = onOpenFiles,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.magnets_open_files))
                        }
                    }
                    if (magnet.isError) {
                        OutlinedButton(
                            onClick = onRestart,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.magnets_restart))
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MagnetFilesBottomSheet(
    magnet: MagnetStatus,
    nodes: List<MagnetFileNode>,
    isLoading: Boolean,
    unlockingLink: String?,
    onDownload: (FlattenedMagnetFile) -> Unit,
    onStream: (FlattenedMagnetFile) -> Unit,
    onCopy: (FlattenedMagnetFile) -> Unit,
    onSave: (FlattenedMagnetFile) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val flattenedFiles = remember(nodes) { nodes.flatMap { it.flattenFiles() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = magnet.filename.ifBlank { "#${magnet.id}" },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(
                    R.string.magnets_files_summary,
                    flattenedFiles.size,
                    Formatters.formatBytes(magnet.size)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (flattenedFiles.isEmpty()) {
                Text(
                    text = stringResource(R.string.magnets_no_files),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(items = flattenedFiles, key = { "${it.link}_${it.path}" }) { file ->
                        val isBusy = unlockingLink == file.link
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (file.path.contains(" / ")) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val parentDir = file.path.substringBeforeLast(" / ", "")
                                        val subtitle = buildString {
                                            if (file.size > 0L) append(Formatters.formatBytes(file.size))
                                            if (parentDir.isNotBlank()) {
                                                if (isNotEmpty()) append(" • ")
                                                append(parentDir)
                                            }
                                        }
                                        if (subtitle.isNotBlank()) {
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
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
                                        onClick = { onDownload(file) },
                                        enabled = unlockingLink == null,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.action_download))
                                    }
                                    OutlinedButton(
                                        onClick = { onStream(file) },
                                        enabled = unlockingLink == null,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.action_stream))
                                    }
                                    IconButton(
                                        onClick = { onCopy(file) },
                                        enabled = unlockingLink == null
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.action_copy), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { onSave(file) },
                                        enabled = unlockingLink == null
                                    ) {
                                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = stringResource(R.string.action_save_link), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

private suspend fun readTorrentUri(context: Context, uri: Uri): Pair<String, ByteArray>? =
    withContext(Dispatchers.IO) {
        runCatching {
            var name = "upload.torrent"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = cursor.getString(idx) ?: name
                }
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@runCatching null
            name to bytes
        }.getOrNull()
    }
