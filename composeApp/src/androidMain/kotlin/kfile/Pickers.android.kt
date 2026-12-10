package kfile

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.presentation.component.dialog.ExportType
import org.yangdai.kori.presentation.component.main.card.clearNoteCardThumbnailCache
import org.yangdai.kori.presentation.util.inlineLocalImagesInHtml
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.time.Clock

@Composable
actual fun PlatformFilePicker(onFileSelected: (PlatformFile?) -> Unit) {
    val context = LocalContext.current.applicationContext
    val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    val openDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) {
        it?.let { uri ->
            context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            onFileSelected(PlatformFile(context, uri))
        } ?: onFileSelected(null)
    }

    LaunchedEffect(Unit) {
        openDocumentLauncher.launch(arrayOf("text/*"))
    }
}

@Composable
actual fun NoteExporter(
    exportType: ExportType,
    noteEntity: NoteEntity,
    html: String,
    onFileSaved: (Boolean) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val mimeType = when (exportType) {
        ExportType.TXT -> "text/plain"
        ExportType.MARKDOWN -> "text/*"
        ExportType.HTML -> "text/html"
    }
    val extension = when (exportType) {
        ExportType.TXT -> ".txt"
        ExportType.MARKDOWN -> ".md"
        ExportType.HTML -> ".html"
    }
    val fileName = noteEntity.title.normalizeFileName() + extension
    val rawContent = if (exportType == ExportType.HTML) html else noteEntity.content
    val saveDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(mimeType)
    ) { uri ->
        if (uri == null) {
            onFileSaved(false)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val finalContent = if (exportType == ExportType.HTML) {
                        inlineLocalImagesInHtml(context, rawContent)
                    } else {
                        rawContent
                    }
                    context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.bufferedWriter().use { writer ->
                            writer.write(finalContent)
                        }
                    } != null
                }.getOrDefault(false)
            }
            onFileSaved(saved)
        }
    }

    LaunchedEffect(Unit) {
        saveDocumentLauncher.launch(fileName)
    }
}

@Composable
actual fun PlatformFilesPicker(launch: Boolean, onFilesSelected: (List<PlatformFile>) -> Unit) {
    val context = LocalContext.current.applicationContext
    val openDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val files = uris.map { uri -> PlatformFile(context, uri) }
        onFilesSelected(files)
    }

    LaunchedEffect(launch) {
        if (!launch) return@LaunchedEffect
        openDocumentLauncher.launch(arrayOf("text/*"))
    }
}

@Composable
actual fun JsonExporter(launch: Boolean, json: String?, onJsonSaved: (Boolean) -> Unit) {
    val context = LocalContext.current.applicationContext
    val mimeType = "application/json"
    val fileName = "kori_backup_${Clock.System.now().toEpochMilliseconds()}.json"

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(mimeType)
    ) { uri ->
        uri?.let { documentUri ->
            context.contentResolver.openOutputStream(documentUri)?.use { outputStream ->
                outputStream.bufferedWriter().use { writer ->
                    writer.write(json)
                }
            }
            onJsonSaved(true)
        } ?: onJsonSaved(false)
    }

    LaunchedEffect(launch) {
        if (!launch) return@LaunchedEffect
        saveDocumentLauncher.launch(fileName)
    }
}

@Composable
actual fun JsonPicker(launch: Boolean, onJsonPicked: (String?) -> Unit) {
    val context = LocalContext.current.applicationContext
    val openDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { documentUri ->
            val json = context.contentResolver.openInputStream(documentUri)?.use { inputStream ->
                inputStream.bufferedReader().use { reader ->
                    reader.readText()
                }
            }
            onJsonPicked(json)
        } ?: onJsonPicked(null)
    }

    LaunchedEffect(launch) {
        if (!launch) return@LaunchedEffect
        openDocumentLauncher.launch(arrayOf("application/json"))
    }
}

