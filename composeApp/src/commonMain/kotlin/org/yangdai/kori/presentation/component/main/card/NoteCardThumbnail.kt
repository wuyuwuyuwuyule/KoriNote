package org.yangdai.kori.presentation.component.main.card

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import org.yangdai.kori.data.local.entity.NoteEntity

/**
 * Renders a compact square thumbnail on the right side of a note card when the note
 * contains a locally displayable image (rich-text photo, local markdown image, or drawing).
 * Emits nothing if the note has no resolvable local image.
 */
@Composable
expect fun NoteCardThumbnail(
    note: NoteEntity,
    size: Dp,
    modifier: Modifier = Modifier
)
