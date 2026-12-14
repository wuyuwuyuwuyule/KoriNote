package org.yangdai.kori.presentation.screen.note

import org.yangdai.kori.data.local.entity.NoteType

data class NoteEditingState(
    val id: String = "",
    val createdAt: String = "",
    val updatedAt: String = "",
    val isPinned: Boolean = false,
    val isDeleted: Boolean = false,
    val folderId: String? = null,
    val noteType: NoteType = NoteType.RICH_TEXT,
    val isTemplate: Boolean = false,
    val isNewNote: Boolean = false,
    val isLoaded: Boolean = false,
    val hasHeaderMetadata: Boolean = false
)
