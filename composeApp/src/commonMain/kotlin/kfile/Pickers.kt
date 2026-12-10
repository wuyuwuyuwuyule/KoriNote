package kfile

import androidx.compose.runtime.Composable
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.presentation.component.dialog.ExportType
import org.yangdai.kori.presentation.screen.settings.BackupPackagePayload

data class BackupExportResult(
    val success: Boolean,
    val cancelled: Boolean = false,
    val errorMessage: String? = null
)

@Composable
expect fun PlatformFilePicker(onFileSelected: (PlatformFile?) -> Unit)

@Composable
expect fun PlatformFilesPicker(launch: Boolean, onFilesSelected: (List<PlatformFile>) -> Unit)

@Composable
expect fun JsonExporter(launch: Boolean, json: String?, onJsonSaved: (Boolean) -> Unit)

@Composable
expect fun JsonPicker(launch: Boolean, onJsonPicked: (String?) -> Unit)

@Composable
expect fun BackupPackageExporter(
    launch: Boolean,
    onLaunchConsumed: () -> Unit = {},
    buildPayload: suspend () -> BackupPackagePayload,
    onSavingStateChanged: (Boolean) -> Unit = {},
    onBackupFinished: (BackupExportResult) -> Unit
)

@Composable
expect fun BackupPackagePicker(
    launch: Boolean,
    onLaunchConsumed: () -> Unit = {},
    onLoadingStateChanged: (Boolean) -> Unit = {},
    onBackupPicked: (String?) -> Unit,
    onError: (String) -> Unit = {}
)

@Composable
expect fun NoteExporter(
    exportType: ExportType,
    noteEntity: NoteEntity,
    html: String,
    onFileSaved: (Boolean) -> Unit
)

@Composable
expect fun ImagesPicker(noteId: String, onImagesSelected: (List<Pair<String, String>>) -> Unit)

@Composable
expect fun VideoPicker(noteId: String, onVideoSelected: (Pair<String, String>?) -> Unit)

@Composable
expect fun AudioPicker(noteId: String, onAudioSelected: (Pair<String, String>?) -> Unit)