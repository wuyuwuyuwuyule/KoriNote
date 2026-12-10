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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.cancel
import kori.composeapp.generated.resources.webdav_auto_sync
import kori.composeapp.generated.resources.webdav_auto_sync_desc
import kori.composeapp.generated.resources.webdav_configure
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
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.sync.SyncStatus
import org.yangdai.kori.data.sync.SyncUiState
import org.yangdai.kori.data.sync.WebDavConfig
import org.yangdai.kori.presentation.component.dialog.WarningDialog
import org.yangdai.kori.presentation.screen.main.MainViewModel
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

@Composable
fun WebDavSyncSection(mainViewModel: MainViewModel) {
    if (!mainViewModel.isWebDavSupported) return

    val config by mainViewModel.webDavConfig.collectAsStateWithLifecycle()
    val syncState by mainViewModel.webDavSyncState.collectAsStateWithLifecycle()

    var showConfigDialog by remember { mutableStateOf(false) }
    var showReconcileConfirm by remember { mutableStateOf(false) }

    val isSyncing = syncState.status == SyncStatus.SYNCING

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
                            text = stringResource(Res.string.webdav_sync),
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
                    Text(
                        text = if (config.isConfigured) {
                            "${config.normalizedServerUrl}/${config.normalizedRemoteDir}"
                        } else {
                            stringResource(Res.string.webdav_sync_desc)
                        },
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
                        onCheckedChange = { mainViewModel.setWebDavEnabled(it) }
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
                        onClick = { mainViewModel.syncWebDavNow() },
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
                            mainViewModel.clearWebDavTestResult()
                            showConfigDialog = true
                        },
                        enabled = !isSyncing
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.webdav_configure))
                    }
                } else {
                    FilledTonalButton(
                        onClick = {
                            mainViewModel.clearWebDavTestResult()
                            showConfigDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudSync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.webdav_configure))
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
                        onCheckedChange = { mainViewModel.setWebDavAutoSync(it) }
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
                        onCheckedChange = { mainViewModel.setWebDavWifiOnly(it) }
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
            }
        }
    }

    if (showConfigDialog) {
        WebDavConfigDialog(
            initialConfig = config,
            syncState = syncState,
            onTestConnection = { candidate -> mainViewModel.testWebDavConnection(candidate) },
            onClearTestResult = { mainViewModel.clearWebDavTestResult() },
            onDismissRequest = {
                mainViewModel.clearWebDavTestResult()
                showConfigDialog = false
            },
            onSave = { updated ->
                mainViewModel.saveWebDavConfig(updated.copy(enabled = true)) {
                    mainViewModel.syncWebDavNow()
                }
                showConfigDialog = false
            }
        )
    }

    if (showReconcileConfirm) {
        WarningDialog(
            message = stringResource(Res.string.webdav_reconcile_confirm),
            onDismissRequest = { showReconcileConfirm = false },
            onConfirm = {
                showReconcileConfirm = false
                mainViewModel.resetWebDavBaselinesAndSync()
            }
        )
    }
}

private enum class WebDavPreset {
    JIANGUOYUN,
    ALIST,
    CUSTOM
}

@Composable
private fun WebDavConfigDialog(
    initialConfig: WebDavConfig,
    syncState: SyncUiState,
    onTestConnection: (WebDavConfig) -> Unit,
    onClearTestResult: () -> Unit,
    onDismissRequest: () -> Unit,
    onSave: (WebDavConfig) -> Unit
) {
    var serverUrl by remember {
        mutableStateOf(
            initialConfig.serverUrl.ifBlank { WebDavConfig.JIANGUOYUN_URL }
        )
    }
    var remoteDir by remember {
        mutableStateOf(
            initialConfig.remoteDir.ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR }
        )
    }
    var username by remember { mutableStateOf(initialConfig.username) }
    var password by remember { mutableStateOf(initialConfig.password) }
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

    val candidate = WebDavConfig(
        enabled = true,
        serverUrl = serverUrl.trim(),
        remoteDir = remoteDir.trim().ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR },
        username = username.trim(),
        password = password,
        autoSyncEnabled = initialConfig.autoSyncEnabled,
        wifiOnly = initialConfig.wifiOnly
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
                // Quick server presets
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

                // Test connection button + inline feedback
                OutlinedButton(
                    onClick = { onTestConnection(candidate) },
                    enabled = !syncState.isTestingConnection && candidate.isConfigured,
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
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(Res.string.cancel))
            }
        },
        confirmButton = {
            Button(
                enabled = candidate.isConfigured && !syncState.isTestingConnection,
                onClick = { onSave(candidate) }
            ) {
                Text(stringResource(Res.string.webdav_save_and_enable))
            }
        }
    )
}
