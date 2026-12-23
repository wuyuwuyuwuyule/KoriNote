package org.yangdai.kori.data.local.entity

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.yangdai.kori.presentation.component.note.richtext.htmlToPlainText

const val NOTE_SEARCH_INDEX_VERSION = 1

private const val MAX_SEARCH_INDEX_CHARS = 200_000
private val INLINE_DATA_URL_REGEX = Regex(
    pattern = """data:[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+-]+(?:;[^"'\s)>]*)*,[^"'\s)>]{128,}""",
    option = RegexOption.IGNORE_CASE
)

/**
 * Clean plain-text backing table for the `notes_fts` (FTS5 trigram) external-content virtual table
 * and short-token (1-2 char) fallback search. Kept separate from `notes` so `NoteEntity`, backups,
 * cloud sync payloads, and primary B-tree row sizes stay completely untouched.
 */
@Entity(
    tableName = "note_search_content",
    indices = [
        Index(
            value = ["note_id"],
            unique = true,
            name = "idx_note_search_content_note_id"
        )
    ]
)
data class NoteSearchContentEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "note_id")
    val noteId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "plain_content")
    val plainContent: String,
    @ColumnInfo(name = "index_version", defaultValue = "0")
    val indexVersion: Int = NOTE_SEARCH_INDEX_VERSION
)

/**
 * Flat projection returned by Room `@RawQuery` hybrid FTS5/LIKE searches.
 */
data class NoteSearchSummaryRow(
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
    val summaryVersion: Int,
    @ColumnInfo(name = "matched_snippet")
    val matchedSnippet: String?
) {
    fun toNoteSummary(): NoteSummary = NoteSummary(
        id = id,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt,
        isPinned = isPinned,
        isDeleted = isDeleted,
        folderId = folderId,
        noteType = noteType,
        isTemplate = isTemplate,
        previewTitle = previewTitle,
        previewText = previewText,
        formattedPreview = formattedPreview,
        firstImageUrl = firstImageUrl,
        summaryVersion = summaryVersion
    )
}

@Immutable
data class NoteSearchHit(
    val summary: NoteSummary,
    val matchedSnippet: String? = null
)

fun stripLargeInlineDataUrls(input: String): String {
    if (input.isEmpty() || !input.contains("data:", ignoreCase = true)) return input
    return INLINE_DATA_URL_REGEX.replace(input, "")
}

/**
 * Extracts searchable plain text from a note's raw content:
 * - Rich text: strips inline base64 data URLs and HTML tags/entities
 * - Drawing: empty string (only title is indexed; raw drawing JSON is skipped)
 * - Markdown / Todo / PlainText: keeps readable text while stripping inline base64 data URLs
 */
fun extractSearchPlainText(content: String, noteType: NoteType): String {
    if (content.isBlank() || noteType == NoteType.Drawing) return ""
    val withoutDataUrls = stripLargeInlineDataUrls(content)
    val plain = when (noteType) {
        NoteType.RICH_TEXT -> htmlToPlainText(withoutDataUrls)
        NoteType.Drawing -> ""
        else -> withoutDataUrls
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
    }
    return if (plain.length > MAX_SEARCH_INDEX_CHARS) {
        plain.substring(0, MAX_SEARCH_INDEX_CHARS)
    } else {
        plain
    }
}

fun NoteEntity.toSearchContentEntity(): NoteSearchContentEntity = NoteSearchContentEntity(
    noteId = id,
    title = title.trim(),
    plainContent = extractSearchPlainText(content = content, noteType = noteType),
    indexVersion = NOTE_SEARCH_INDEX_VERSION
)
