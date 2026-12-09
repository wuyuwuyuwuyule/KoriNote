package org.yangdai.kori.presentation.component.main.card

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.addLastModifiedToFileCacheKey
import org.yangdai.kori.data.local.entity.NoteType
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL

@Composable
actual fun NoteCardThumbnail(
    noteId: String,
    noteType: NoteType,
    updatedAt: String,
    firstImageUrl: String?,
    size: Dp,
    modifier: Modifier
) {
    if (noteType != NoteType.Drawing) return
    val documentDirectory = NSFileManager.defaultManager.URLsForDirectory(
        platform.Foundation.NSDocumentDirectory,
        platform.Foundation.NSUserDomainMask
    ).firstOrNull() as? NSURL ?: return
    val imagePath = documentDirectory.URLByAppendingPathComponent("$noteId/ink.png")?.path ?: return
    if (!NSFileManager.defaultManager.fileExistsAtPath(imagePath)) return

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
            .data(imagePath)
            .addLastModifiedToFileCacheKey(true)
            .build(),
        contentScale = ContentScale.Crop,
        contentDescription = null
    )
}
