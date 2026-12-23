package org.yangdai.kori.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import org.yangdai.kori.data.local.entity.SyncRecordEntity

@Dao
interface SyncRecordDao {
    @Query("SELECT * FROM sync_records")
    suspend fun getAllRecords(): List<SyncRecordEntity>

    @Query("SELECT * FROM sync_records WHERE entity_key = :entityKey LIMIT 1")
    suspend fun getRecord(entityKey: String): SyncRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(record: SyncRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecords(records: List<SyncRecordEntity>)

    @Query("DELETE FROM sync_records WHERE entity_key = :entityKey")
    suspend fun deleteRecord(entityKey: String)

    @Query("DELETE FROM sync_records")
    suspend fun deleteAllRecords()

    /**
     * Records a local permanent-deletion tombstone only when the entity was previously synced
     * (so a never-synced local draft that gets deleted won't pollute the remote index).
     */
    @Transaction
    suspend fun markDeletedLocallyIfSynced(
        entityType: String,
        entityIds: List<String>,
        deletedAt: String
    ) {
        if (entityIds.isEmpty()) return
        for (id in entityIds) {
            if (id.isBlank()) continue
            val key = "$entityType:$id"
            val existing = getRecord(key)
            if (existing != null && existing.lastSyncedHash.isNotEmpty()) {
                upsertRecord(
                    existing.copy(
                        isDeletedLocally = true,
                        deletedAt = deletedAt
                    )
                )
            }
        }
    }

    @Query("DELETE FROM sync_records WHERE entity_key IN (:entityKeys)")
    suspend fun deleteRecordsByKeysChunk(entityKeys: List<String>)

    @Transaction
    suspend fun deleteRecordsByKeys(entityKeys: List<String>) {
        if (entityKeys.isEmpty()) return
        entityKeys.chunked(500).forEach { chunk ->
            deleteRecordsByKeysChunk(chunk)
        }
    }

    /**
     * Atomically commits deferred sync_records changes after a remote checkpoint succeeds.
     */
    @Transaction
    suspend fun commitPendingRecordChanges(
        upserts: List<SyncRecordEntity>,
        deleteKeys: List<String>
    ) {
        if (deleteKeys.isNotEmpty()) {
            deleteKeys.chunked(500).forEach { chunk ->
                deleteRecordsByKeysChunk(chunk)
            }
        }
        if (upserts.isNotEmpty()) {
            upserts.chunked(500).forEach { chunk ->
                upsertRecords(chunk)
            }
        }
    }

    @Transaction
    suspend fun clearLocalTombstoneIfPresent(entityKey: String) {
        val existing = getRecord(entityKey) ?: return
        if (existing.isDeletedLocally) {
            upsertRecord(existing.copy(isDeletedLocally = false, deletedAt = null))
        }
    }

    @Transaction
    suspend fun clearLocalTombstonesIfPresent(entityKeys: List<String>) {
        if (entityKeys.isEmpty()) return
        for (entityKey in entityKeys) {
            clearLocalTombstoneIfPresent(entityKey)
        }
    }
}
