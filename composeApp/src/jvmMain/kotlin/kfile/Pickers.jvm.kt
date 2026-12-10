package kfile

import androidx.compose.runtime.Composable
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.app_name
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.koriDirPath
import org.yangdai.kori.presentation.component.dialog.ExportType
import java.awt.FileDialog
import java.awt.Frame
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.time.Clock

private val allowedExtensions = listOf("txt", "md", "markdown", "html", "htm")

@Composable
actual fun PlatformFilePicker(onFileSelected: (PlatformFile?) -> Unit) {
    val fileDialog = FileDialog(
        null as Frame?,
        stringResource(Res.string.app_name),
        FileDialog.LOAD
    ).apply {
        file = "*.txt;*.md;*.markdown;*.html;*.htm"
        isVisible = true
    }

    if (fileDialog.file != null && fileDialog.directory != null) {
        val selectedFile = File(fileDialog.directory, fileDialog.file)
        val fileExtension = selectedFile.extension.lowercase()
        if (selectedFile.exists() && allowedExtensions.contains(fileExtension)) {
            onFileSelected(PlatformFile(file = selectedFile))
            return
        }
    }
    onFileSelected(null)
}

@Composable
actual fun NoteExporter(
    exportType: ExportType,
    noteEntity: NoteEntity,
    html: String,
    onFileSaved: (Boolean) -> Unit
) {
    val extension = when (exportType) {
        ExportType.TXT -> ".txt"
        ExportType.MARKDOWN -> ".md"
        ExportType.HTML -> ".html"
    }
    val fileName = noteEntity.title.normalizeFileName() + extension
    val fileContent = if (exportType == ExportType.HTML) html else noteEntity.content
    val fileDialog = FileDialog(
        null as Frame?,
        stringResource(Res.string.app_name),
        FileDialog.SAVE
    ).apply {
        file = fileName
        isVisible = true
    }

    if (fileDialog.file != null && fileDialog.directory != null) {
        val file = File(fileDialog.directory, fileDialog.file)
        file.writeText(fileContent)
        onFileSaved(file.exists())
    } else onFileSaved(false)
}

@Composable
actual fun PlatformFilesPicker(launch: Boolean, onFilesSelected: (List<PlatformFile>) -> Unit) {
    if (!launch) return
    val fileDialog = FileDialog(
        null as Frame?,
        stringResource(Res.string.app_name),
        FileDialog.LOAD
    ).apply {
        file = "*.txt;*.md;*.markdown;*.html;*.htm"
        isMultipleMode = true
        isVisible = true
    }

    val selectedFiles = mutableListOf<PlatformFile>()
    if (fileDialog.files != null) {
        for (file in fileDialog.files) {
            if (allowedExtensions.contains(file.extension.lowercase())) {
                selectedFiles.add(PlatformFile(file = file))
            }
        }
    }
    onFilesSelected(selectedFiles)
}

@Composable
actual fun JsonExporter(launch: Boolean, json: String?, onJsonSaved: (Boolean) -> Unit) {
    if (!launch) return
    val fileDialog = FileDialog(
        null as Frame?,
        stringResource(Res.string.app_name),
        FileDialog.SAVE
    ).apply {
        file = "kori_backup_${Clock.System.now().toEpochMilliseconds()}.json"
        isVisible = true
    }

    if (fileDialog.file != null && fileDialog.directory != null) {
        val file = File(fileDialog.directory, fileDialog.file)
        file.writeText(json!!)
        onJsonSaved(file.exists())
    } else onJsonSaved(false)
}

@Composable
actual fun JsonPicker(launch: Boolean, onJsonPicked: (String?) -> Unit) {
    if (!launch) return
    val fileDialog = FileDialog(
        null as Frame?,
        stringResource(Res.string.app_name),
        FileDialog.LOAD
    ).apply {
        file = "*.json"
        isVisible = true
    }

    if (fileDialog.file != null && fileDialog.directory != null) {
        val file = File(fileDialog.directory, fileDialog.file)
        if (file.exists() && file.extension.lowercase() == "json") {
            onJsonPicked(file.readText())
            return
        }
    }
    onJsonPicked(null)
}