@Composable
actual fun BackupPackageExporter(
    launch: Boolean,
    backupJson: String?,
    mediaRelativePaths: List<String>,
    onSavingStateChanged: (Boolean) -> Unit,
    onBackupSaved: (Boolean) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val latestJson by rememberUpdatedState(backupJson)
    val latestMediaPaths by rememberUpdatedState(mediaRelativePaths)
    val latestOnSavingStateChanged by rememberUpdatedState(onSavingStateChanged)
    val latestOnBackupSaved by rememberUpdatedState(onBackupSaved)

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val jsonContent = latestJson
        if (uri == null || jsonContent == null) {
            latestOnBackupSaved(false)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            latestOnSavingStateChanged(true)
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val filesRootCanonical = context.filesDir.canonicalPath
                    context.contentResolver.openOutputStream(uri)?.use { rawOut ->
                        ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
                            // 1. Write backup.json
                            zos.putNextEntry(ZipEntry("backup.json"))
                            zos.write(jsonContent.toByteArray(Charsets.UTF_8))
                            zos.closeEntry()

                            // 2. Write all referenced local media files (images, attachments, drawings)
                            val buffer = ByteArray(8192)
                            val writtenEntries = HashSet<String>()
                            for (rawRel in latestMediaPaths) {
                                val normalizedRel = rawRel.replace('\\', '/').trimStart('/')
                                if (normalizedRel.isEmpty() || normalizedRel.contains("..")) continue
                                val sourceFile = File(context.filesDir, normalizedRel)
                                val canonical = runCatching { sourceFile.canonicalPath }.getOrNull() ?: continue
                                if (!canonical.startsWith(filesRootCanonical)) continue
                                if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) continue

                                val entryName = "media/$normalizedRel"
                                if (!writtenEntries.add(entryName)) continue
                                zos.putNextEntry(ZipEntry(entryName))
                                sourceFile.inputStream().use { input ->
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        zos.write(buffer, 0, read)
                                    }
                                }
                                zos.closeEntry()
                            }
                        }
                    } != null
                }.getOrDefault(false)
            }
            latestOnSavingStateChanged(false)
            latestOnBackupSaved(saved)
        }
    }

    LaunchedEffect(launch) {
        if (!launch) return@LaunchedEffect
        val fileName = "korinote_backup_${Clock.System.now().toEpochMilliseconds()}.zip"
        saveDocumentLauncher.launch(fileName)
    }
}

@Composable
actual fun BackupPackagePicker(
    launch: Boolean,
    onLoadingStateChanged: (Boolean) -> Unit,
    onBackupPicked: (String?) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val latestOnLoadingStateChanged by rememberUpdatedState(onLoadingStateChanged)
    val latestOnBackupPicked by rememberUpdatedState(onBackupPicked)

    val openDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) {
            latestOnBackupPicked(null)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            latestOnLoadingStateChanged(true)
            val json = withContext(Dispatchers.IO) {
                runCatching {
                    val filesRootCanonical = context.filesDir.canonicalPath
                    context.contentResolver.openInputStream(uri)?.use { rawIn ->
                        val bis = BufferedInputStream(rawIn)
                        bis.mark(4)
                        val header = ByteArray(4)
                        val headerRead = bis.read(header)
                        bis.reset()

                        val isZip = headerRead >= 2 &&
                            header[0] == 0x50.toByte() &&
                            header[1] == 0x4B.toByte()

                        if (isZip) {
                            var backupJson: String? = null
                            var fallbackJson: String? = null
                            var extractedAnyMedia = false
                            val buffer = ByteArray(8192)
                            ZipInputStream(bis).use { zis ->
                                while (true) {
                                    val entry = zis.nextEntry ?: break
                                    val entryName = entry.name.replace('\\', '/').trimStart('/')
                                    if (entry.isDirectory || entryName.contains("..")) {
                                        zis.closeEntry()
                                        continue
                                    }
                                    when {
                                        entryName == "backup.json" -> {
                                            val baos = ByteArrayOutputStream()
                                            while (true) {
                                                val read = zis.read(buffer)
                                                if (read <= 0) break
                                                baos.write(buffer, 0, read)
                                            }
                                            backupJson = baos.toString(Charsets.UTF_8.name())
                                        }
                                        !entryName.contains('/') && entryName.endsWith(".json", ignoreCase = true) && fallbackJson == null -> {
                                            val baos = ByteArrayOutputStream()
                                            while (true) {
                                                val read = zis.read(buffer)
                                                if (read <= 0) break
                                                baos.write(buffer, 0, read)
                                            }
                                            fallbackJson = baos.toString(Charsets.UTF_8.name())
                                        }
                                        entryName.startsWith("media/") -> {
                                            val relPath = entryName.removePrefix("media/").trimStart('/')
                                            if (relPath.isNotEmpty() && !relPath.contains("..")) {
                                                val destFile = File(context.filesDir, relPath)
                                                val destCanonical = runCatching { destFile.canonicalPath }.getOrNull()
                                                if (destCanonical != null && destCanonical.startsWith(filesRootCanonical)) {
                                                    destFile.parentFile?.mkdirs()
                                                    FileOutputStream(destFile).use { fos ->
                                                        while (true) {
                                                            val read = zis.read(buffer)
                                                            if (read <= 0) break
                                                            fos.write(buffer, 0, read)
                                                        }
                                                    }
                                                    extractedAnyMedia = true
                                                }
                                            }
                                        }
                                    }
                                    zis.closeEntry()
                                }
                            }
                            if (extractedAnyMedia) {
                                clearNoteCardThumbnailCache()
                            }
                            backupJson ?: fallbackJson
                        } else {
                            // Legacy JSON backup compatibility
                            bis.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        }
                    }
                }.getOrNull()
            }
            latestOnLoadingStateChanged(false)
            latestOnBackupPicked(json)
        }
    }

    LaunchedEffect(launch) {
        if (!launch) return@LaunchedEffect
        openDocumentLauncher.launch(arrayOf("*/*"))
    }
}

