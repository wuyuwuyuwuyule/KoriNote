package org.yangdai.kori.presentation.component.setting.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.cancel
import kori.composeapp.generated.resources.cloud_sync
import kori.composeapp.generated.resources.cloud_sync_configure
import kori.composeapp.generated.resources.cloud_sync_provider_switch_note
import kori.composeapp.generated.resources.cloud_sync_settings_btn
import kori.composeapp.generated.resources.github_branch_label
import kori.composeapp.generated.resources.github_pat_tip
import kori.composeapp.generated.resources.github_remote_dir_label
import kori.composeapp.generated.resources.github_repo_label
import kori.composeapp.generated.resources.github_sync_desc
import kori.composeapp.generated.resources.github_sync_title
import kori.composeapp.generated.resources.github_token_label
import kori.composeapp.generated.resources.onedrive_azure_tip
import kori.composeapp.generated.resources.onedrive_client_id_label
import kori.composeapp.generated.resources.onedrive_not_signed_in
import kori.composeapp.generated.resources.onedrive_reauth
import kori.composeapp.generated.resources.onedrive_redirect_uri_label
import kori.composeapp.generated.resources.onedrive_remote_dir_label
import kori.composeapp.generated.resources.onedrive_sign_in
import kori.composeapp.generated.resources.onedrive_sign_out
import kori.composeapp.generated.resources.onedrive_signed_in_as
import kori.composeapp.generated.resources.onedrive_signing_in
import kori.composeapp.generated.resources.onedrive_sync_desc
import kori.composeapp.generated.resources.onedrive_sync_title
import kori.composeapp.generated.resources.webdav_auto_sync
import kori.composeapp.generated.resources.webdav_auto_sync_desc
import kori.composeapp.generated.resources.webdav_conflict_note
import kori.composeapp.generated.resources.webdav_disabled
import kori.composeapp.generated.resources.webdav_enabled
import kori.composeapp.generated.resources.webdav_jianguoyun_tip
import kori.composeapp.generated.resources.webdav_last_sync
import kori.composeapp.generated.resources.webdav_never_synced
import kori.composeapp.generated.resources.webdav_not_configured
import kori.composeapp.generated.resources.webdav_password
import kori.composeapp.generated.resources.webdav_preset_alist
import kori.composeapp.generated.resources.webdav_preset_custom
import kori.composeapp.generated.resources.webdav_preset_jianguoyun
import kori.composeapp.generated.resources.webdav_reconcile_all
import kori.composeapp.generated.resources.webdav_reconcile_confirm
import kori.composeapp.generated.resources.webdav_remote_dir
import kori.composeapp.generated.resources.webdav_save_and_enable
import kori.composeapp.generated.resources.webdav_server_url
import kori.composeapp.generated.resources.webdav_sync
import kori.composeapp.generated.resources.webdav_sync_desc
import kori.composeapp.generated.resources.webdav_sync_now
import kori.composeapp.generated.resources.webdav_syncing
import kori.composeapp.generated.resources.webdav_test_connection
import kori.composeapp.generated.resources.webdav_testing
import kori.composeapp.generated.resources.webdav_username
import kori.composeapp.generated.resources.webdav_waiting_wifi
import kori.composeapp.generated.resources.webdav_wifi_only
import kori.composeapp.generated.resources.webdav_wifi_only_desc
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.sync.CloudSyncConfig
import org.yangdai.kori.data.sync.CloudSyncProvider
import org.yangdai.kori.data.sync.GitHubSyncConfig
import org.yangdai.kori.data.sync.OneDriveSyncConfig
import org.yangdai.kori.data.sync.SyncStatus
import org.yangdai.kori.data.sync.SyncUiState
import org.yangdai.kori.data.sync.WebDavConfig
import org.yangdai.kori.presentation.component.dialog.WarningDialog
import org.yangdai.kori.presentation.screen.main.MainViewModel
import org.yangdai.kori.presentation.util.clipEntryOf
import kotlin.time.Clock
import kotlin.time.Instant

