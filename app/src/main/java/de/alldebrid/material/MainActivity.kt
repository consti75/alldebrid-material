package de.alldebrid.material

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.alldebrid.material.data.local.AppSettings
import de.alldebrid.material.ui.account.AccountScreen
import de.alldebrid.material.ui.account.AccountViewModel
import de.alldebrid.material.ui.components.FloatingBarDefaults
import de.alldebrid.material.ui.components.FloatingPillBar
import de.alldebrid.material.ui.components.FloatingPillItem
import de.alldebrid.material.ui.components.LocalBottomBarSpace
import de.alldebrid.material.ui.components.LocalGlassDesign
import de.alldebrid.material.ui.components.UpdateHost
import de.alldebrid.material.ui.components.glassAmbientBackground
import de.alldebrid.material.ui.history.HistoryScreen
import de.alldebrid.material.ui.history.HistoryViewModel
import de.alldebrid.material.ui.hosts.HostsScreen
import de.alldebrid.material.ui.hosts.HostsViewModel
import de.alldebrid.material.ui.magnets.MagnetsScreen
import de.alldebrid.material.ui.magnets.MagnetsViewModel
import de.alldebrid.material.ui.theme.AllDebridMaterialTheme
import de.alldebrid.material.ui.unlock.UnlockScreen
import de.alldebrid.material.ui.unlock.UnlockViewModel
import de.alldebrid.material.util.Formatters
import de.alldebrid.material.worker.MagnetCheckWorker
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class AppDestination(
    @StringRes val labelRes: Int,
    @StringRes val titleRes: Int,
    val icon: ImageVector
) {
    UNLOCK(
        labelRes = R.string.nav_unlock,
        titleRes = R.string.title_unlock,
        icon = Icons.Rounded.Link
    ),
    MAGNETS(
        labelRes = R.string.nav_magnets,
        titleRes = R.string.title_magnets,
        icon = Icons.Rounded.CloudDownload
    ),
    HOSTS(
        labelRes = R.string.nav_hosts,
        titleRes = R.string.title_hosts,
        icon = Icons.Rounded.Dns
    ),
    HISTORY(
        labelRes = R.string.nav_history,
        titleRes = R.string.title_history,
        icon = Icons.Rounded.History
    ),
    ACCOUNT(
        labelRes = R.string.nav_account,
        titleRes = R.string.title_account,
        icon = Icons.Rounded.AccountCircle
    )
}

class MainActivity : ComponentActivity() {

    private var pendingIntentState by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingIntentState = intent

