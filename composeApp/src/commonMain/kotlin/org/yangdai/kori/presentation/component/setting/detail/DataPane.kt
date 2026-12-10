package org.yangdai.kori.presentation.component.setting.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kfile.BackupPackageExporter
import kfile.BackupPackagePicker
import kfile.JsonPicker
import kfile.PlatformFilesPicker
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.backup
import kori.composeapp.generated.resources.backup_description
import kori.composeapp.generated.resources.backup_json_24px
import kori.composeapp.generated.resources.import_files
import kori.composeapp.generated.resources.import_files_description
import kori.composeapp.generated.resources.import_text_files_24px
import kori.composeapp.generated.resources.migrate_from_open_note
import kori.composeapp.generated.resources.reset_database
import kori.composeapp.generated.resources.reset_database_description
import kori.composeapp.generated.resources.reset_database_warning
import kori.composeapp.generated.resources.restore_description
import kori.composeapp.generated.resources.restore_from_backup
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.presentation.component.dialog.FoldersDialog
import org.yangdai.kori.presentation.component.dialog.WarningDialog
import org.yangdai.kori.presentation.component.setting.DetailPaneItem
import org.yangdai.kori.presentation.screen.main.MainViewModel

@Composable
fun DataPane(mainViewModel: MainViewModel) {

    val foldersWithNoteCounts by mainViewModel.foldersWithNoteCounts.collectAsStateWithLifecycle()
    var showWarningDialog by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var launchFilesPicker by remember { mutableStateOf(false) }
    var launchBackupExporter by remember { mutableStateOf(false) }
    var launchBackupPicker by remember { mutableStateOf(false) }
    var launchOpenNoteJsonPicker by remember { mutableStateOf(false) }
    var selectFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var backupJson by remember { mutableStateOf<String?>(null) }
    var backupMediaPaths by remember { mutableStateOf<List<String>>(emptyList()) }

    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {

        WebDavSyncSection(mainViewModel = mainViewModel)

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        DetailPaneItem(
            modifier = Modifier.padding(bottom = 8.dp),
            title = stringResource(Res.string.import_files),
            description = stringResource(Res.string.import_files_description),
            icon = painterResource(Res.drawable.import_text_files_24px),
            onClick = { showFolderDialog = true }
        )

        DetailPaneItem(
            modifier = Modifier.padding(bottom = 8.dp),
            title = stringResource(Res.string.backup),
            description = stringResource(Res.string.backup_description),
            icon = painterResource(Res.drawable.backup_json_24px),
            onClick = {
                mainViewModel.createBackupPackage { payload ->
                    backupJson = payload.json
                    backupMediaPaths = payload.mediaRelativePaths
                    launchBackupExporter = true
                }
            }
        )

        DetailPaneItem(
            modifier = Modifier.padding(bottom = 8.dp),
            title = stringResource(Res.string.restore_from_backup),
            description = stringResource(Res.string.restore_description),
            icon = Icons.Outlined.Restore,
            onClick = { launchBackupPicker = true }
        )

        DetailPaneItem(
            title = stringResource(Res.string.reset_database),
            description = stringResource(Res.string.reset_database_description),
            icon = Icons.Outlined.CleaningServices,
            colors = ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(
                    alpha = 0.6f
                )
            ),
            onClick = { showWarningDialog = true }
        )

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        DetailPaneItem(
            title = stringResource(Res.string.migrate_from_open_note),
            icon = Icons.Outlined.Restore,
            onClick = { launchOpenNoteJsonPicker = true }
        )

        Spacer(Modifier.height(16.dp))
    }

    if (showFolderDialog)
        FoldersDialog(
            oFolderId = null,
            foldersWithNoteCounts = foldersWithNoteCounts,
            onDismissRequest = { showFolderDialog = false },
            onSelect = { folderId ->
                selectFolderId = folderId
                showFolderDialog = false
                launchFilesPicker = true
            }
        )

    PlatformFilesPicker(launchFilesPicker) {
        if (it.isNotEmpty()) mainViewModel.importFiles(it, selectFolderId)
        launchFilesPicker = false
    }

    BackupPackageExporter(
        launch = launchBackupExporter,
        backupJson = backupJson,
        mediaRelativePaths = backupMediaPaths,
        onSavingStateChanged = { busy -> mainViewModel.setBackupIoBusy(busy) },
        onBackupSaved = { saved ->
            launchBackupExporter = false
            backupJson = null
            backupMediaPaths = emptyList()
            mainViewModel.finishBackupExport(saved)
        }
    )

    BackupPackagePicker(
        launch = launchBackupPicker,
        onLoadingStateChanged = { busy -> mainViewModel.setBackupIoBusy(busy) },
        onBackupPicked = { restoredJson ->
            launchBackupPicker = false
            if (restoredJson != null) {
                mainViewModel.restoreFromJson(restoredJson)
            }
        }
    )

    JsonPicker(launchOpenNoteJsonPicker) { json ->
        if (json != null) mainViewModel.restoreFromOpenNoteJson(json)
        launchOpenNoteJsonPicker = false
    }

    if (showWarningDialog)
        WarningDialog(
            message = stringResource(Res.string.reset_database_warning),
            onDismissRequest = { showWarningDialog = false },
            onConfirm = { mainViewModel.resetDatabase() }
        )
}