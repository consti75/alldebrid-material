package de.alldebrid.material.ui.hosts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.alldebrid.material.R
import de.alldebrid.material.data.model.HostServiceInfo
import de.alldebrid.material.data.repository.AuthState
import de.alldebrid.material.ui.components.EmptyStateCard
import de.alldebrid.material.ui.components.ErrorBanner
import de.alldebrid.material.ui.components.GlassBlockCard
import de.alldebrid.material.ui.components.LocalBottomBarSpace
import de.alldebrid.material.ui.components.StatusPill
import de.alldebrid.material.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostsScreen(
    viewModel: HostsViewModel,
    onNavigateToAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(authState) {
        viewModel.loadHosts()
    }

    PullToRefreshBox(
        isRefreshing = uiState.isLoading,
        onRefresh = { viewModel.loadHosts() },
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.errorMessage != null) {
                    ErrorBanner(
                        message = uiState.errorMessage!!,
                        onDismiss = viewModel::dismissError
                    )
                }

                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    placeholder = { Text(stringResource(R.string.hosts_search_placeholder)) },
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
                    HostsTab.entries.forEach { tab ->
                        val count = when (tab) {
                            HostsTab.HOSTS -> uiState.hosts.size
                            HostsTab.QUOTAS -> uiState.quotaHosts.size
                            HostsTab.STREAMS -> uiState.streams.size
                            HostsTab.REDIRECTORS -> uiState.redirectors.size
                        }
                        val label = when (tab) {
                            HostsTab.HOSTS -> stringResource(R.string.hosts_tab_hosts)
                            HostsTab.QUOTAS -> stringResource(R.string.hosts_tab_quotas)
                            HostsTab.STREAMS -> stringResource(R.string.hosts_tab_streams)
                            HostsTab.REDIRECTORS -> stringResource(R.string.hosts_tab_redirectors)
                        }
                        FilterChip(
                            selected = uiState.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            label = { Text("$label ($count)") }
                        )
                    }

                    FilterChip(
                        selected = uiState.onlineOnly,
                        onClick = viewModel::toggleOnlineOnly,
                        label = { Text(stringResource(R.string.hosts_filter_online)) }
                    )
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
                label = "hostsSubTab"
            ) { currentTab ->
                val itemsList = uiState.displayedItems
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 12.dp + LocalBottomBarSpace.current
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (itemsList.isEmpty() && !uiState.isLoading) {
                        item(key = "empty_$currentTab") {
                            val isQuotasLoggedOut = currentTab == HostsTab.QUOTAS && authState is AuthState.LoggedOut
                            EmptyStateCard(
                                icon = Icons.Rounded.Dns,
                                title = stringResource(R.string.hosts_empty_title),
                                subtitle = if (isQuotasLoggedOut) {
                                    stringResource(R.string.hosts_quotas_login_hint)
                                } else {
                                    stringResource(R.string.hosts_empty_subtitle)
                                },
                                actionLabel = if (isQuotasLoggedOut) stringResource(R.string.auth_go_to_account) else null,
                                onAction = if (isQuotasLoggedOut) onNavigateToAccount else null
                            )
                        }
                    } else {
                        items(items = itemsList, key = { "${it.category}_${it.key}" }) { host ->
                            HostServiceCard(host = host)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HostServiceCard(host: HostServiceInfo) {
    val statusDotColor = when (host.status) {
        true -> Color(0xFF22C55E)
        false -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.outline
    }

    GlassBlockCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = host.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (host.domains.isNotEmpty()) {
                        Text(
                            text = host.domains.take(4).joinToString(", ") +
                                if (host.domains.size > 4) " (+${host.domains.size - 4})" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (host.priority != null) {
                    StatusPill(
                        text = "#${host.priority}",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val statusText = when (host.status) {
                    true -> stringResource(R.string.hosts_status_online)
                    false -> stringResource(R.string.hosts_status_offline)
                    null -> host.type.replaceFirstChar { it.uppercase() }
                }
                val (pillBg, pillFg) = when (host.status) {
                    true -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                    false -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                    null -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                }
                StatusPill(statusText, pillBg, pillFg)
            }

            if (host.quota != null) {
                val max = host.quotaMax?.takeIf { it > 0L }
                val remaining = host.quota.coerceAtLeast(0L)
                val isTraffic = host.quotaType == "traffic" || host.quotaType == null

                val quotaText = if (isTraffic) {
                    if (max != null) {
                        stringResource(
                            R.string.hosts_quota_traffic_of,
                            Formatters.formatMegabytes(remaining),
                            Formatters.formatMegabytes(max)
                        )
                    } else {
                        stringResource(
                            R.string.hosts_quota_traffic_remaining,
                            Formatters.formatMegabytes(remaining)
                        )
                    }
                } else {
                    if (max != null) {
                        stringResource(R.string.hosts_quota_downloads_of, remaining, max)
                    } else {
                        stringResource(R.string.hosts_quota_downloads_remaining, remaining)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (max != null) {
                        val fraction = (remaining.toFloat() / max.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = quotaText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (host.limitSimuDl != null) {
                            Text(
                                text = stringResource(R.string.hosts_simu_dl, host.limitSimuDl),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            } else if (host.limitSimuDl != null) {
                Text(
                    text = stringResource(R.string.hosts_simu_dl, host.limitSimuDl),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
