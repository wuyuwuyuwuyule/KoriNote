package org.yangdai.kori.data.local.entity

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlin.time.Clock

@Immutable
@Serializable
@Entity(
    tableName = "notes",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folder_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    // 优化索引配置以匹配NoteDao中的查询模式
    indices = [
        // --- Indices for Filtering and Sorting Active Notes ---
        // Covers getAllNotesOrderBy* and searchNotesByKeywordOrderBy* (partially)
        // Prioritizes the common filter and the primary sort key (is_pinned)
        // Uses updated_at as the default secondary sort key example
        Index(
            value = ["is_deleted", "is_template", "is_pinned", "updated_at"],
            name = "idx_notes_active_pin_updated"
        ),
        Index(
            value = ["is_deleted", "is_template", "is_pinned", "created_at"],
            name = "idx_notes_active_pin_created"
        ),
        Index(
            value = ["is_deleted", "is_template", "is_pinned", "title"],
            name = "idx_notes_active_pin_title"
        ),
        Index(
            value = ["folder_id", "is_deleted", "is_template"],
            name = "idx_notes_folder_active"
        )
    ]
)
data class NoteEntity(
    @PrimaryKey
    val id: String = "", // 使用 UUID 字符串作为主键
    val title: String = "",
    val content: String = "",
    @ColumnInfo(name = "created_at")
    val createdAt: String = Clock.System.now().toString(), // ISO 8601 format
    @ColumnInfo(name = "updated_at")
    val updatedAt: String = Clock.System.now().toString(),
    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean = false,
    @ColumnInfo(name = "is_deleted")
    val isDeleted: Boolean = false,
    @ColumnInfo(name = "folder_id")
    val folderId: String? = null, // 可空类型，允许笔记不属于文件夹
    @ColumnInfo(name = "note_type")
    val noteType: NoteType = NoteType.RICH_TEXT, // 默认使用富文本编辑器
    @ColumnInfo(name = "is_template")
    val isTemplate: Boolean = false, // 判断笔记是否是模板笔记
    @Transient
    @ColumnInfo(name = "preview_title", defaultValue = "")
    val previewTitle: String = "",
    @Transient
    @ColumnInfo(name = "preview_text", defaultValue = "")
    val previewText: String = "",
    @Transient
    @ColumnInfo(name = "formatted_preview", defaultValue = "")
    val formattedPreview: String = "",
    @Transient
    @ColumnInfo(name = "first_image_url")
    val firstImageUrl: String? = null,
    @Transient
    @ColumnInfo(name = "summary_version", defaultValue = "0")
    val summaryVersion: Int = 0
)
