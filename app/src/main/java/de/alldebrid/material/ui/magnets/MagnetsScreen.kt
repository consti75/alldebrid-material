package de.alldebrid.material.ui.magnets

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.alldebrid.material.R
import de.alldebrid.material.data.local.FavoriteMagnetsStore
import de.alldebrid.material.data.local.PlaybackProgressStore
import de.alldebrid.material.data.model.FlattenedMagnetFile
import de.alldebrid.material.data.model.MagnetFileNode
import de.alldebrid.material.data.model.MagnetStatus
import de.alldebrid.material.data.repository.AuthState
import de.alldebrid.material.ui.components.EmptyStateCard
import de.alldebrid.material.ui.components.ErrorBanner
import de.alldebrid.material.ui.components.GlassBlockCard
import de.alldebrid.material.ui.components.LocalBottomBarSpace
import de.alldebrid.material.ui.components.SignInRequiredCard
import de.alldebrid.material.ui.components.StatusPill
import de.alldebrid.material.util.Formatters
import de.alldebrid.material.util.MagnetTreeOrganizer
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
    val favStore = remember(context) { FavoriteMagnetsStore.get(context) }
    val favoriteMagnets by favStore.favorites.collectAsStateWithLifecycle()
    val favoriteIds = remember(favoriteMagnets) { favoriteMagnets.map { it.id }.toSet() }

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
                    val isFav = magnet.id in favoriteIds
                    MagnetStatusCard(
                        magnet = magnet,
                        isFavorite = isFav,
                        onToggleFavorite = {
                            val nowFav = favStore.toggle(magnet)
                            val msgRes = if (nowFav) R.string.magnets_favorite_added else R.string.magnets_favorite_removed
                            Toast.makeText(context, context.getString(msgRes), Toast.LENGTH_SHORT).show()
                        },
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
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenFiles: () -> Unit,
    onRestart: () -> Unit,
    onDelete: () -> Unit
) {
    val (pillBg, pillFg) = when {
        magnet.isReady -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        magnet.isProcessing -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }

    GlassBlockCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = magnet.isReady, onClick = onOpenFiles)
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
                if (magnet.isReady) {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = stringResource(
                                if (isFavorite) R.string.magnets_favorite_remove_cd else R.string.magnets_favorite_add_cd
                            ),
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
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

    // Expand slash paths, unwrap redundant single wrapper folders, and auto-group flat series into Seasons
    val rootNodes = remember(nodes) {
        MagnetTreeOrganizer.organize(nodes)
    }
    val totalFilesCount = remember(nodes) { nodes.sumOf { it.totalFilesCount() } }
    val allFlattenedFiles = remember(nodes) {
        nodes.flatMap { it.flattenFiles() }
            .sortedWith { a, b -> Formatters.naturalOrderComparator.compare(a.path, b.path) }
    }

    var folderStack by remember(magnet.id, rootNodes) { mutableStateOf<List<MagnetFileNode>>(emptyList()) }
    var searchQuery by remember(magnet.id) { mutableStateOf("") }

    val currentNodes = remember(rootNodes, folderStack) {
        val raw = folderStack.lastOrNull()?.children ?: rootNodes
        raw.sortedWith(
            compareByDescending<MagnetFileNode> { it.isFolder }
                .thenComparator { a, b -> Formatters.naturalOrderComparator.compare(a.name, b.name) }
        )
    }

    val searchResults = remember(allFlattenedFiles, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) emptyList()
        else allFlattenedFiles.filter {
            it.name.contains(q, ignoreCase = true) || it.path.contains(q, ignoreCase = true)
        }
    }

    BackHandler(enabled = folderStack.isNotEmpty() && searchQuery.isBlank()) {
        folderStack = folderStack.dropLast(1)
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (folderStack.isNotEmpty() && searchQuery.isBlank()) {
                    IconButton(
                        onClick = { folderStack = folderStack.dropLast(1) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folderStack.lastOrNull()?.name ?: magnet.filename.ifBlank { "#${magnet.id}" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val currentCount = folderStack.lastOrNull()?.totalFilesCount() ?: totalFilesCount
                    val currentSize = folderStack.lastOrNull()?.totalSize()?.takeIf { it > 0L } ?: magnet.size
                    Text(
                        text = stringResource(
                            R.string.magnets_files_summary,
                            currentCount,
                            Formatters.formatBytes(currentSize)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!isLoading && totalFilesCount > 5) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.magnets_files_search_placeholder)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (folderStack.isNotEmpty() && searchQuery.isBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AssistChip(
                        onClick = { folderStack = emptyList() },
                        label = { Text(stringResource(R.string.magnets_folder_root)) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Home,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    folderStack.forEachIndexed { idx, folder ->
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AssistChip(
                            onClick = { folderStack = folderStack.take(idx + 1) },
                            label = {
                                Text(
                                    text = folder.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (totalFilesCount == 0) {
                Text(
                    text = stringResource(R.string.magnets_no_files),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                AnimatedContent(
                    targetState = Triple(
                        folderStack.size,
                        folderStack.lastOrNull()?.name.orEmpty(),
                        searchQuery.isNotBlank()
                    ),
                    transitionSpec = {
                        val enteringSearch = targetState.third != initialState.third
                        if (enteringSearch) {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        } else {
                            val deeper = targetState.first > initialState.first
                            (slideInHorizontally(tween(220)) { if (deeper) it / 6 else -it / 6 } + fadeIn(tween(180)))
                                .togetherWith(
                                    slideOutHorizontally(tween(180)) { if (deeper) -it / 6 else it / 6 } + fadeOut(tween(140))
                                )
                        }
                    },
                    label = "magnetFolderNav"
                ) { (_, _, isSearching) ->
                    if (isSearching) {
                        if (searchResults.isEmpty()) {
                            Text(
                                text = stringResource(R.string.magnets_files_search_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(items = searchResults, key = { "${it.link}_${it.path}" }) { file ->
                                    MagnetFileCard(
                                        file = file,
                                        showParentPath = true,
                                        isBusy = unlockingLink == file.link,
                                        anyBusy = unlockingLink != null,
                                        onDownload = { onDownload(file) },
                                        onStream = { onStream(file) },
                                        onCopy = { onCopy(file) },
                                        onSave = { onSave(file) }
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(
                                items = currentNodes,
                                key = { node ->
                                    if (node.isFolder) "dir_${folderStack.size}_${node.name}"
                                    else "file_${node.link ?: node.name}_${node.size}"
                                }
                            ) { node ->
                                if (node.isFolder) {
                                    MagnetFolderCard(
                                        folder = node,
                                        onClick = { folderStack = folderStack + node }
                                    )
                                } else if (node.link != null) {
                                    val currentPath = (folderStack.map { it.name } + node.name).joinToString(" / ")
                                    val flatFile = FlattenedMagnetFile(
                                        name = node.name,
                                        path = currentPath,
                                        size = node.size,
                                        link = node.link
                                    )
                                    MagnetFileCard(
                                        file = flatFile,
                                        showParentPath = false,
                                        isBusy = unlockingLink == flatFile.link,
                                        anyBusy = unlockingLink != null,
                                        onDownload = { onDownload(flatFile) },
                                        onStream = { onStream(flatFile) },
                                        onCopy = { onCopy(flatFile) },
                                        onSave = { onSave(flatFile) }
                                    )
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

@Composable
private fun MagnetFolderCard(
    folder: MagnetFileNode,
    onClick: () -> Unit
) {
    val fileCount = remember(folder) { folder.totalFilesCount() }
    val totalSize = remember(folder) { folder.totalSize() }

    GlassBlockCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.magnets_files_summary,
                        fileCount,
                        Formatters.formatBytes(totalSize)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MagnetFileCard(
    file: FlattenedMagnetFile,
    showParentPath: Boolean,
    isBusy: Boolean,
    anyBusy: Boolean,
    onDownload: () -> Unit,
    onStream: () -> Unit,
    onCopy: () -> Unit,
    onSave: () -> Unit
) {
    val context = LocalContext.current
    val savedProgress = remember(file.name) {
        PlaybackProgressStore.get(context).getPosition(file.name)
    }
    val fileIcon = when {
        Formatters.isLikelyAudioFile(file.name) -> Icons.Rounded.AudioFile
        Formatters.isLikelyMediaFile(file.name) -> Icons.Rounded.Movie
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }

    GlassBlockCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = fileIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val parentDir = if (showParentPath) file.path.substringBeforeLast(" / ", "") else ""
                    val subtitle = buildString {
                        if (file.size > 0L) append(Formatters.formatBytes(file.size))
                        if (savedProgress != null) {
                            if (isNotEmpty()) append(" • ")
                            append(stringResource(R.string.player_resume_badge, Formatters.formatDuration(savedProgress.positionMs)))
                        }
                        if (parentDir.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(parentDir)
                        }
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (savedProgress != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
                IconButton(
                    onClick = onCopy,
                    enabled = !anyBusy
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.action_copy), modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onSave,
                    enabled = !anyBusy
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = stringResource(R.string.action_save_link), modifier = Modifier.size(18.dp))
                }
            }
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