fun formatSyncRelativeTime(iso: String): String {
    if (iso.isBlank()) return ""
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val tz = TimeZone.currentSystemDefault()
    val now = Clock.System.now().toLocalDateTime(tz)
    val dt = instant.toLocalDateTime(tz)
    val hhmm = "${dt.time.hour.toString().padStart(2, '0')}:${dt.time.minute.toString().padStart(2, '0')}"
    val nowParts = now.date.toString().split("-")
    val dtParts = dt.date.toString().split("-")
    return when {
        dt.date == now.date -> "今天 $hhmm"
        nowParts.size == 3 && dtParts.size == 3 && dtParts[0] == nowParts[0] -> "${dtParts[1]}-${dtParts[2]} $hhmm"
        else -> "${dt.date} $hhmm"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudSyncSection(mainViewModel: MainViewModel) {
    if (!mainViewModel.isCloudSyncSupported) return

    val config by mainViewModel.cloudSyncConfig.collectAsStateWithLifecycle()
    val syncState by mainViewModel.cloudSyncState.collectAsStateWithLifecycle()

    var editingProvider by remember { mutableStateOf<CloudSyncProvider?>(null) }
    var showReconcileConfirm by remember { mutableStateOf(false) }

    val isSyncing = syncState.status == SyncStatus.SYNCING
    val activeProvider = config.activeProvider

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row: icon + title + status badge + enable switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val headerIcon = when {
                    !config.isConfigured -> Icons.Outlined.CloudOff
                    syncState.status == SyncStatus.ERROR -> Icons.Outlined.ErrorOutline
                    syncState.status == SyncStatus.WAITING_WIFI -> Icons.Outlined.Wifi
                    syncState.status == SyncStatus.SUCCESS -> Icons.Outlined.CloudDone
                    else -> Icons.Outlined.CloudSync
                }
                val iconTint = when {
                    syncState.status == SyncStatus.ERROR -> MaterialTheme.colorScheme.error
                    config.isReadyToSync -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Icon(
                    imageVector = headerIcon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.cloud_sync),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val badgeText = when {
                            !config.isConfigured -> stringResource(Res.string.webdav_not_configured)
                            isSyncing -> stringResource(Res.string.webdav_syncing)
                            syncState.status == SyncStatus.WAITING_WIFI -> stringResource(Res.string.webdav_waiting_wifi)
                            config.enabled -> stringResource(Res.string.webdav_enabled)
                            else -> stringResource(Res.string.webdav_disabled)
                        }
                        val badgeBg = when {
                            syncState.status == SyncStatus.ERROR -> MaterialTheme.colorScheme.errorContainer
                            config.isReadyToSync -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                        val badgeFg = when {
                            syncState.status == SyncStatus.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                            config.isReadyToSync -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeBg
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    val descText = if (config.isConfigured) {
                        config.activeTargetDisplay
                    } else {
                        when (activeProvider) {
                            CloudSyncProvider.WEBDAV -> stringResource(Res.string.webdav_sync_desc)
                            CloudSyncProvider.GITHUB -> stringResource(Res.string.github_sync_desc)
                            CloudSyncProvider.ONEDRIVE -> stringResource(Res.string.onedrive_sync_desc)
                        }
                    }
                    Text(
                        text = descText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (config.isConfigured) {
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = { mainViewModel.setCloudSyncEnabled(it) }
                    )
                }
            }

            // Single-active provider selector row (WebDAV / GitHub; OneDrive hidden in UI while kept dormant)
            val visibleProviders = remember { CloudSyncProvider.visibleEntries }
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                visibleProviders.forEachIndexed { index, provider ->
                    val selected = activeProvider == provider
                    SegmentedButton(
                        selected = selected,
                        enabled = !isSyncing,
                        onClick = { mainViewModel.selectCloudSyncProvider(provider) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = visibleProviders.size
                        ),
                        icon = { SegmentedButtonDefaults.Icon(active = selected) },
                        label = {
                            Text(
                                text = provider.displayName,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            // Live syncing progress
            AnimatedVisibility(visible = isSyncing) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    if (syncState.stageMessage.isNotBlank()) {
                        Text(
                            text = syncState.stageMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Error banner
            if (!syncState.lastError.isNullOrBlank() && !isSyncing) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = syncState.lastError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Last sync status line
            if (config.isConfigured && !isSyncing) {
                val timeLabel = formatSyncRelativeTime(syncState.lastSyncTimeIso)
                    .ifBlank { stringResource(Res.string.webdav_never_synced) }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(Res.string.webdav_last_sync, timeLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (syncState.lastSummary.isNotBlank()) {
                        Text(
                            text = syncState.lastSummary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                        )
                    }
                }
            }

            // Action buttons row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (config.isConfigured) {
                    Button(
                        onClick = { mainViewModel.syncCloudNow() },
                        enabled = !isSyncing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isSyncing) Res.string.webdav_syncing else Res.string.webdav_sync_now
                            )
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            mainViewModel.clearCloudSyncTestResult()
                            mainViewModel.clearOneDriveAuthError()
                            editingProvider = activeProvider
                        },
                        enabled = !isSyncing
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.cloud_sync_settings_btn))
                    }
                } else {
                    FilledTonalButton(
                        onClick = {
                            mainViewModel.clearCloudSyncTestResult()
                            mainViewModel.clearOneDriveAuthError()
                            editingProvider = activeProvider
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudSync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.cloud_sync_configure, activeProvider.displayName))
                    }
                }
            }

            // Auto-sync & Wi-Fi-only toggles when configured
            if (config.isConfigured) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(Res.string.webdav_auto_sync),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(Res.string.webdav_auto_sync_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = config.autoSyncEnabled,
                        enabled = config.enabled,
                        onCheckedChange = { mainViewModel.setCloudAutoSync(it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(Res.string.webdav_wifi_only),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(Res.string.webdav_wifi_only_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = config.wifiOnly,
                        enabled = config.enabled,
                        onCheckedChange = { mainViewModel.setCloudWifiOnly(it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.webdav_conflict_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        enabled = !isSyncing,
                        onClick = { showReconcileConfirm = true }
                    ) {
                        Text(
                            text = stringResource(Res.string.webdav_reconcile_all),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(Res.string.cloud_sync_provider_switch_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
            }
        }
    }

    when (editingProvider) {
        CloudSyncProvider.WEBDAV -> {
            WebDavConfigDialog(
                baseConfig = config,
                syncState = syncState,
                onTestConnection = { candidate -> mainViewModel.testCloudSyncConnection(candidate) },
                onClearTestResult = { mainViewModel.clearCloudSyncTestResult() },
                onDismissRequest = {
                    mainViewModel.clearCloudSyncTestResult()
                    editingProvider = null
                },
                onSave = { updated ->
                    mainViewModel.saveWebDavConfig(updated) {
                        mainViewModel.syncCloudNow()
                    }
                    editingProvider = null
                }
            )
        }

        CloudSyncProvider.GITHUB -> {
            GitHubConfigDialog(
                baseConfig = config,
                syncState = syncState,
                onTestConnection = { candidate -> mainViewModel.testCloudSyncConnection(candidate) },
                onClearTestResult = { mainViewModel.clearCloudSyncTestResult() },
                onDismissRequest = {
                    mainViewModel.clearCloudSyncTestResult()
                    editingProvider = null
                },
                onSave = { updated ->
                    mainViewModel.saveGitHubConfig(updated) {
                        mainViewModel.syncCloudNow()
                    }
                    editingProvider = null
                }
            )
        }

        CloudSyncProvider.ONEDRIVE -> {
            OneDriveConfigDialog(
                baseConfig = config,
                defaultClientId = mainViewModel.defaultOneDriveClientId,
                syncState = syncState,
                onSignIn = { clientId, remoteDir ->
                    mainViewModel.signInOneDrive(clientId, remoteDir)
                },
                onCancelSignIn = { mainViewModel.cancelOneDriveSignIn() },
                onSignOut = { mainViewModel.signOutOneDrive() },
                onClearAuthError = { mainViewModel.clearOneDriveAuthError() },
                onTestConnection = { candidate -> mainViewModel.testCloudSyncConnection(candidate) },
                onClearTestResult = { mainViewModel.clearCloudSyncTestResult() },
                onDismissRequest = {
                    mainViewModel.cancelOneDriveSignIn()
                    mainViewModel.clearCloudSyncTestResult()
                    mainViewModel.clearOneDriveAuthError()
                    editingProvider = null
                },
                onSave = { updated ->
                    mainViewModel.saveOneDriveConfig(updated) {
                        mainViewModel.syncCloudNow()
                    }
                    editingProvider = null
                }
            )
        }

        null -> Unit
    }

    if (showReconcileConfirm) {
        WarningDialog(
            message = stringResource(Res.string.webdav_reconcile_confirm),
            onDismissRequest = { showReconcileConfirm = false },
            onConfirm = {
                showReconcileConfirm = false
                mainViewModel.resetCloudSyncBaselinesAndSync()
            }
        )
    }
}

@Composable
private fun TestConnectionSection(
    syncState: SyncUiState,
    canTest: Boolean,
    onTestClick: () -> Unit
) {
    OutlinedButton(
        onClick = onTestClick,
        enabled = !syncState.isTestingConnection && canTest,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (syncState.isTestingConnection) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.webdav_testing))
        } else {
            Text(stringResource(Res.string.webdav_test_connection))
        }
    }

    syncState.testConnectionResult?.let { result ->
        val isOk = result.isSuccess
        val message = if (isOk) {
            result.getOrNull().orEmpty()
        } else {
            result.exceptionOrNull()?.message ?: "连接测试失败"
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isOk) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isOk) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = if (isOk) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOk) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                )
            }
        }
    }
}

