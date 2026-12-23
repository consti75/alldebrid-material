package de.alldebrid.material.ui.unlock

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.alldebrid.material.R
import de.alldebrid.material.data.local.AppSettings
import de.alldebrid.material.data.model.LinkInfoItem
import de.alldebrid.material.data.model.StreamQuality
import de.alldebrid.material.data.repository.AuthState
import de.alldebrid.material.ui.components.EmptyStateCard
import de.alldebrid.material.ui.components.ErrorBanner
import de.alldebrid.material.ui.components.LocalBottomBarSpace
import de.alldebrid.material.ui.components.SignInRequiredCard
import de.alldebrid.material.ui.components.StatusPill
import de.alldebrid.material.util.Formatters
import de.alldebrid.material.util.MediaActions

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UnlockScreen(
    viewModel: UnlockViewModel,
    onNavigateToAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Check clipboard on resume when enabled in settings
    DisposableEffect(lifecycleOwner, settings.clipboardDetection) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && settings.clipboardDetection) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                viewModel.onClipboardDetected(clip)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

    val activeStreamPickerItem = uiState.activeStreamPickerItemUid?.let { uid ->
        uiState.results.firstOrNull { it.uid == uid }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 12.dp + LocalBottomBarSpace.current
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.clipboardSuggestion != null) {
            item(key = "clipboard_banner") {
                ClipboardSuggestionCard(
                    preview = uiState.clipboardSuggestion!!,
                    onPasteAndUnlock = { viewModel.applyClipboardSuggestion(autoUnlock = true) },
                    onPasteOnly = { viewModel.applyClipboardSuggestion(autoUnlock = false) },
                    onDismiss = viewModel::dismissClipboardSuggestion
                )
            }
        }

        if (uiState.errorMessage != null) {
            item(key = "error") {
                ErrorBanner(
                    message = uiState.errorMessage!!,
                    onDismiss = viewModel::dismissError
                )
            }
        }

        item(key = "input_card") {
            UnlockInputCard(
                uiState = uiState,
                onInputChanged = viewModel::updateInputText,
                onPasswordChanged = viewModel::updatePasswordText,
                onTogglePassword = viewModel::togglePasswordField,
                onPasteClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                    if (!clip.isNullOrBlank()) {
                        val merged = if (uiState.inputText.isBlank()) clip else "${uiState.inputText.trimEnd()}\n$clip"
                        viewModel.updateInputText(merged)
                    }
                },
                onClearClick = viewModel::clearInput,
                onUnlockClick = viewModel::unlockEnteredLinks,
                onCheckInfoClick = viewModel::checkLinkInfos,
                onRedirectorClick = viewModel::resolveRedirectors
            )
        }

        if (uiState.linkInfos.isNotEmpty()) {
            item(key = "infos_card") {
                LinkInfosCard(
                    infos = uiState.linkInfos,
                    onUnlockAllValid = viewModel::unlockValidFromInfos
                )
            }
        }

        if (uiState.results.isNotEmpty()) {
            item(key = "results_header") {
                val readyLinks = uiState.results.mapNotNull { it.unlocked?.link?.takeIf { l -> l.isNotBlank() } }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.unlock_results_title, uiState.results.size),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (readyLinks.size > 1) {
                            TextButton(onClick = {
                                MediaActions.copyToClipboard(
                                    context,
                                    "AllDebrid Links",
                                    readyLinks.joinToString("\n")
                                )
                            }) {
                                Text(stringResource(R.string.unlock_copy_all))
                            }
                        }
                        TextButton(onClick = viewModel::clearResults) {
                            Text(stringResource(R.string.action_clear))
                        }
                    }
                }
            }

            items(items = uiState.results, key = { it.uid }) { item ->
                UnlockedResultCard(
                    item = item,
                    settings = settings,
                    onDownload = { url, name ->
                        MediaActions.startDownload(context, url, name, settings.downloaderPreference)
                    },
                    onStream = { url, title ->
                        MediaActions.startStream(context, url, title, settings.playerPreference)
                    },
                    onCopy = { url ->
                        MediaActions.copyToClipboard(context, "AllDebrid Link", url)
                    },
                    onShare = { url, title ->
                        MediaActions.shareText(context, url, title)
                    },
                    onSave = { viewModel.saveLinkToAccount(item.uid) },
                    onPickStream = { viewModel.openStreamPicker(item.uid) },
                    onRemove = { viewModel.removeResult(item.uid) }
                )
            }
        } else if (uiState.linkInfos.isEmpty()) {
            item(key = "empty_hint") {
                EmptyStateCard(
                    icon = Icons.Rounded.LockOpen,
                    title = stringResource(R.string.unlock_empty_title),
                    subtitle = stringResource(R.string.unlock_empty_subtitle)
                )
            }
        }
    }

    if (activeStreamPickerItem?.unlocked != null && activeStreamPickerItem.unlocked.streams.isNotEmpty()) {
        StreamQualityBottomSheet(
            filename = activeStreamPickerItem.unlocked.filename,
            streams = activeStreamPickerItem.unlocked.streams,
            onSelect = { quality ->
                viewModel.selectStreamQuality(activeStreamPickerItem.uid, quality)
            },
            onDismiss = viewModel::closeStreamPicker
        )
    }
}

