package de.alldebrid.material.ui.account

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.alldebrid.material.BuildConfig
import de.alldebrid.material.R
import de.alldebrid.material.data.local.AppAccentColor
import de.alldebrid.material.data.local.AppSettings
import de.alldebrid.material.data.local.DownloaderPreference
import de.alldebrid.material.data.local.PlayerPreference
import de.alldebrid.material.data.local.ThemeMode
import de.alldebrid.material.data.model.UserInfo
import de.alldebrid.material.data.repository.AuthState
import de.alldebrid.material.ui.components.ErrorBanner
import de.alldebrid.material.ui.components.GlassBlockCard
import de.alldebrid.material.ui.components.LocalBottomBarSpace
import de.alldebrid.material.ui.components.StatusPill
import de.alldebrid.material.ui.theme.accentPreviewColor
import de.alldebrid.material.updater.AppUpdater
import de.alldebrid.material.util.Formatters
import de.alldebrid.material.util.MediaActions
import de.alldebrid.material.worker.MagnetCheckWorker

@Composable
fun AccountScreen(
    viewModel: AccountViewModel,
    modifier: Modifier = Modifier
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showPlayerDialog by remember { mutableStateOf(false) }
    var showDownloaderDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setMagnetNotifications(true)
            MagnetCheckWorker.syncSchedule(context, true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 12.dp + LocalBottomBarSpace.current
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (uiState.errorMessage != null) {
            item(key = "error") {
                ErrorBanner(
                    message = uiState.errorMessage!!,
                    onDismiss = viewModel::dismissError
                )
            }
        }

        item(key = "auth_section") {
            when (val auth = authState) {
                is AuthState.Loading -> {
                    GlassBlockCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                            Text(
                                text = stringResource(R.string.account_loading),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }

                is AuthState.LoggedOut -> {
                    SignInCard(
                        uiState = uiState,
                        onStartPin = viewModel::startPinLogin,
                        onCancelPin = viewModel::cancelPinLogin,
                        onCopyPin = { MediaActions.copyToClipboard(context, "AllDebrid PIN", it) },
                        onOpenPinUrl = { MediaActions.openInBrowser(context, it) },
                        onToggleManual = viewModel::toggleManualApiKeyForm,
                        onManualKeyChanged = viewModel::updateManualApiKeyInput,
                        onSubmitManualKey = viewModel::submitManualApiKey,
                        onOpenApiKeyPage = { MediaActions.openInBrowser(context, "https://alldebrid.com/apikeys/") }
                    )
                }

                is AuthState.EmailVerificationRequired -> {
                    EmailVerificationCard(
                        message = auth.message,
                        resendable = uiState.verifResendable,
                        resent = uiState.verifResentMessage,
                        onResend = { viewModel.resendVerificationEmail(auth.token, auth.pendingApiKey) },
                        onCancel = viewModel::logout
                    )
                }

                is AuthState.LoggedIn -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AccountProfileCard(
                            user = auth.user,
                            isRefreshing = uiState.isRefreshingUser,
                            onRefresh = viewModel::refreshUser,
                            onLogoutClick = { showLogoutConfirm = true },
                            onClearNotification = viewModel::clearNotification,
                            onOpenFidelity = { MediaActions.openInBrowser(context, "https://alldebrid.com/fidelity/") }
                        )
                        QuickAccessCard(
                            username = auth.user.username,
                            onCopyWebDav = {
                                MediaActions.copyToClipboard(context, "AllDebrid WebDAV", "https://webdav.debrid.it")
                            },
                            onOpenBilling = { MediaActions.openInBrowser(context, "https://alldebrid.com/offer/") },
                            onOpenAccountWeb = { MediaActions.openInBrowser(context, "https://alldebrid.com/account/") }
                        )
                    }
                }
            }
        }

        item(key = "settings_appearance") {
            AppearanceSettingsCard(
                settings = settings,
                onThemeModeChange = viewModel::setThemeMode,
                onAccentColorChange = viewModel::setAccentColor,
                onGlassDesignChange = viewModel::setGlassDesign,
                onShowNavLabelsChange = viewModel::setShowNavLabels
            )
        }

        item(key = "settings_behavior") {
            BehaviorSettingsCard(
                settings = settings,
                onPlayerClick = { showPlayerDialog = true },
                onDownloaderClick = { showDownloaderDialog = true },
                onClipboardChange = viewModel::setClipboardDetection,
                onMagnetNotificationsChange = { enabled ->
                    if (!enabled) {
                        viewModel.setMagnetNotifications(false)
                        MagnetCheckWorker.syncSchedule(context, false)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            viewModel.setMagnetNotifications(true)
                            MagnetCheckWorker.syncSchedule(context, true)
                        } else {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    } else {
                        viewModel.setMagnetNotifications(true)
                        MagnetCheckWorker.syncSchedule(context, true)
                    }
                },
                onOpenLanguageSettings = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        runCatching {
                            val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        }
                    }
                }
            )
        }

        item(key = "settings_updates") {
            UpdateSettingsCard(
                settings = settings,
                onAutoUpdateChange = viewModel::setAutoUpdateCheck,
                onIncludePrereleasesChange = viewModel::setIncludePrereleases,
                onCheckNow = {
                    AppUpdater.get(context).checkNow(includePrereleases = settings.includePrereleases)
                }
            )
        }

        item(key = "about_footer") {
            Text(
                text = stringResource(R.string.app_version_footer, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp, horizontal = 4.dp)
            )
        }
    }

    if (showPlayerDialog) {
        SelectionDialog(
            title = stringResource(R.string.settings_default_player),
            options = PlayerPreference.entries,
            selected = settings.playerPreference,
            labelFor = { playerLabel(it) },
            onSelect = {
                viewModel.setPlayerPreference(it)
                showPlayerDialog = false
            },
            onDismiss = { showPlayerDialog = false }
        )
    }

    if (showDownloaderDialog) {
        SelectionDialog(
            title = stringResource(R.string.settings_default_downloader),
            options = DownloaderPreference.entries,
            selected = settings.downloaderPreference,
            labelFor = { downloaderLabel(it) },
            onSelect = {
                viewModel.setDownloaderPreference(it)
                showDownloaderDialog = false
            },
            onDismiss = { showDownloaderDialog = false }
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text(stringResource(R.string.account_logout_confirm_title)) },
            text = { Text(stringResource(R.string.account_logout_confirm_message)) },
            confirmButton = {
                Button(onClick = {
                    showLogoutConfirm = false
                    viewModel.logout()
                }) {
                    Text(stringResource(R.string.action_logout))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SignInCard(
    uiState: AccountUiState,
    onStartPin: () -> Unit,
    onCancelPin: () -> Unit,
    onCopyPin: (String) -> Unit,
    onOpenPinUrl: (String) -> Unit,
    onToggleManual: () -> Unit,
    onManualKeyChanged: (String) -> Unit,
    onSubmitManualKey: () -> Unit,
    onOpenApiKeyPage: () -> Unit
) {
    GlassBlockCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VpnKey,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.login_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.login_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (uiState.pinData != null) {
                val pin = uiState.pinData
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.pin_code_label),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = pin.pin,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 6.sp
                            )
                        )
                        val mins = uiState.pinRemainingSeconds / 60
                        val secs = uiState.pinRemainingSeconds % 60
                        Text(
                            text = stringResource(
                                R.string.pin_waiting_countdown,
                                String.format("%d:%02d", mins, secs)
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(onClick = { onOpenPinUrl(pin.userUrl) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.pin_open_browser))
                            }
                            FilledTonalButton(onClick = { onCopyPin(pin.pin) }) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_copy))
                            }
                        }
                        TextButton(onClick = onCancelPin) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }
                }
            } else {
                Button(
                    onClick = onStartPin,
                    enabled = !uiState.isPinLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uiState.isPinLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.login_with_pin))
                }
            }

            HorizontalDivider()

            TextButton(
                onClick = onToggleManual,
                modifier = Modifier.align(Alignment.Start)
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.login_manual_apikey_toggle))
            }

            AnimatedVisibility(visible = uiState.showManualApiKeyForm) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = uiState.manualApiKeyInput,
                        onValueChange = onManualKeyChanged,
                        label = { Text(stringResource(R.string.login_apikey_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSubmitManualKey,
                            enabled = uiState.manualApiKeyInput.isNotBlank() && !uiState.isManualKeyLoading,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (uiState.isManualKeyLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text(stringResource(R.string.action_sign_in))
                            }
                        }
                        OutlinedButton(onClick = onOpenApiKeyPage) {
                            Text(stringResource(R.string.login_get_apikey))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmailVerificationCard(
    message: String,
    resendable: Boolean,
    resent: Boolean,
    onResend: () -> Unit,
    onCancel: () -> Unit
) {
    GlassBlockCard(
        modifier = Modifier.fillMaxWidth(),
        highlighted = true
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.MarkEmailRead, contentDescription = null)
                Text(
                    text = stringResource(R.string.email_verif_title),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                text = message.replace(Regex("<[^>]*>"), ""),
                style = MaterialTheme.typography.bodyMedium
            )
            if (resent) {
                Text(
                    text = stringResource(R.string.email_verif_resent),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (resendable) {
                    Button(onClick = onResend) {
                        Text(stringResource(R.string.email_verif_resend))
                    }
                }
                OutlinedButton(onClick = onCancel) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    }
}

@Composable
private fun AccountProfileCard(
    user: UserInfo,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onLogoutClick: () -> Unit,
    onClearNotification: (String) -> Unit,
    onOpenFidelity: () -> Unit
) {
    GlassBlockCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.username,
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (user.email.isNotBlank()) {
                        Text(
                            text = user.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                    if (isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_refresh))
                    }
                }
                IconButton(onClick = onLogoutClick) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = stringResource(R.string.action_logout),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (statusLabel, containerColor, contentColor) = when {
                    user.isPremium -> Triple(
                        stringResource(R.string.account_status_premium),
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    user.isTrial -> Triple(
                        stringResource(R.string.account_status_trial),
                        MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    else -> Triple(
                        stringResource(R.string.account_status_free),
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(statusLabel, containerColor, contentColor)
                if (user.isSubscribed) {
                    StatusPill(
                        text = stringResource(R.string.account_auto_renew),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.account_premium_until),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (user.premiumUntil > 0L) Formatters.formatUnixDateOnly(user.premiumUntil) else "—",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stringResource(R.string.account_fidelity_points),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stars,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = user.fidelityPoints.toString(),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }

            // Fidelity points reward hint (150 points = 30 days / 1 month free Premium)
            val freeMonths = user.fidelityPoints / 150
            val freeDays = freeMonths * 30
            val pointsNeeded = (150 - (user.fidelityPoints % 150)).coerceAtLeast(1)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (freeMonths > 0) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }
                    )
                    .clickable(onClick = onOpenFidelity)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CardGiftcard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (freeMonths > 0) {
                            stringResource(R.string.account_fidelity_redeemable, freeMonths, freeDays)
                        } else {
                            stringResource(R.string.account_fidelity_progress, pointsNeeded)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (freeMonths == 0) {
                    LinearProgressIndicator(
                        progress = { (user.fidelityPoints.coerceIn(0, 150) / 150f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        FilledTonalButton(
                            onClick = onOpenFidelity,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(stringResource(R.string.account_fidelity_redeem_button))
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            if (user.remainingTrialQuota != null) {
                Text(
                    text = stringResource(
                        R.string.account_trial_quota,
                        Formatters.formatMegabytes(user.remainingTrialQuota)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (user.notifications.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = stringResource(R.string.account_notifications_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                user.notifications.forEach { code ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = code.replace('_', ' '),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onClearNotification(code) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_dismiss),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAccessCard(
    username: String,
    onCopyWebDav: () -> Unit,
    onOpenBilling: () -> Unit,
    onOpenAccountWeb: () -> Unit
) {
    GlassBlockCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.CloudQueue, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.webdav_title)) },
                supportingContent = {
                    Text(stringResource(R.string.webdav_subtitle, username))
                },
                trailingContent = {
                    IconButton(onClick = onCopyWebDav) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.action_copy))
                    }
                },
                modifier = Modifier.clickable(onClick = onCopyWebDav)
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.CreditCard, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.account_billing_title)) },
                supportingContent = { Text(stringResource(R.string.account_billing_subtitle)) },
                trailingContent = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOpenBilling)
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.account_web_settings_title)) },
                supportingContent = { Text(stringResource(R.string.account_web_settings_subtitle)) },
                trailingContent = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOpenAccountWeb)
            )
        }
    }
}