private enum class WebDavPreset {
    JIANGUOYUN,
    ALIST,
    CUSTOM
}

@Composable
private fun WebDavConfigDialog(
    baseConfig: CloudSyncConfig,
    syncState: SyncUiState,
    onTestConnection: (CloudSyncConfig) -> Unit,
    onClearTestResult: () -> Unit,
    onDismissRequest: () -> Unit,
    onSave: (WebDavConfig) -> Unit
) {
    val initial = baseConfig.webDav
    var serverUrl by remember {
        mutableStateOf(initial.serverUrl.ifBlank { WebDavConfig.JIANGUOYUN_URL })
    }
    var remoteDir by remember {
        mutableStateOf(initial.remoteDir.ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR })
    }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var passwordVisible by remember { mutableStateOf(false) }

    var selectedPreset by remember {
        mutableStateOf(
            when {
                serverUrl.contains("jianguoyun.com", ignoreCase = true) -> WebDavPreset.JIANGUOYUN
                serverUrl.contains("/dav", ignoreCase = true) && serverUrl.isNotBlank() &&
                    !serverUrl.contains("jianguoyun.com", ignoreCase = true) -> WebDavPreset.ALIST
                else -> WebDavPreset.CUSTOM
            }
        )
    }

    LaunchedEffect(serverUrl, remoteDir, username, password) {
        if (syncState.testConnectionResult != null) {
            onClearTestResult()
        }
    }

    val webDavCandidate = WebDavConfig(
        serverUrl = serverUrl.trim(),
        remoteDir = remoteDir.trim().ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR },
        username = username.trim(),
        password = password
    )
    val fullCandidate = baseConfig.copy(
        activeProvider = CloudSyncProvider.WEBDAV,
        enabled = true,
        webDav = webDavCandidate
    )

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(Res.string.webdav_sync)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedPreset == WebDavPreset.JIANGUOYUN,
                        onClick = {
                            selectedPreset = WebDavPreset.JIANGUOYUN
                            serverUrl = WebDavConfig.JIANGUOYUN_URL
                        },
                        label = { Text(stringResource(Res.string.webdav_preset_jianguoyun)) }
                    )
                    FilterChip(
                        selected = selectedPreset == WebDavPreset.ALIST,
                        onClick = {
                            selectedPreset = WebDavPreset.ALIST
                            if (serverUrl == WebDavConfig.JIANGUOYUN_URL || serverUrl.isBlank()) {
                                serverUrl = "https://your-domain/dav/"
                            }
                        },
                        label = { Text(stringResource(Res.string.webdav_preset_alist)) }
                    )
                    FilterChip(
                        selected = selectedPreset == WebDavPreset.CUSTOM,
                        onClick = {
                            selectedPreset = WebDavPreset.CUSTOM
                            if (serverUrl == WebDavConfig.JIANGUOYUN_URL) {
                                serverUrl = "https://"
                            }
                        },
                        label = { Text(stringResource(Res.string.webdav_preset_custom)) }
                    )
                }

                if (selectedPreset == WebDavPreset.JIANGUOYUN) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(Res.string.webdav_jianguoyun_tip),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text(stringResource(Res.string.webdav_server_url)) },
                    placeholder = { Text("https://dav.jianguoyun.com/dav/") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = remoteDir,
                    onValueChange = { remoteDir = it },
                    label = { Text(stringResource(Res.string.webdav_remote_dir)) },
                    placeholder = { Text(WebDavConfig.DEFAULT_REMOTE_DIR) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(Res.string.webdav_username)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(Res.string.webdav_password)) },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                TestConnectionSection(
                    syncState = syncState,
                    canTest = webDavCandidate.isConfigured,
                    onTestClick = { onTestConnection(fullCandidate) }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(Res.string.cancel))
            }
        },
        confirmButton = {
            Button(
                enabled = webDavCandidate.isConfigured && !syncState.isTestingConnection,
                onClick = { onSave(webDavCandidate) }
            ) {
                Text(stringResource(Res.string.webdav_save_and_enable))
            }
        }
    )
}

