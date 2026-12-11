package org.yangdai.kori.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sync_records",
    indices = [
        Index(
            value = ["entity_type", "entity_id"],
            unique = true,
            name = "idx_sync_records_type_id"
        )
    ]
)
data class SyncRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "entity_key")
    val entityKey: String,
    @ColumnInfo(name = "entity_type")
    val entityType: String,
    @ColumnInfo(name = "entity_id")
    val entityId: String,
    @ColumnInfo(name = "last_synced_hash")
    val lastSyncedHash: String = "",
    @ColumnInfo(name = "last_synced_updated_at")
    val lastSyncedUpdatedAt: String = "",
    @ColumnInfo(name = "is_deleted_locally")
    val isDeletedLocally: Boolean = false,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: String? = null
) {
    companion object {
        const val TYPE_NOTE = "note"
        const val TYPE_FOLDER = "folder"
        const val TYPE_TODO = "todo"

        fun noteKey(noteId: String): String = "$TYPE_NOTE:$noteId"
        fun folderKey(folderId: String): String = "$TYPE_FOLDER:$folderId"
        fun todoKey(todoId: String): String = "$TYPE_TODO:$todoId"
    }
}
