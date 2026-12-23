package org.yangdai.kori.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.yangdai.kori.data.local.dao.FolderDao
import org.yangdai.kori.data.local.dao.NoteDao
import org.yangdai.kori.data.local.dao.NoteSearchDao
import org.yangdai.kori.data.local.dao.SnapshotDao
import org.yangdai.kori.data.local.dao.SyncRecordDao
import org.yangdai.kori.data.local.dao.TodoDao
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSearchContentEntity
import org.yangdai.kori.data.local.entity.SnapshotEntity
import org.yangdai.kori.data.local.entity.SyncRecordEntity
import org.yangdai.kori.data.local.entity.TodoEntity

internal const val dbFileName = "kori.db"

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `snapshots` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `note_id` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL,
                FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_snapshots_note_id_created_at` ON `snapshots` (`note_id`, `created_at`)"
        )
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "ALTER TABLE folders ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0"
        )
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sync_records` (
                `entity_key` TEXT NOT NULL,
                `entity_type` TEXT NOT NULL,
                `entity_id` TEXT NOT NULL,
                `last_synced_hash` TEXT NOT NULL,
                `last_synced_updated_at` TEXT NOT NULL,
                `is_deleted_locally` INTEGER NOT NULL,
                `deleted_at` TEXT,
                PRIMARY KEY(`entity_key`)
            )
            """.trimIndent()
        )
        connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `idx_sync_records_type_id` ON `sync_records` (`entity_type`, `entity_id`)"
        )
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `todos` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `note` TEXT NOT NULL DEFAULT '',
                `is_completed` INTEGER NOT NULL DEFAULT 0,
                `is_pinned` INTEGER NOT NULL DEFAULT 0,
                `due_date` TEXT,
                `subtasks_json` TEXT NOT NULL DEFAULT '[]',
                `sort_order` INTEGER NOT NULL DEFAULT 0,
                `created_at` TEXT NOT NULL,
                `updated_at` TEXT NOT NULL,
                `completed_at` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_todos_order` ON `todos` (`is_completed`, `is_pinned`, `sort_order`)"
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_todos_updated_at` ON `todos` (`updated_at`)"
        )
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "ALTER TABLE folders ADD COLUMN parent_id TEXT DEFAULT NULL"
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_folders_parent_id` ON `folders` (`parent_id`)"
        )
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "ALTER TABLE notes ADD COLUMN preview_title TEXT NOT NULL DEFAULT ''"
        )
        connection.execSQL(
            "ALTER TABLE notes ADD COLUMN preview_text TEXT NOT NULL DEFAULT ''"
        )
        connection.execSQL(
            "ALTER TABLE notes ADD COLUMN formatted_preview TEXT NOT NULL DEFAULT ''"
        )
        connection.execSQL(
            "ALTER TABLE notes ADD COLUMN first_image_url TEXT DEFAULT NULL"
        )
        connection.execSQL(
            "ALTER TABLE notes ADD COLUMN summary_version INTEGER NOT NULL DEFAULT 0"
        )
        connection.execSQL("DROP INDEX IF EXISTS `idx_notes_folder_id`")
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_notes_folder_active` ON `notes` (`folder_id`, `is_deleted`, `is_template`)"
        )
    }
}

internal fun ensureNoteSearchFtsSchema(connection: SQLiteConnection) {
    connection.execSQL(
        """
        CREATE VIRTUAL TABLE IF NOT EXISTS `notes_fts` USING fts5(
            `title`,
            `plain_content`,
            content='note_search_content',
            content_rowid='id',
            tokenize='trigram'
        )
        """.trimIndent()
    )
    connection.execSQL(
        """
        CREATE TRIGGER IF NOT EXISTS `trg_note_search_ai` AFTER INSERT ON `note_search_content` BEGIN
            INSERT INTO `notes_fts`(`rowid`, `title`, `plain_content`)
            VALUES (new.`id`, new.`title`, new.`plain_content`);
        END
        """.trimIndent()
    )
    connection.execSQL(
        """
        CREATE TRIGGER IF NOT EXISTS `trg_note_search_ad` AFTER DELETE ON `note_search_content` BEGIN
            INSERT INTO `notes_fts`(`notes_fts`, `rowid`, `title`, `plain_content`)
            VALUES ('delete', old.`id`, old.`title`, old.`plain_content`);
        END
        """.trimIndent()
    )
    connection.execSQL(
        """
        CREATE TRIGGER IF NOT EXISTS `trg_note_search_au` AFTER UPDATE OF `title`, `plain_content` ON `note_search_content` BEGIN
            INSERT INTO `notes_fts`(`notes_fts`, `rowid`, `title`, `plain_content`)
            VALUES ('delete', old.`id`, old.`title`, old.`plain_content`);
            INSERT INTO `notes_fts`(`rowid`, `title`, `plain_content`)
            VALUES (new.`id`, new.`title`, new.`plain_content`);
        END
        """.trimIndent()
    )
    connection.execSQL(
        """
        CREATE TRIGGER IF NOT EXISTS `trg_notes_ad_search_cleanup` AFTER DELETE ON `notes` BEGIN
            DELETE FROM `note_search_content` WHERE `note_id` = old.`id`;
        END
        """.trimIndent()
    )
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `note_search_content` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `note_id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `plain_content` TEXT NOT NULL,
                `index_version` INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `idx_note_search_content_note_id` ON `note_search_content` (`note_id`)"
        )
        ensureNoteSearchFtsSchema(connection)
    }
}

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "ALTER TABLE folders ADD COLUMN exclude_from_all INTEGER NOT NULL DEFAULT 0"
        )
    }
}

@Database(
    entities = [
        NoteEntity::class,
        NoteSearchContentEntity::class,
        FolderEntity::class,
        SnapshotEntity::class,
        SyncRecordEntity::class,
        TodoEntity::class
    ],
    version = 9,
    exportSchema = true
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun noteSearchDao(): NoteSearchDao
    abstract fun folderDao(): FolderDao
    abstract fun snapshotDao(): SnapshotDao
    abstract fun syncRecordDao(): SyncRecordDao
    abstract fun todoDao(): TodoDao
}

// The Room compiler generates the `actual` implementations.
@Suppress("KotlinNoActualForExpect")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

fun getRoomDatabase(
    builder: RoomDatabase.Builder<AppDatabase>
): AppDatabase {
    return builder
        .addMigrations(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9
        )
        .addCallback(
            object : RoomDatabase.Callback() {
                override fun onCreate(connection: SQLiteConnection) {
                    ensureNoteSearchFtsSchema(connection)
                }

                override fun onOpen(connection: SQLiteConnection) {
                    ensureNoteSearchFtsSchema(connection)
                }
            }
        )
        .fallbackToDestructiveMigration(true)
        .fallbackToDestructiveMigrationOnDowngrade(true)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}