@Composable
private fun GitHubConfigDialog(
    baseConfig: CloudSyncConfig,
    syncState: SyncUiState,
    onTestConnection: (CloudSyncConfig) -> Unit,
    onClearTestResult: () -> Unit,
    onDismissRequest: () -> Unit,
    onSave: (GitHubSyncConfig) -> Unit
) {
    val initial = baseConfig.gitHub
    var repository by remember { mutableStateOf(initial.repository) }
    var branch by remember {
        mutableStateOf(initial.branch.ifBlank { GitHubSyncConfig.DEFAULT_BRANCH })
    }
    var remoteDir by remember { mutableStateOf(initial.remoteDir) }
    var token by remember { mutableStateOf(initial.token) }
    var tokenVisible by remember { mutableStateOf(false) }

    LaunchedEffect(repository, branch, remoteDir, token) {
        if (syncState.testConnectionResult != null) {
            onClearTestResult()
        }
    }

    val gitHubCandidate = GitHubSyncConfig(
        repository = repository.trim(),
        branch = branch.trim().ifBlank { GitHubSyncConfig.DEFAULT_BRANCH },
        remoteDir = remoteDir.trim(),
        token = token.trim()
    )
    val fullCandidate = baseConfig.copy(
        activeProvider = CloudSyncProvider.GITHUB,
        enabled = true,
        gitHub = gitHubCandidate
    )

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(Res.string.github_sync_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(Res.string.github_pat_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }

                OutlinedTextField(
                    value = repository,
                    onValueChange = { repository = it },
                    label = { Text(stringResource(Res.string.github_repo_label)) },
                    placeholder = { Text("username/korinote-sync") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = branch,
                        onValueChange = { branch = it },
                        label = { Text(stringResource(Res.string.github_branch_label)) },
                        placeholder = { Text(GitHubSyncConfig.DEFAULT_BRANCH) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = remoteDir,
                        onValueChange = { remoteDir = it },
                        label = { Text(stringResource(Res.string.github_remote_dir_label)) },
                        placeholder = { Text(GitHubSyncConfig.DEFAULT_REMOTE_DIR) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(stringResource(Res.string.github_token_label)) },
                    placeholder = { Text("github_pat_…") },
                    singleLine = true,
                    visualTransformation = if (tokenVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { tokenVisible = !tokenVisible }) {
                            Icon(
                                imageVector = if (tokenVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                TestConnectionSection(
                    syncState = syncState,
                    canTest = gitHubCandidate.isConfigured,
                    onTestClick = { onTestConnection(fullCandidate) }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(Res.string.cancel))
            }
        },
        confirmButton = {
            Button(
                enabled = gitHubCandidate.isConfigured && !syncState.isTestingConnection,
                onClick = { onSave(gitHubCandidate) }
            ) {
                Text(stringResource(Res.string.webdav_save_and_enable))
            }
        }
    )
}

@Composable
private fun OneDriveConfigDialog(
    baseConfig: CloudSyncConfig,
    defaultClientId: String,
    syncState: SyncUiState,
    onSignIn: (clientId: String, remoteDir: String) -> Unit,
    onCancelSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onClearAuthError: () -> Unit,
    onTestConnection: (CloudSyncConfig) -> Unit,
    onClearTestResult: () -> Unit,
    onDismissRequest: () -> Unit,
    onSave: (OneDriveSyncConfig) -> Unit
) {
    val liveOneDrive = baseConfig.oneDrive
    var clientId by remember {
        mutableStateOf(liveOneDrive.clientId.ifBlank { defaultClientId })
    }
    var remoteDir by remember {
        mutableStateOf(liveOneDrive.remoteDir.ifBlank { OneDriveSyncConfig.DEFAULT_REMOTE_DIR })
    }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copiedRedirect by remember { mutableStateOf(false) }

    LaunchedEffect(clientId, remoteDir) {
        if (syncState.testConnectionResult != null) {
            onClearTestResult()
        }
        if (syncState.oneDriveAuthError != null) {
            onClearAuthError()
        }
    }

    val oneDriveCandidate = liveOneDrive.copy(
        clientId = clientId.trim(),
        remoteDir = remoteDir.trim()
    )
    val fullCandidate = baseConfig.copy(
        activeProvider = CloudSyncProvider.ONEDRIVE,
        enabled = true,
        oneDrive = oneDriveCandidate
    )

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(Res.string.onedrive_sync_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(Res.string.onedrive_azure_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }

                // Copyable Redirect URI for easy Azure Portal setup
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(Res.string.onedrive_redirect_uri_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = OneDriveSyncConfig.REDIRECT_URI,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    clipboard.setClipEntry(clipEntryOf(OneDriveSyncConfig.REDIRECT_URI))
                                    copiedRedirect = true
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (copiedRedirect) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = clientId,
                    onValueChange = { clientId = it },
                    label = { Text(stringResource(Res.string.onedrive_client_id_label)) },
                    placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = remoteDir,
                    onValueChange = { remoteDir = it },
                    label = { Text(stringResource(Res.string.onedrive_remote_dir_label)) },
                    placeholder = { Text(OneDriveSyncConfig.DEFAULT_REMOTE_DIR) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Microsoft OAuth 2.0 Sign-In status card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (liveOneDrive.isSignedIn) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.fillMaxWidth()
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
                                imageVector = if (liveOneDrive.isSignedIn) {
                                    Icons.Outlined.CheckCircle
                                } else {
                                    Icons.Outlined.CloudOff
                                },
                                contentDescription = null,
                                tint = if (liveOneDrive.isSignedIn) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (liveOneDrive.isSignedIn) {
                                    stringResource(
                                        Res.string.onedrive_signed_in_as,
                                        liveOneDrive.accountEmail.ifBlank { "Microsoft 账号" }
                                    )
                                } else {
                                    stringResource(Res.string.onedrive_not_signed_in)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (syncState.isSigningInOneDrive) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = stringResource(Res.string.onedrive_signing_in),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onCancelSignIn) {
                                    Text(stringResource(Res.string.cancel))
                                }
                            }
                        } else if (liveOneDrive.isSignedIn) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onSignIn(clientId, remoteDir) },
                                    enabled = clientId.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.onedrive_reauth),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(onClick = onSignOut) {
                                    Icon(
                                        imageVector = Icons.Outlined.Logout,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(Res.string.onedrive_sign_out))
                                }
                            }
                        } else {
                            FilledTonalButton(
                                onClick = { onSignIn(clientId, remoteDir) },
                                enabled = clientId.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.onedrive_sign_in))
                            }
                        }
                    }
                }

                if (!syncState.oneDriveAuthError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = syncState.oneDriveAuthError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                TestConnectionSection(
                    syncState = syncState,
                    canTest = oneDriveCandidate.isConfigured && !syncState.isSigningInOneDrive,
                    onTestClick = { onTestConnection(fullCandidate) }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(Res.string.cancel))
            }
        },
        confirmButton = {
            Button(
                enabled = oneDriveCandidate.isConfigured &&
                    !syncState.isTestingConnection &&
                    !syncState.isSigningInOneDrive,
                onClick = { onSave(oneDriveCandidate) }
            ) {
                Text(stringResource(Res.string.webdav_save_and_enable))
            }
        }
    )
}
