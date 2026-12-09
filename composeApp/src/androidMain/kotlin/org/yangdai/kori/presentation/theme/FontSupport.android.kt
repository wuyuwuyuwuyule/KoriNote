package org.yangdai.kori.presentation.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yangdai.kori.presentation.screen.settings.AppFontFamily
import java.io.File
import java.io.FileOutputStream

@Composable
actual fun rememberPlatformFontFamily(
    appFontFamily: AppFontFamily,
    customFontPath: String
): FontFamily {
    val context = LocalContext.current.applicationContext
    return remember(appFontFamily, customFontPath) {
        when (appFontFamily) {
            AppFontFamily.SYSTEM -> FontFamily.Default
            AppFontFamily.SERIF -> FontFamily.Serif
            AppFontFamily.MONOSPACE -> FontFamily.Monospace
            AppFontFamily.CUSTOM -> {
                if (customFontPath.isBlank()) {
                    FontFamily.Default
                } else {
                    runCatching {
                        val file = File(context.filesDir, customFontPath)
                        if (file.exists() && file.length() > 0L) {
                            FontFamily(Typeface.createFromFile(file))
                        } else {
                            FontFamily.Default
                        }
                    }.getOrDefault(FontFamily.Default)
                }
            }
        }
    }
}

@Composable
actual fun rememberLocalFontActions(
    onFontImported: (relativePath: String, displayName: String) -> Unit,
    onFontCleared: () -> Unit
): LocalFontActions {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = importLocalFontFile(context, uri)
            if (result != null) {
                onFontImported(result.first, result.second)
            } else {
                Toast.makeText(
                    context,
                    "请选择有效的 .ttf 或 .otf 字体文件",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    return remember(launcher, context, onFontCleared) {
        LocalFontActions(
            pickFont = {
                launcher.launch(
                    arrayOf(
                        "font/*",
                        "application/x-font-ttf",
                        "application/x-font-otf",
                        "application/font-sfnt",
                        "application/octet-stream",
                        "*/*"
                    )
                )
            },
            clearFont = { relativePath ->
                scope.launch(Dispatchers.IO) {
                    if (relativePath.isNotBlank()) {
                        runCatching {
                            val file = File(context.filesDir, relativePath)
                            if (file.exists()) file.delete()
                        }
                    }
                    withContext(Dispatchers.Main) {
                        onFontCleared()
                    }
                }
            },
            supported = true
        )
    }
}

private suspend fun importLocalFontFile(
    context: Context,
    uri: Uri
): Pair<String, String>? = withContext(Dispatchers.IO) {
    try {
        var displayName = ""
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    displayName = cursor.getString(idx).orEmpty()
                }
            }
        }
        val lower = displayName.lowercase()
        val ext = when {
            lower.endsWith(".otf") -> "otf"
            lower.endsWith(".ttf") -> "ttf"
            lower.endsWith(".ttc") -> "ttc"
            else -> {
                val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
                when {
                    mime.contains("otf") || mime.contains("opentype") -> "otf"
                    mime.contains("ttf") || mime.contains("truetype") || mime.contains("sfnt") -> "ttf"
                    else -> return@withContext null
                }
            }
        }

        val fontsDir = File(context.filesDir, "fonts")
        if (!fontsDir.exists()) fontsDir.mkdirs()

        // Remove previous custom font files to keep storage tidy
        fontsDir.listFiles()?.forEach { old ->
            if (old.isFile && old.name.startsWith("custom_")) {
                old.delete()
            }
        }

        val targetName = "custom_${System.currentTimeMillis()}.$ext"
        val destFile = File(fontsDir, targetName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: return@withContext null

        if (!destFile.exists() || destFile.length() == 0L) {
            destFile.delete()
            return@withContext null
        }

        // Validate that Android can actually parse this font file
        val valid = runCatching {
            val tf = Typeface.createFromFile(destFile)
            tf != null
        }.getOrDefault(false)

        if (!valid) {
            destFile.delete()
            return@withContext null
        }

        val label = displayName.ifBlank { targetName }
        "fonts/$targetName" to label
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}
