package de.alldebrid.material.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.alldebrid.material.BuildConfig
import de.alldebrid.material.R
import de.alldebrid.material.updater.AppUpdater
import de.alldebrid.material.updater.UpdateInfo
import de.alldebrid.material.updater.UpdateState
import de.alldebrid.material.util.Formatters
import de.alldebrid.material.util.MediaActions

@Composable
fun UpdateHost(
    autoCheck: Boolean,
    includePrereleases: Boolean
) {
    val context = LocalContext.current
    val updater = AppUpdater.get(context)
    val state by updater.state.collectAsStateWithLifecycle()

    LaunchedEffect(autoCheck, includePrereleases) {
        if (autoCheck) {
            updater.checkOnStart(enabled = true, includePrereleases = includePrereleases)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        updater.onResume()
    }

    UpdateDialog(
        state = state,
        onDownload = updater::download,
        onInstall = updater::install,
        onSkip = updater::skip,
        onClose = updater::close,
        onOpenReleasesPage = {
            MediaActions.openInBrowser(context, AppUpdater.RELEASES_PAGE)
            updater.close()
        }
    )
}

@Composable
private fun UpdateDialog(
    state: UpdateState,
    onDownload: (UpdateInfo) -> Unit,
    onInstall: () -> Unit,
    onSkip: (UpdateInfo) -> Unit,
    onClose: () -> Unit,
    onOpenReleasesPage: () -> Unit
) {
    if (state == UpdateState.Idle) return

    AlertDialog(
        onDismissRequest = { if (state !is UpdateState.Downloading) onClose() },
        icon = {
            Icon(
                imageVector = when (state) {
                    UpdateState.UpToDate -> Icons.Outlined.CheckCircle
                    UpdateState.CheckFailed, is UpdateState.DownloadFailed -> Icons.Outlined.ErrorOutline
                    else -> Icons.Outlined.SystemUpdate
                },
                contentDescription = null
            )
        },
        title = {
            Text(
                text = when (state) {
                    is UpdateState.Available -> stringResource(R.string.update_available, state.info.version)
                    is UpdateState.Downloading -> stringResource(R.string.update_loading, state.info.version)
                    is UpdateState.Ready -> stringResource(R.string.update_ready)
                    is UpdateState.DownloadFailed -> stringResource(R.string.update_load_failed)
                    UpdateState.CheckFailed -> stringResource(R.string.update_check_failed)
                    UpdateState.UpToDate -> stringResource(R.string.update_none)
                    UpdateState.Checking, UpdateState.Idle -> stringResource(R.string.update_checking)
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (state) {
                    is UpdateState.Available -> {
                        val sizeText = if (state.info.size > 0L) {
                            " · ${Formatters.formatBytes(state.info.size)}"
                        } else ""
                        Text(
                            text = stringResource(R.string.update_installed, BuildConfig.VERSION_NAME) + sizeText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.info.notes.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 300.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.update_news, state.info.version),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                state.info.notes.forEach { line ->
                                    Text(
                                        text = "•  $line",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }

                    is UpdateState.Downloading -> {
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("${(state.progress * 100).toInt()} %")
                    }

                    is UpdateState.Ready -> {
                        Text(
                            text = stringResource(
                                if (state.needsPermission) R.string.update_permission
                                else R.string.update_ready_text
                            )
                        )
                    }

                    is UpdateState.DownloadFailed -> {
                        Text(stringResource(R.string.update_failed_text))
                    }

                    UpdateState.CheckFailed -> {
                        Text(stringResource(R.string.update_failed_text))
                    }

                    UpdateState.UpToDate -> {
                        Text(stringResource(R.string.update_installed, BuildConfig.VERSION_NAME))
                    }

                    UpdateState.Checking, UpdateState.Idle -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> Button(onClick = { onDownload(state.info) }) {
                    Text(stringResource(R.string.update_now))
                }
                is UpdateState.DownloadFailed -> Button(onClick = { onDownload(state.info) }) {
                    Text(stringResource(R.string.player_retry))
                }
                is UpdateState.Ready -> Button(onClick = onInstall) {
                    Text(stringResource(R.string.update_install))
                }
                is UpdateState.Downloading, UpdateState.Checking -> TextButton(onClick = onClose) {
                    Text(stringResource(R.string.action_cancel))
                }
                else -> TextButton(onClick = onClose) {
                    Text(stringResource(R.string.action_close))
                }
            }
        },
        dismissButton = {
            when (state) {
                is UpdateState.Available -> {
                    TextButton(onClick = { onSkip(state.info) }) {
                        Text(stringResource(R.string.update_skip))
                    }
                    TextButton(onClick = onClose) {
                        Text(stringResource(R.string.update_later))
                    }
                }
                is UpdateState.Ready -> TextButton(onClick = onClose) {
                    Text(stringResource(R.string.update_later))
                }
                is UpdateState.DownloadFailed, UpdateState.CheckFailed -> TextButton(onClick = onOpenReleasesPage) {
                    Text(stringResource(R.string.update_page))
                }
                else -> Unit
            }
        }
    )
}