@Composable
private fun AppearanceSettingsCard(
    settings: AppSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentColorChange: (AppAccentColor) -> Unit,
    onGlassDesignChange: (Boolean) -> Unit,
    onShowNavLabelsChange: (Boolean) -> Unit
) {
    GlassBlockCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = stringResource(R.string.settings_appearance_title),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            val modes = ThemeMode.entries
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size)
                    ) {
                        Text(
                            text = when (mode) {
                                ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                                ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                                ThemeMode.DARK -> stringResource(R.string.theme_dark)
                            },
                            maxLines = 1
                        )
                    }
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_accent_color),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = stringResource(R.string.settings_accent_color_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val availableColors = remember {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        AppAccentColor.entries
                    } else {
                        AppAccentColor.entries.filter { it != AppAccentColor.DYNAMIC }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    availableColors.forEach { accent ->
                        val selected = settings.accentColor == accent
                        val swatchColor = if (accent == AppAccentColor.DYNAMIC) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            accentPreviewColor(accent)
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onAccentColorChange(accent) }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                width = 2.5.dp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                shape = CircleShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else if (accent == AppAccentColor.DYNAMIC) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = accentColorLabel(accent),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_glass_design),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = stringResource(R.string.settings_glass_design_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.glassDesign,
                    onCheckedChange = onGlassDesignChange
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_nav_labels),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = stringResource(R.string.settings_nav_labels_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.showNavLabels,
                    onCheckedChange = onShowNavLabelsChange
                )
            }
        }
    }
}