@Composable
actual fun BackupPackageExporter(
    launch: Boolean,
    backupJson: String?,
    mediaRelativePaths: List<String>,
    onSavingStateChanged: (Boolean) -> Unit,
    onBackupSaved: (Boolean) -> Unit
) {
    if (!launch || backupJson == null) return
    val fileDialog = FileDialog(
        null as Frame?,
        stringResource(Res.string.app_name),
        FileDialog.SAVE
    ).apply {
        file = "korinote_backup_${Clock.System.now().toEpochMilliseconds()}.zip"
        isVisible = true
    }

    if (fileDialog.file != null && fileDialog.directory != null) {
        onSavingStateChanged(true)
        val outFile = File(fileDialog.directory, fileDialog.file)
        val ok = runCatching {
            val baseDir = koriDirPath.toFile()
            val baseCanonical = baseDir.canonicalPath
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
                zos.putNextEntry(ZipEntry("backup.json"))
                zos.write(backupJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                val buffer = ByteArray(8192)
                for (rawRel in mediaRelativePaths.distinct()) {
                    val rel = rawRel.replace('\\', '/').trimStart('/')
                    if (rel.isEmpty() || rel.contains("..")) continue
                    val src = File(baseDir, rel)
                    if (!src.exists() || !src.isFile) continue
                    if (!src.canonicalPath.startsWith(baseCanonical)) continue
                    zos.putNextEntry(ZipEntry("media/$rel"))
                    src.inputStream().use { input ->
                        while (true) {
                            val r = input.read(buffer)
                            if (r <= 0) break
                            zos.write(buffer, 0, r)
                        }
                    }
                    zos.closeEntry()
                }
            }
            outFile.exists()
        }.getOrDefault(false)
        onSavingStateChanged(false)
        onBackupSaved(ok)
    } else {
        onBackupSaved(false)
    }
}

@Composable
actual fun BackupPackagePicker(
    launch: Boolean,
    onLoadingStateChanged: (Boolean) -> Unit,
    onBackupPicked: (String?) -> Unit
) {
    if (!launch) return
    val fileDialog = FileDialog(
        null as Frame?,
        stringResource(Res.string.app_name),
        FileDialog.LOAD
    ).apply {
        file = "*.zip;*.json"
        isVisible = true
    }

    if (fileDialog.file != null && fileDialog.directory != null) {
        val file = File(fileDialog.directory, fileDialog.file)
        if (file.exists()) {
            onLoadingStateChanged(true)
            val json = runCatching {
                val baseDir = koriDirPath.toFile()
                val baseCanonical = baseDir.canonicalPath
                BufferedInputStream(FileInputStream(file)).use { bis ->
                    bis.mark(4)
                    val header = ByteArray(4)
                    val n = bis.read(header)
                    bis.reset()
                    val isZip = n >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
                    if (isZip) {
                        var backupJson: String? = null
                        val buffer = ByteArray(8192)
                        ZipInputStream(bis).use { zis ->
                            while (true) {
                                val entry = zis.nextEntry ?: break
                                val name = entry.name.replace('\\', '/').trimStart('/')
                                if (!entry.isDirectory && !name.contains("..")) {
                                    if (name == "backup.json") {
                                        val baos = ByteArrayOutputStream()
                                        while (true) {
                                            val r = zis.read(buffer)
                                            if (r <= 0) break
                                            baos.write(buffer, 0, r)
                                        }
                                        backupJson = baos.toString(Charsets.UTF_8.name())
                                    } else if (name.startsWith("media/")) {
                                        val rel = name.removePrefix("media/").trimStart('/')
                                        val dest = File(baseDir, rel)
                                        if (dest.canonicalPath.startsWith(baseCanonical)) {
                                            dest.parentFile?.mkdirs()
                                            FileOutputStream(dest).use { fos ->
                                                while (true) {
                                                    val r = zis.read(buffer)
                                                    if (r <= 0) break
                                                    fos.write(buffer, 0, r)
                                                }
                                            }
                                        }
                                    }
                                }
                                zis.closeEntry()
                            }
                        }
                        backupJson
                    } else {
                        bis.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    }
                }
            }.getOrNull()
            onLoadingStateChanged(false)
            onBackupPicked(json)
            return
        }
    }
    onBackupPicked(null)
}

