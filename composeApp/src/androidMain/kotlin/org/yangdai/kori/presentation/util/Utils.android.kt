package org.yangdai.kori.presentation.util

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.icu.text.DateFormat
import android.icu.text.NumberFormat
import android.net.Uri
import android.os.Build
import android.os.Parcelable
import android.provider.Settings
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.webkit.WebViewAssetLoader
import kfile.normalizeFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yangdai.kori.R
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.presentation.component.note.richtext.wrapStandaloneHtmlDocument
import java.io.File
import java.util.Date
import kotlin.time.Instant
import kotlin.time.toJavaInstant

@Composable
actual fun Modifier.clickToShareText(text: String): Modifier {
    val context = LocalContext.current
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TITLE, stringResource(R.string.app_name))
        putExtra(Intent.EXTRA_TEXT, text)
    }
    return clickable {
        val chooserIntent = Intent.createChooser(sendIntent, null)
        chooserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooserIntent)
    }
}

private val dateTimeFormatter by lazy {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
}

actual fun formatInstant(instant: Instant): String {
    return try {
        val date = Date.from(instant.toJavaInstant())
        dateTimeFormatter.format(date)
    } catch (_: Exception) {
        instant.toString()
    }
}

private val numberFormatter by lazy {
    NumberFormat.getNumberInstance()
}

actual fun formatNumber(int: Int): String {
    return try {
        numberFormatter.format(int)
    } catch (_: IllegalArgumentException) {
        int.toString()
    }
}

actual fun clipEntryOf(string: String): ClipEntry {
    val clipData = ClipData.newPlainText("KoriNote", string)
    return ClipEntry(clipData)
}

private val HTML_IMG_SRC_ATTR_REGEX = Regex(
    pattern = """(<img\b[^>]*?\bsrc\s*=\s*)(["'])([^"']+)\2""",
    option = RegexOption.IGNORE_CASE
)

private const val ASSET_FILES_HTTPS_PREFIX = "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/files/"
private const val ASSET_FILES_HTTP_PREFIX = "http://${WebViewAssetLoader.DEFAULT_DOMAIN}/files/"

/**
 * Scans local image URLs in exported HTML (`appassets.androidplatform.net/files/...`, `/files/...`, `file://...`)
 * and inlines them as `data:image/...;base64,...` so exported/shared `.html` files are 100% self-contained.
 */
suspend fun inlineLocalImagesInHtml(context: Context, html: String): String = withContext(Dispatchers.IO) {
    if (html.isBlank() || !html.contains("<img", ignoreCase = true)) return@withContext html
    val appContext = context.applicationContext
    val filesBaseCanonical = runCatching { appContext.filesDir.canonicalPath }.getOrNull().orEmpty()

    HTML_IMG_SRC_ATTR_REGEX.replace(html) { match ->
        val prefix = match.groupValues[1]
        val quote = match.groupValues[2]
        val rawSrc = match.groupValues[3]
            .replace("&amp;", "&")
            .trim()

        if (rawSrc.startsWith("data:", ignoreCase = true)) {
            return@replace match.value
        }

        val localFile: File? = when {
            rawSrc.startsWith(ASSET_FILES_HTTPS_PREFIX, ignoreCase = true) -> {
                val rel = Uri.decode(rawSrc.substring(ASSET_FILES_HTTPS_PREFIX.length)).trimStart('/')
                File(appContext.filesDir, rel)
            }
            rawSrc.startsWith(ASSET_FILES_HTTP_PREFIX, ignoreCase = true) -> {
                val rel = Uri.decode(rawSrc.substring(ASSET_FILES_HTTP_PREFIX.length)).trimStart('/')
                File(appContext.filesDir, rel)
            }
            rawSrc.startsWith("/files/", ignoreCase = true) -> {
                val rel = Uri.decode(rawSrc.removePrefix("/files/")).trimStart('/')
                File(appContext.filesDir, rel)
            }
            rawSrc.startsWith("file://", ignoreCase = true) -> {
                val path = runCatching { rawSrc.toUri().path }.getOrNull()
                if (!path.isNullOrBlank()) File(path) else null
            }
            else -> null
        }

        if (localFile == null || !localFile.exists() || !localFile.isFile || localFile.length() <= 0L) {
            return@replace match.value
        }

        // Guard internal storage paths against traversal
        if (!rawSrc.startsWith("file://", ignoreCase = true) && filesBaseCanonical.isNotEmpty()) {
            val canonical = runCatching { localFile.canonicalPath }.getOrNull().orEmpty()
            if (!canonical.startsWith(filesBaseCanonical)) {
                return@replace match.value
            }
        }

        val dataUri = runCatching {
            val bytes = localFile.readBytes()
            val ext = localFile.extension.lowercase()
            val mime = when (ext) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "svg" -> "image/svg+xml"
                "bmp" -> "image/bmp"
                "avif" -> "image/avif"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                    ?.takeIf { it.startsWith("image/") }
                    ?: "image/jpeg"
            }
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            "data:$mime;base64,$encoded"
        }.getOrNull()

        if (dataUri != null) "$prefix$quote$dataUri$quote" else match.value
    }
}

