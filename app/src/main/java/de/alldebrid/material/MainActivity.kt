package de.alldebrid.material

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import de.alldebrid.material.ui.theme.AllDebridMaterialTheme

private enum class AppDestination(
    val label: String,
    val title: String,
    val icon: ImageVector,
    val description: String
) {
    UNLOCK(
        label = "Unlock",
        title = "Links entsperren",
        icon = Icons.Rounded.Link,
        description = "Hier kommt der Link-Unlocker, Batch-Import, Redirector-Auflösung und Zwischenablage-Erkennung hin."
    ),
    MAGNETS(
        label = "Magnets",
        title = "Magnets & Torrents",
        icon = Icons.Rounded.CloudDownload,
        description = "Hier kannst du Magnet-Links & .torrent-Dateien hochladen, den Fortschritt überwachen und Dateien streamen."
    ),
    HOSTS(
        label = "Hoster",
        title = "Hoster & Quotas",
        icon = Icons.Rounded.Dns,
        description = "Hier siehst du den Live-Status aller Hoster sowie deine persönlichen Limits und Quotas."
    ),
    HISTORY(
        label = "Verlauf",
        title = "Verlauf & Gespeichert",
        icon = Icons.Rounded.History,
        description = "Hier erscheinen deine gespeicherten Links und der komplette Download-Verlauf."
    ),
    ACCOUNT(
        label = "Account",
        title = "Account & Einstellungen",
        icon = Icons.Rounded.AccountCircle,
        description = "Hier richten wir den AllDebrid PIN-Login, Player-Präferenzen und Benachrichtigungen ein."
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AllDebridMaterialTheme {
                AllDebridApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllDebridApp() {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.UNLOCK) }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text(text = currentDestination.title) }
            )
        },
        bottomBar = {
            NavigationBar {
                AppDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = destination == currentDestination,
                        onClick = { currentDestination = destination },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = destination.label
                            )
                        },
                        label = { Text(text = destination.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Grundgerüst bereit",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = currentDestination.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