@Composable
actual fun ImagesPicker(
    noteId: String,
    onImagesSelected: (List<Pair<String, String>>) -> Unit
) {
    val fileDialog = FileDialog(
        null as Frame?,
        stringResource(Res.string.app_name),
        FileDialog.LOAD
    ).apply {
        file = "*.jpg;*.jpeg;*.png;*.gif;*.bmp;*.webp"
        isMultipleMode = true
        isVisible = true
    }

    val savedNames = mutableListOf<Pair<String, String>>()
    if (fileDialog.files != null && fileDialog.files.isNotEmpty()) {
        val imagesDir = File(koriDirPath.toFile(), noteId)
        if (!imagesDir.exists()) imagesDir.mkdirs()

        for (file in fileDialog.files) {
            if (file.extension.lowercase() in listOf("jpg", "jpeg", "png", "webp", "gif", "bmp")) {
                val destFile = File(imagesDir, file.name)
                try {
                    Files.copy(
                        file.toPath(),
                        destFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING
                    )
                    savedNames.add(
                        destFile.name to
                                "file:///${destFile.absolutePath.replace("\\", "/")}"
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }
    onImagesSelected(savedNames)
}

@Composable
actual fun VideoPicker(
    noteId: String,
    onVideoSelected: (Pair<String, String>?) -> Unit
) {
    val fileDialog = FileDialog(
        null as Frame?,
        stringResource(Res.string.app_name),
        FileDialog.LOAD
    ).apply {
        file = "*.mp4;*.avi;*.mkv;*.mov;*.wmv;*.flv;*.webm"
        isVisible = true
    }

    var savedName: Pair<String, String>? = null
    if (fileDialog.file != null && fileDialog.directory != null) {
        val videoDir = File(koriDirPath.toFile(), noteId)
        if (!videoDir.exists()) videoDir.mkdirs()

        val file = File(fileDialog.directory, fileDialog.file)
        if (
            file.extension.lowercase() in
            listOf("mp4", "avi", "mkv", "mov", "wmv", "flv", "webm")
        ) {
            val destFile = File(videoDir, file.name)
            try {
                Files.copy(
                    file.toPath(),
                    destFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
                savedName = destFile.name to
                        "file:///${destFile.absolutePath.replace("\\", "/")}"
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    onVideoSelected(savedName)
}

@Composable
actual fun AudioPicker(
    noteId: String,
    onAudioSelected: (Pair<String, String>?) -> Unit
) {
    val fileDialog = FileDialog(
        null as Frame?,
        stringResource(Res.string.app_name),
        FileDialog.LOAD
    ).apply {
        file = "*.mp3;*.wav;*.ogg;*.aac;*.flac;*.m4a"
        isVisible = true
    }

    var savedName: Pair<String, String>? = null
    if (fileDialog.file != null && fileDialog.directory != null) {
        val audioDir = File(koriDirPath.toFile(), noteId)
        if (!audioDir.exists()) audioDir.mkdirs()

        val file = File(fileDialog.directory, fileDialog.file)
        if (file.extension.lowercase() in listOf("mp3", "wav", "ogg", "aac", "flac", "m4a")) {
            val destFile = File(audioDir, file.name)
            try {
                Files.copy(
                    file.toPath(),
                    destFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
                savedName = destFile.name to "file:///${destFile.absolutePath.replace("\\", "/")}"
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    onAudioSelected(savedName)
}