@Composable
private fun accentColorLabel(color: AppAccentColor): String = when (color) {
    AppAccentColor.DYNAMIC -> stringResource(R.string.accent_color_dynamic)
    AppAccentColor.BLUE -> stringResource(R.string.accent_color_blue)
    AppAccentColor.EMERALD -> stringResource(R.string.accent_color_emerald)
    AppAccentColor.PURPLE -> stringResource(R.string.accent_color_purple)
    AppAccentColor.TEAL -> stringResource(R.string.accent_color_teal)
    AppAccentColor.AMBER -> stringResource(R.string.accent_color_amber)
    AppAccentColor.ROSE -> stringResource(R.string.accent_color_rose)
}

@Composable
private fun BehaviorSettingsCard(
    settings: AppSettings,
    onPlayerClick: () -> Unit,
    onDownloaderClick: () -> Unit,
    onClipboardChange: (Boolean) -> Unit,
    onMagnetNotificationsChange: (Boolean) -> Unit,
    onOpenLanguageSettings: () -> Unit
) {
    GlassBlockCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.settings_default_player)) },
                supportingContent = { Text(playerLabel(settings.playerPreference)) },
                modifier = Modifier.clickable(onClick = onPlayerClick)
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.Download, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.settings_default_downloader)) },
                supportingContent = { Text(downloaderLabel(settings.downloaderPreference)) },
                modifier = Modifier.clickable(onClick = onDownloaderClick)
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.settings_clipboard_detect)) },
                supportingContent = { Text(stringResource(R.string.settings_clipboard_detect_desc)) },
                trailingContent = {
                    Switch(
                        checked = settings.clipboardDetection,
                        onCheckedChange = onClipboardChange
                    )
                }
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.settings_magnet_notifications)) },
                supportingContent = { Text(stringResource(R.string.settings_magnet_notifications_desc)) },
                trailingContent = {
                    Switch(
                        checked = settings.magnetNotifications,
                        onCheckedChange = onMagnetNotificationsChange
                    )
                }
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Rounded.Language, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.settings_language)) },
                    supportingContent = { Text(stringResource(R.string.settings_language_desc)) },
                    trailingContent = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                    modifier = Modifier.clickable(onClick = onOpenLanguageSettings)
                )
            }
        }
    }
}