        val container = (application as AllDebridApplication).container

        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            AllDebridMaterialTheme(
                themeMode = settings.themeMode,
                accentColor = settings.accentColor,
                dynamicColor = settings.dynamicColor
            ) {
                CompositionLocalProvider(LocalGlassDesign provides settings.glassDesign) {
                    AllDebridApp(
                        container = container,
                        settings = settings,
                        incomingIntent = pendingIntentState,
                        onIntentConsumed = { pendingIntentState = null }
                    )
                    UpdateHost(
                        autoCheck = settings.autoUpdateCheck,
                        includePrereleases = settings.includePrereleases
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIntentState = intent
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllDebridApp(
    container: AppContainer,
    settings: AppSettings,
    incomingIntent: Intent?,
    onIntentConsumed: () -> Unit
) {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.UNLOCK) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val context = LocalContext.current
    val hazeState = remember { HazeState() }

    val accountViewModel: AccountViewModel = viewModel(
        factory = AccountViewModel.Factory(container.repository, container.settingsRepository)
    )
    val unlockViewModel: UnlockViewModel = viewModel(
        factory = UnlockViewModel.Factory(container.repository, container.settingsRepository)
    )
    val magnetsViewModel: MagnetsViewModel = viewModel(
        factory = MagnetsViewModel.Factory(container.repository, container.settingsRepository)
    )
    val hostsViewModel: HostsViewModel = viewModel(
        factory = HostsViewModel.Factory(container.repository)
    )
    val historyViewModel: HistoryViewModel = viewModel(
        factory = HistoryViewModel.Factory(container.repository, container.settingsRepository)
    )

    LaunchedEffect(Unit) {
        val currentSettings = container.settingsRepository.getCurrentSettings()
        if (currentSettings.magnetNotifications) {
            MagnetCheckWorker.syncSchedule(context, true)
        }
        if (container.repository.isLoggedIn) {
            container.repository.refreshUser()
        }
    }

    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        when (intent.action) {
            MagnetCheckWorker.ACTION_OPEN_MAGNETS -> {
                currentDestination = AppDestination.MAGNETS
                magnetsViewModel.loadMagnets()
            }

            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                if (sharedText.isNotBlank()) {
                    val magnets = Formatters.extractMagnets(sharedText)
                    if (magnets.isNotEmpty()) {
                        currentDestination = AppDestination.MAGNETS
                        magnetsViewModel.openAddDialog(prefill = magnets.joinToString("\n"))
                    } else {
                        currentDestination = AppDestination.UNLOCK
                        unlockViewModel.setIncomingLinks(sharedText, autoUnlock = false)
                    }
                }
            }

            Intent.ACTION_VIEW -> {
                val dataUri = intent.data
                if (dataUri != null) {
                    if (dataUri.scheme.equals("magnet", ignoreCase = true)) {
                        currentDestination = AppDestination.MAGNETS
                        magnetsViewModel.openAddDialog(prefill = dataUri.toString())
                    } else if (dataUri.scheme == "content" || dataUri.scheme == "file") {
                        currentDestination = AppDestination.MAGNETS
                        val payload = readSharedTorrent(context, dataUri)
                        if (payload != null) {
                            magnetsViewModel.uploadTorrentFile(payload.first, payload.second)
                        }
                    }
                }
            }
        }
        onIntentConsumed()
    }

    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = FloatingBarDefaults.BottomBarClearance + navBarBottomInset

    val pillItems = AppDestination.entries.map { destination ->
        FloatingPillItem(
            icon = destination.icon,
            label = stringResource(destination.labelRes),
            selected = destination == currentDestination,
            onClick = { currentDestination = destination }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .glassAmbientBackground(enabled = settings.glassDesign)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .then(if (settings.glassDesign) Modifier.hazeSource(state = hazeState) else Modifier),
            containerColor = Color.Transparent,
            topBar = {
                LargeTopAppBar(
                    title = {
                        AnimatedContent(
                            targetState = currentDestination,
                            transitionSpec = {
                                fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                            },
                            label = "topBarTitle"
                        ) { dest ->
                            Text(text = stringResource(dest.titleRes))
                        }
                    },
                    colors = if (settings.glassDesign) {
                        TopAppBarDefaults.largeTopAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent
                        )
                    } else {
                        TopAppBarDefaults.largeTopAppBarColors()
                    },
                    scrollBehavior = scrollBehavior
                )
            }
        ) { innerPadding ->
            CompositionLocalProvider(LocalBottomBarSpace provides bottomClearance) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    AnimatedContent(
                        targetState = currentDestination,
                        transitionSpec = {
                            val forward = targetState.ordinal >= initialState.ordinal
                            val slideOffset = { width: Int -> if (forward) width / 12 else -width / 12 }
                            (fadeIn(tween(220)) + slideInHorizontally(tween(220), slideOffset)) togetherWith
                                (fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -slideOffset(it) })
                        },
                        label = "tabTransition"
                    ) { destination ->
                        when (destination) {
                            AppDestination.UNLOCK -> UnlockScreen(
                                viewModel = unlockViewModel,
                                onNavigateToAccount = { currentDestination = AppDestination.ACCOUNT }
                            )
                            AppDestination.MAGNETS -> MagnetsScreen(
                                viewModel = magnetsViewModel,
                                onNavigateToAccount = { currentDestination = AppDestination.ACCOUNT }
                            )
                            AppDestination.HOSTS -> HostsScreen(
                                viewModel = hostsViewModel,
                                onNavigateToAccount = { currentDestination = AppDestination.ACCOUNT }
                            )
                            AppDestination.HISTORY -> HistoryScreen(
                                viewModel = historyViewModel,
                                onNavigateToAccount = { currentDestination = AppDestination.ACCOUNT },
                                onOpenFavoriteMagnet = { fav ->
                                    currentDestination = AppDestination.MAGNETS
                                    magnetsViewModel.openMagnetFiles(fav.toMagnetStatus())
                                }
                            )
                            AppDestination.ACCOUNT -> AccountScreen(viewModel = accountViewModel)
                        }
                    }
                }
            }
        }

        FloatingPillBar(
            items = pillItems,
            showLabels = settings.showNavLabels,
            glassDesign = settings.glassDesign,
            hazeState = if (settings.glassDesign) hazeState else null,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

private suspend fun readSharedTorrent(context: Context, uri: Uri): Pair<String, ByteArray>? =
    withContext(Dispatchers.IO) {
        runCatching {
            var name = uri.lastPathSegment?.substringAfterLast('/') ?: "shared.torrent"
            if (uri.scheme == "content") {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) name = c.getString(idx) ?: name
                    }
                }
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@runCatching null
            name to bytes
        }.getOrNull()
    }