@Composable
private fun ClipboardSuggestionCard(
    preview: String,
    onPasteAndUnlock: () -> Unit,
    onPasteOnly: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    text = stringResource(R.string.unlock_clipboard_detected),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_dismiss),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = preview,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPasteAndUnlock) {
                    Text(stringResource(R.string.unlock_paste_and_unlock))
                }
                OutlinedButton(onClick = onPasteOnly) {
                    Text(stringResource(R.string.action_paste))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnlockInputCard(
    uiState: UnlockUiState,
    onInputChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onTogglePassword: () -> Unit,
    onPasteClick: () -> Unit,
    onClearClick: () -> Unit,
    onUnlockClick: () -> Unit,
    onCheckInfoClick: () -> Unit,
    onRedirectorClick: () -> Unit
) {
    val isBusy = uiState.isUnlocking || uiState.isCheckingInfo || uiState.isResolvingRedirector
    val hasInput = uiState.inputText.isNotBlank()

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = uiState.inputText,
                onValueChange = onInputChanged,
                label = { Text(stringResource(R.string.unlock_input_label)) },
                placeholder = { Text(stringResource(R.string.unlock_input_placeholder)) },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    Column {
                        IconButton(onClick = onPasteClick) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = stringResource(R.string.action_paste))
                        }
                        if (hasInput) {
                            IconButton(onClick = onClearClick) {
                                Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    }
                }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onTogglePassword) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.unlock_password_optional))
                }
            }

            AnimatedVisibility(visible = uiState.showPasswordField) {
                OutlinedTextField(
                    value = uiState.passwordText,
                    onValueChange = onPasswordChanged,
                    label = { Text(stringResource(R.string.unlock_password_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (uiState.isUnlocking && uiState.unlockProgressTotal > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = {
                            uiState.unlockProgressCurrent.toFloat() / uiState.unlockProgressTotal.toFloat()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(
                            R.string.unlock_batch_progress,
                            uiState.unlockProgressCurrent,
                            uiState.unlockProgressTotal
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onUnlockClick,
                enabled = hasInput && !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (uiState.isUnlocking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.unlock_action_button))
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onCheckInfoClick,
                    enabled = hasInput && !isBusy
                ) {
                    if (uiState.isCheckingInfo) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.unlock_check_info))
                }

                OutlinedButton(
                    onClick = onRedirectorClick,
                    enabled = hasInput && !isBusy
                ) {
                    if (uiState.isResolvingRedirector) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Route, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.unlock_resolve_redirector))
                }
            }
        }
    }
}