@Composable
private fun <T> SelectionDialog(
    title: String,
    options: List<T>,
    selected: T,
    labelFor: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = option == selected,
                            onClick = { onSelect(option) }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = labelFor(option),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
fun playerLabel(pref: PlayerPreference): String = when (pref) {
    PlayerPreference.INTERNAL_MEDIA3 -> stringResource(R.string.player_internal_media3)
    PlayerPreference.EXTERNAL_CHOOSER -> stringResource(R.string.player_external_chooser)
    PlayerPreference.VLC -> "VLC"
    PlayerPreference.MPV -> "MPV"
    PlayerPreference.MX_PLAYER -> "MX Player"
}

@Composable
fun downloaderLabel(pref: DownloaderPreference): String = when (pref) {
    DownloaderPreference.SYSTEM_DOWNLOAD_MANAGER -> stringResource(R.string.downloader_system)
    DownloaderPreference.EXTERNAL_CHOOSER -> stringResource(R.string.downloader_external_chooser)
    DownloaderPreference.IDM -> "1DM / 1DM+"
    DownloaderPreference.ADM -> "ADM"
    DownloaderPreference.MY_JDOWNLOADER -> stringResource(R.string.downloader_my_jdownloader)
}

@Composable
private fun UpdateSettingsCard(
    settings: AppSettings,
    onAutoUpdateChange: (Boolean) -> Unit,
    onIncludePrereleasesChange: (Boolean) -> Unit,
    onCheckNow: () -> Unit
) {
    GlassBlockCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = {
                    Icon(
                        Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = { Text(stringResource(R.string.settings_update_check_now)) },
                supportingContent = {
                    Text(stringResource(R.string.update_installed, BuildConfig.VERSION_NAME))
                },
                trailingContent = {
                    FilledTonalButton(onClick = onCheckNow) {
                        Text(stringResource(R.string.settings_update_check_button))
                    }
                },
                modifier = Modifier.clickable(onClick = onCheckNow)
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.settings_auto_update)) },
                supportingContent = { Text(stringResource(R.string.settings_auto_update_desc)) },
                trailingContent = {
                    Switch(
                        checked = settings.autoUpdateCheck,
                        onCheckedChange = onAutoUpdateChange
                    )
                }
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.Science, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.settings_include_prereleases)) },
                supportingContent = { Text(stringResource(R.string.settings_include_prereleases_desc)) },
                trailingContent = {
                    Switch(
                        checked = settings.includePrereleases,
                        onCheckedChange = onIncludePrereleasesChange
                    )
                }
            )
        }
    }
}