@Composable
actual fun Modifier.clickToShareFile(noteEntity: NoteEntity): Modifier {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    return clickable {
        scope.launch {
            val fileUri = withContext(Dispatchers.IO) {
                val extension = when (noteEntity.noteType) {
                    NoteType.MARKDOWN -> ".md"
                    NoteType.RICH_TEXT -> ".html"
                    else -> ".txt"
                }
                val fileName = noteEntity.title.normalizeFileName() + extension
                val file = File(context.cacheDir, fileName)
                val contentToWrite = if (noteEntity.noteType == NoteType.RICH_TEXT) {
                    val standalone = wrapStandaloneHtmlDocument(noteEntity.title, noteEntity.content)
                    inlineLocalImagesInHtml(context, standalone)
                } else {
                    noteEntity.content
                }
                file.writeText(contentToWrite)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val mimeType = if (noteEntity.noteType == NoteType.RICH_TEXT) "text/html" else "text/*"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, fileUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooserIntent = Intent.createChooser(sendIntent, null)
            chooserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooserIntent)
        }
    }
}

@Stable
data class SharedContent(
    val title: String = "",
    val text: String = "",
    val type: NoteType = NoteType.PLAIN_TEXT,
    val uri: Uri? = null
)

private fun Uri.getMimeType(context: Context): String? = context.contentResolver.getType(this)
private fun String?.isTextMimeType(): Boolean = this?.startsWith("text/") == true
private fun String?.isMarkdownMimeType(): Boolean =
    this == "text/markdown" || this == "application/x-markdown" || this == "text/x-markdown" || this == "text/html"

private fun String?.isMarkdownFileName(): Boolean =
    this?.lowercase()?.let {
        it.contains(".md") || it.contains(".markdown") || it.contains(".mkd")
                || it.contains(".mdwn") || it.contains(".mdown") || it.contains(".mdtxt")
                || it.contains(".mdtext") || it.contains(".html")
    } == true

private fun getFileName(context: Context, uri: Uri): String? {
    if ("content" == uri.scheme) {
        val docFile = DocumentFile.fromSingleUri(context, uri)
        return docFile?.name
    }
    if ("file" == uri.scheme) {
        return uri.lastPathSegment
    }
    return null
}

private fun Uri.getWritableUri(context: Context): Uri? {
    return try {
        val docFile = DocumentFile.fromSingleUri(context, this)
        if (docFile != null && docFile.exists() && docFile.isFile
            && docFile.canWrite() && docFile.canRead()
        ) {
            this
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }
}

private fun readTextFromUri(context: Context, uri: Uri): String? {
    if (uri.scheme == "content" || uri.scheme == "file") {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                inputStream.bufferedReader().use { reader ->
                    reader.readText()
                }
            }
        } catch (e: SecurityException) {
            System.err.println("SecurityException reading URI: $uri - $e")
            null // Insufficient permissions
        } catch (e: Exception) {
            System.err.println("Exception reading URI: $uri - $e")
            null // Other read errors
        }
    }
    return null
}

internal inline fun <reified T : Parcelable> Intent.getParcelableExtraCompat(name: String): T? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(name, T::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(name) as? T
    }

fun Intent.parseSharedContent(context: Context): SharedContent {
    return when (action) {
        Intent.ACTION_SEND -> parseActionSend(context)
        Intent.ACTION_VIEW, Intent.ACTION_EDIT -> parseActionViewEdit(context)
        else -> SharedContent() // Default for unhandled or unknown actions
    }
}

private fun Intent.parseActionSend(context: Context): SharedContent {
    var title = getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
    var text = getStringExtra(Intent.EXTRA_TEXT).orEmpty()
    var noteType = NoteType.RICH_TEXT

    // Check for a single shared stream (e.g., sharing a file)
    val streamUri = getParcelableExtraCompat<Uri>(Intent.EXTRA_STREAM)
    if (streamUri != null) {
        val streamFileName = getFileName(context, streamUri).orEmpty()
        if (title.isEmpty()) title = streamFileName

        val mimeType = type ?: streamUri.getMimeType(context)
        // 判断是否为markdown
        if (mimeType.isMarkdownMimeType() || streamFileName.isMarkdownFileName()) {
            noteType = NoteType.MARKDOWN
        }

        // If EXTRA_TEXT is empty, try to get text from the stream if it's a text type
        if (text.isEmpty()) {
            if (mimeType.isTextMimeType()) {
                text = readTextFromUri(context, streamUri).orEmpty()
            }
            if (text.isEmpty()) {
                text = "Shared file: ${streamFileName.ifEmpty { streamUri.toString() }}"
            }
        } else {
            val streamText = readTextFromUri(context, streamUri)
            text += if (streamText != null) "\n\n--- Attached File: $streamFileName ---\n$streamText"
            else "\n\n(Attached file: $streamFileName)"
        }
    }
    return SharedContent(title, text, noteType)
}

private fun Intent.parseActionViewEdit(context: Context): SharedContent {
    var title = ""
    var text = ""
    var writableUri: Uri? = null
    var type = NoteType.PLAIN_TEXT

    data?.let { uri ->
        title = getFileName(context, uri).orEmpty()
        val effectiveMimeType = this.type ?: uri.getMimeType(context)
        // 判断是否为markdown
        if (effectiveMimeType.isMarkdownMimeType() || title.isMarkdownFileName()) {
            type = NoteType.MARKDOWN
        }
        if (effectiveMimeType.isTextMimeType()) {
            text = readTextFromUri(context, uri).orEmpty()
        }
        writableUri = uri.getWritableUri(context)
    }
    return SharedContent(title, text, type, uri = writableUri)
}

actual val showLanguageSetting: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

@SuppressLint("InlinedApi")
@Composable
actual fun Modifier.clickToLanguageSetting(): Modifier {
    val context = LocalContext.current.applicationContext
    return clickable {
        try {
            val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                data = Uri.fromParts("package", context.packageName, null)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent =
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                context.startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }
}