@Composable
private fun LinkInfosCard(
    infos: List<LinkInfoItem>,
    onUnlockAllValid: () -> Unit
) {
    val validCount = infos.count { it.errorCode == null }
    Card(
        modifier = Modifier.fillMaxWidth(),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.unlock_info_results_title, infos.size),
                    style = MaterialTheme.typography.titleSmall
                )
                if (validCount > 0) {
                    FilledTonalButton(onClick = onUnlockAllValid) {
                        Text(stringResource(R.string.unlock_all_valid, validCount))
                    }
                }
            }

            infos.forEachIndexed { idx, info ->
                if (idx > 0) HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (info.errorCode == null) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (info.errorCode == null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = info.filename?.ifBlank { info.link } ?: info.link,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val detail = if (info.errorCode != null) {
                            "${info.errorCode}: ${info.errorMessage.orEmpty()}"
                        } else {
                            listOfNotNull(
                                info.host?.takeIf { it.isNotBlank() },
                                info.size?.takeIf { it > 0 }?.let { Formatters.formatBytes(it) }
                            ).joinToString(" • ")
                        }
                        if (detail.isNotBlank()) {
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (info.errorCode != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnlockedResultCard(
    item: UnlockItemState,
    settings: AppSettings,
    onDownload: (url: String, filename: String) -> Unit,
    onStream: (url: String, title: String) -> Unit,
    onCopy: (url: String) -> Unit,
    onShare: (url: String, title: String) -> Unit,
    onSave: () -> Unit,
    onPickStream: () -> Unit,
    onRemove: () -> Unit
) {
    val unlocked = item.unlocked
    val displayTitle = unlocked?.filename?.ifBlank { item.originalLink } ?: item.originalLink
    val directUrl = unlocked?.link.orEmpty()

    Card(
        modifier = Modifier.fillMaxWidth(),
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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (item.errorMessage != null && directUrl.isBlank()) {
                        Icons.Rounded.ErrorOutline
                    } else {
                        Icons.Rounded.Link
                    },
                    contentDescription = null,
                    tint = if (item.errorMessage != null && directUrl.isBlank()) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.padding(top = 2.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (unlocked != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (unlocked.host.isNotBlank()) {
                                StatusPill(
                                    text = unlocked.host,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            if (unlocked.filesize > 0L) {
                                Text(
                                    text = Formatters.formatBytes(unlocked.filesize),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_dismiss),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (item.errorMessage != null) {
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (item.isDelayed || item.isResolvingStream) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Icon(
                        Icons.Rounded.HourglassTop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (item.delayedSecondsLeft > 0) {
                            stringResource(R.string.unlock_delayed_waiting_eta, item.delayedSecondsLeft)
                        } else {
                            stringResource(R.string.unlock_delayed_waiting)
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (unlocked != null && unlocked.streams.isNotEmpty()) {
                FilledTonalButton(
                    onClick = onPickStream,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.HighQuality, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.unlock_choose_quality, unlocked.streams.size))
                }
            }

            if (directUrl.isNotBlank()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = { onDownload(directUrl, displayTitle) }) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_download))
                    }
                    FilledTonalButton(onClick = { onStream(directUrl, displayTitle) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_stream))
                    }
                    OutlinedButton(onClick = { onCopy(directUrl) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_copy))
                    }
                    IconButton(onClick = { onShare(directUrl, displayTitle) }) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share))
                    }
                    IconButton(onClick = onSave, enabled = !item.isSaved) {
                        Icon(
                            imageVector = if (item.isSaved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                            contentDescription = stringResource(R.string.action_save_link),
                            tint = if (item.isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StreamQualityBottomSheet(
    filename: String,
    streams: List<StreamQuality>,
    onSelect: (StreamQuality) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.unlock_select_stream_title),
                style = MaterialTheme.typography.titleLarge
            )
            if (filename.isNotBlank()) {
                Text(
                    text = filename,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(streams, key = { "${it.id}_${it.ext}_${it.quality}" }) { stream ->
                    val label = buildString {
                        if (stream.quality.isNotBlank()) {
                            append(stream.quality)
                            if (stream.quality.all { it.isDigit() }) append("p")
                        } else if (stream.name.isNotBlank()) {
                            append(stream.name)
                        } else {
                            append(stream.id)
                        }
                        if (stream.ext.isNotBlank()) append(" • ${stream.ext.uppercase()}")
                    }
                    val details = listOfNotNull(
                        stream.filesize.takeIf { it > 0L }?.let { Formatters.formatBytes(it) },
                        stream.audioBitrate?.let { "${it} kbps" },
                        stream.proto.takeIf { it.isNotBlank() }?.uppercase()
                    ).joinToString(" • ")

                    ListItem(
                        headlineContent = { Text(label) },
                        supportingContent = if (details.isNotBlank()) {
                            { Text(details) }
                        } else null,
                        leadingContent = {
                            Icon(Icons.Rounded.HighQuality, contentDescription = null)
                        },
                        modifier = Modifier.clickable { onSelect(stream) }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
