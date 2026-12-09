package org.yangdai.kori.presentation.component.main.card

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.webkit.WebViewAssetLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.addLastModifiedToFileCacheKey
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import java.io.File

private const val APP_ASSETS_FILES_PREFIX =
    "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/files/"

@Composable
actual fun NoteCardThumbnail(
    note: NoteEntity,
    size: Dp,
    modifier: Modifier
) {
    val context = LocalContext.current.applicationContext
    val rawUrl = remember(note.id, note.noteType, note.content) {
        extractFirstNoteImageUrl(note)
    }
    val model = remember(note.id, note.updatedAt, note.noteType, rawUrl) {
        resolveLocalImageModel(context, note, rawUrl)
    } ?: return

    val shape = RoundedCornerShape(10.dp)
    AsyncImage(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = shape
            ),
        model = ImageRequest.Builder(LocalPlatformContext.current)
            .data(model)
            .addLastModifiedToFileCacheKey(true)
            .build(),
        contentScale = ContentScale.Crop,
        contentDescription = null
    )
}

private fun resolveLocalImageModel(
    context: Context,
    note: NoteEntity,
    rawUrl: String?
): Any? {
    if (note.noteType == NoteType.Drawing) {
        val inkFile = File(File(context.filesDir, note.id), "ink.png")
        return inkFile.takeIf { it.exists() && it.length() > 0L }
    }

    val url = rawUrl?.trim().orEmpty()
    if (url.isEmpty()) return null

    return when {
        url.startsWith(APP_ASSETS_FILES_PREFIX) -> {
            resolveFilesDirChild(context, url.removePrefix(APP_ASSETS_FILES_PREFIX))
        }

        url.startsWith("/files/") -> {
            resolveFilesDirChild(context, url.removePrefix("/files/"))
        }

        url.startsWith("file://") -> {
            val path = runCatching { Uri.parse(url).path }.getOrNull()
            path?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        }

        url.startsWith("data:image/", ignoreCase = true) -> {
            val base64Index = url.indexOf(";base64,", ignoreCase = true)
            if (base64Index == -1) return null
            val encoded = url.substring(base64Index + ";base64,".length)
            runCatching { Base64.decode(encoded, Base64.DEFAULT) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
        }

        else -> null
    }
}

private fun resolveFilesDirChild(context: Context, encodedRelativePath: String): File? {
    val decoded = runCatching { Uri.decode(encodedRelativePath) }.getOrDefault(encodedRelativePath)
        .substringBefore('?')
        .substringBefore('#')
        .trimStart('/')
    if (decoded.isEmpty()) return null

    return runCatching {
        val rootCanonical = context.filesDir.canonicalPath
        val file = File(context.filesDir, decoded)
        if (file.canonicalPath.startsWith(rootCanonical) && file.exists() && file.length() > 0L) {
            file
        } else {
            null
        }
    }.getOrNull()
}
