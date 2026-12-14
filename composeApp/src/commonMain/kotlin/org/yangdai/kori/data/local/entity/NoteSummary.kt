package org.yangdai.kori.data.local.entity

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import org.yangdai.kori.presentation.component.note.richtext.extractFirstImageUrl
import org.yangdai.kori.presentation.component.note.richtext.htmlToCardPreviewText

const val NOTE_SUMMARY_VERSION = 1

private const val MAX_PREVIEW_TITLE_CHARS = 200
private const val MAX_PREVIEW_TEXT_CHARS = 400
private const val MAX_FORMATTED_PREVIEW_CHARS = 600
private const val MAX_INLINE_DATA_URL_CHARS = 131_072

private val SUMMARY_MARKDOWN_IMAGE_REGEX = Regex("""!\[[^\]]*]\(([^)\s]+)(?:\s+["'][^"']*["'])?\)""")

/**
 * Lightweight list/search/trash/widget projection of [NoteEntity] that excludes the heavy
 * `content` column so home lists, search results, trash, date filters, and widgets never load
 * full HTML/Markdown payloads into memory.
 */
@Immutable
data class NoteSummary(
    val id: String,
    val title: String,
    @ColumnInfo(name = "created_at")
    val createdAt: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String,
    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean,
    @ColumnInfo(name = "is_deleted")
    val isDeleted: Boolean,
    @ColumnInfo(name = "folder_id")
    val folderId: String?,
    @ColumnInfo(name = "note_type")
    val noteType: NoteType,
    @ColumnInfo(name = "is_template")
    val isTemplate: Boolean,
    @ColumnInfo(name = "preview_title")
    val previewTitle: String,
    @ColumnInfo(name = "preview_text")
    val previewText: String,
    @ColumnInfo(name = "formatted_preview")
    val formattedPreview: String,
    @ColumnInfo(name = "first_image_url")
    val firstImageUrl: String?,
    @ColumnInfo(name = "summary_version")
    val summaryVersion: Int
)

/**
 * Ultra-lightweight projection for CloudSync fast-path change detection without reading `content`.
 */
data class NoteSyncMeta(
    val id: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String,
    @ColumnInfo(name = "is_deleted")
    val isDeleted: Boolean,
    @ColumnInfo(name = "is_template")
    val isTemplate: Boolean,
    @ColumnInfo(name = "folder_id")
    val folderId: String?
)

data class ComputedNoteSummary(
    val previewTitle: String,
    val previewText: String,
    val formattedPreview: String,
    val firstImageUrl: String?
)

fun computeNoteSummary(
    title: String,
    content: String,
    noteType: NoteType
): ComputedNoteSummary {
    val rawPlain = when (noteType) {
        NoteType.RICH_TEXT -> htmlToCardPreviewText(content)
        NoteType.Drawing -> ""
        else -> content
    }
    val plainLines = if (rawPlain.isBlank()) {
        emptyList()
    } else {
        rawPlain
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(6)
            .toList()
    }

    val explicitTitle = title.trim()
    val previewTitle: String
    val previewText: String
    if (explicitTitle.isNotEmpty()) {
        previewTitle = explicitTitle.take(MAX_PREVIEW_TITLE_CHARS)
        previewText = plainLines.take(3).joinToString(" ").take(MAX_PREVIEW_TEXT_CHARS)
    } else if (plainLines.isNotEmpty()) {
        previewTitle = plainLines.first().take(MAX_PREVIEW_TITLE_CHARS)
        previewText = plainLines.drop(1).take(3).joinToString(" ").take(MAX_PREVIEW_TEXT_CHARS)
    } else {
        previewTitle = ""
        previewText = ""
    }

    val formattedPreview = if (noteType == NoteType.MARKDOWN || noteType == NoteType.TODO) {
        val lines = content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val trimmed = if (title.isBlank()) lines.drop(1) else lines
        trimmed.take(4).joinToString("\n").take(MAX_FORMATTED_PREVIEW_CHARS)
    } else {
        ""
    }

    val rawImageUrl = when (noteType) {
        NoteType.RICH_TEXT -> extractFirstImageUrl(content)
        NoteType.MARKDOWN -> {
            SUMMARY_MARKDOWN_IMAGE_REGEX.find(content)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: extractFirstImageUrl(content)
        }
        else -> null
    }
    val boundedImageUrl = rawImageUrl?.takeUnless {
        it.startsWith("data:", ignoreCase = true) && it.length > MAX_INLINE_DATA_URL_CHARS
    }

    return ComputedNoteSummary(
        previewTitle = previewTitle,
        previewText = previewText,
        formattedPreview = formattedPreview,
        firstImageUrl = boundedImageUrl
    )
}

fun NoteEntity.withComputedSummary(): NoteEntity {
    val computed = computeNoteSummary(
        title = title,
        content = content,
        noteType = noteType
    )
    return copy(
        previewTitle = computed.previewTitle,
        previewText = computed.previewText,
        formattedPreview = computed.formattedPreview,
        firstImageUrl = computed.firstImageUrl,
        summaryVersion = NOTE_SUMMARY_VERSION
    )
}
