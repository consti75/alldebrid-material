package de.alldebrid.material

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.alldebrid.material.data.local.AppSettings
import de.alldebrid.material.ui.account.AccountScreen
import de.alldebrid.material.ui.account.AccountViewModel
import de.alldebrid.material.ui.components.EmptyStateCard
import de.alldebrid.material.ui.magnets.MagnetsScreen
import de.alldebrid.material.ui.magnets.MagnetsViewModel
import de.alldebrid.material.ui.theme.AllDebridMaterialTheme
import de.alldebrid.material.ui.unlock.UnlockScreen
import de.alldebrid.material.ui.unlock.UnlockViewModel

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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AllDebridApplication).container

        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            AllDebridMaterialTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                AllDebridApp(container = container)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllDebridApp(container: AppContainer) {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.UNLOCK) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val accountViewModel: AccountViewModel = viewModel(
        factory = AccountViewModel.Factory(container.repository, container.settingsRepository)
    )
    val unlockViewModel: UnlockViewModel = viewModel(
        factory = UnlockViewModel.Factory(container.repository, container.settingsRepository)
    )
    val magnetsViewModel: MagnetsViewModel = viewModel(
        factory = MagnetsViewModel.Factory(container.repository, container.settingsRepository)
    )

    LaunchedEffect(Unit) {
        if (container.repository.isLoggedIn) {
            container.repository.refreshUser()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(text = stringResource(currentDestination.titleRes)) },
                scrollBehavior = scrollBehavior
            )
        },
        bottomBar = {
            NavigationBar {
                AppDestination.entries.forEach { destination ->
                    val label = stringResource(destination.labelRes)
                    NavigationBarItem(
                        selected = destination == currentDestination,
                        onClick = { currentDestination = destination },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = label
                            )
                        },
                        label = { Text(text = label, maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentDestination) {
                AppDestination.UNLOCK -> UnlockScreen(
                    viewModel = unlockViewModel,
                    onNavigateToAccount = { currentDestination = AppDestination.ACCOUNT }
                )
                AppDestination.MAGNETS -> MagnetsScreen(
                    viewModel = magnetsViewModel,
                    onNavigateToAccount = { currentDestination = AppDestination.ACCOUNT }
                )
                AppDestination.ACCOUNT -> AccountScreen(viewModel = accountViewModel)
                else -> {
                    EmptyStateCard(
                        icon = currentDestination.icon,
                        title = stringResource(currentDestination.titleRes),
                        subtitle = stringResource(R.string.placeholder_coming_next),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}