@Composable
actual fun ImagesPicker(
    noteId: String,
    onImagesSelected: (List<Pair<String, String>>) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isEmpty()) {
            onImagesSelected(emptyList())
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            val savedFiles = uris.mapNotNull { uri ->
                saveFileFromUri(
                    context = context,
                    uri = uri,
                    parentDirName = noteId,
                    filePrefix = "IMG_",
                    defaultExtension = "jpg"
                )
            }
            withContext(Dispatchers.Main) {
                onImagesSelected(savedFiles)
            }
        }
    }

    LaunchedEffect(Unit) {
        photoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }
}

@Composable
actual fun VideoPicker(
    noteId: String,
    onVideoSelected: (Pair<String, String>?) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) {
            onVideoSelected(null)
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            val savedFile = saveFileFromUri(
                context = context,
                uri = uri,
                parentDirName = noteId,
                filePrefix = "VID_",
                defaultExtension = "mp4"
            )
            withContext(Dispatchers.Main) {
                onVideoSelected(savedFile)
            }
        }
    }

    LaunchedEffect(Unit) {
        videoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }
}

/**
 * 将给定的Uri内容保存到应用的内部存储，并在IO线程上执行。
 *
 * @param context 应用上下文
 * @param uri 内容的Uri
 * @param parentDirName 父目录名 (通常是noteId)
 * @param filePrefix 文件名前缀 (例如 "IMG_" 或 "VID_")
 * @param defaultExtension 默认扩展名 (例如 "jpg" 或 "mp4")
 * @return 一个Pair，包含最终文件名和相对路径；如果失败则返回null。
 */
private suspend fun saveFileFromUri(
    context: Context,
    uri: Uri,
    parentDirName: String,
    filePrefix: String,
    defaultExtension: String
): Pair<String, String>? = withContext(Dispatchers.IO) {
    try {
        val parentDir = File(context.filesDir, parentDirName)
        if (!parentDir.exists()) {
            parentDir.mkdirs()
        }

        // 优先获取原始文件名
        var originalFullName: String? = null
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1) {
                    originalFullName = cursor.getString(nameIndex)
                }
            }
        }

        // 获取MIME类型对应的扩展名
        val mimeType = context.contentResolver.getType(uri) ?: ""
        val mimeExtension =
            MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: defaultExtension

        val finalFileName = if (!originalFullName.isNullOrBlank()) {
            val originalExtension = originalFullName.substringAfterLast('.', "")
            if (originalExtension.isNotBlank()) {
                originalFullName
            } else {
                "$originalFullName.$mimeExtension"
            }
        } else {
            "${filePrefix}${System.currentTimeMillis()}.$mimeExtension"
        }

        val destFile = File(parentDir, finalFileName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        }
        val relativePath =
            if (parentDirName.isBlank()) finalFileName else "$parentDirName/$finalFileName"
        finalFileName to "/files/$relativePath"
    } catch (e: Exception) {
        e.printStackTrace()
        null // 操作失败时返回null
    }
}

@Composable
actual fun AudioPicker(
    noteId: String,
    onAudioSelected: (Pair<String, String>?) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) {
            onAudioSelected(null)
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            val savedFile = saveFileFromUri(
                context = context,
                uri = uri,
                parentDirName = noteId,
                filePrefix = "ADI_",
                defaultExtension = "mp3"
            )
            withContext(Dispatchers.Main) {
                onAudioSelected(savedFile)
            }
        }
    }

    LaunchedEffect(Unit) {
        audioPicker.launch("audio/*")
    }
}