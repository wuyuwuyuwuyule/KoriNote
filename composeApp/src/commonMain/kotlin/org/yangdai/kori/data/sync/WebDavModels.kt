package org.yangdai.kori.data.sync

import kotlinx.serialization.Serializable
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.NoteEntity

data class WebDavConfig(
    val enabled: Boolean = false,
    val serverUrl: String = "",
    val remoteDir: String = DEFAULT_REMOTE_DIR,
    val username: String = "",
    val password: String = "",
    val autoSyncEnabled: Boolean = true,
    val wifiOnly: Boolean = false
) {
    val normalizedServerUrl: String
        get() = serverUrl.trim().trimEnd('/')

    val normalizedRemoteDir: String
        get() = remoteDir.trim().replace('\\', '/').trim('/')
            .ifBlank { DEFAULT_REMOTE_DIR }

    val hasCredentials: Boolean
        get() = normalizedServerUrl.startsWith("http://", ignoreCase = true) ||
            normalizedServerUrl.startsWith("https://", ignoreCase = true)

    val isConfigured: Boolean
        get() = hasCredentials && username.isNotBlank() && password.isNotBlank()

    val isReadyToSync: Boolean
        get() = enabled && isConfigured

    companion object {
        const val DEFAULT_REMOTE_DIR = "KoriNote"
        const val JIANGUOYUN_URL = "https://dav.jianguoyun.com/dav/"
    }
}

class WebDavHttpException(
    val statusCode: Int,
    override val message: String,
    val retryAfterSeconds: Long? = null
) : Exception(message) {
    val isRateLimited: Boolean
        get() = statusCode == 429 || statusCode == 503
}

class SyncInterruptedException(
    override val message: String,
    val causeError: Throwable,
    val isRateLimited: Boolean,
    val retryAfterSeconds: Long?,
    val partialReport: SyncReport,
    val checkpointSaved: Boolean
) : Exception(message, causeError)

@Serializable
data class SyncFolderPayload(
    val folder: FolderEntity,
    val hash: String,
    val updatedAt: String
)

@Serializable
data class SyncNoteIndexEntry(
    val hash: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
    val mediaPaths: List<String> = emptyList()
)

@Serializable
data class SyncNotePayload(
    val note: NoteEntity,
    val hash: String,
    val mediaPaths: List<String> = emptyList()
)

@Serializable
data class SyncIndexPayload(
    val schemaVersion: Int = 1,
    val revision: Long = 0L,
    val updatedAt: String = "",
    val deviceId: String = "",
    val folders: Map<String, SyncFolderPayload> = emptyMap(),
    val folderTombstones: Map<String, String> = emptyMap(),
    val notes: Map<String, SyncNoteIndexEntry> = emptyMap(),
    val noteTombstones: Map<String, String> = emptyMap(),
    val mediaManifest: Map<String, Long> = emptyMap()
)

data class SyncReport(
    val pushedNotes: Int = 0,
    val pulledNotes: Int = 0,
    val deletedRemoteNotes: Int = 0,
    val deletedLocalNotes: Int = 0,
    val conflictCopiesCreated: Int = 0,
    val pushedFolders: Int = 0,
    val pulledFolders: Int = 0,
    val uploadedMedia: Int = 0,
    val downloadedMedia: Int = 0
) {
    val hasAnyChanges: Boolean
        get() = pushedNotes > 0 || pulledNotes > 0 ||
            deletedRemoteNotes > 0 || deletedLocalNotes > 0 ||
            conflictCopiesCreated > 0 || pushedFolders > 0 || pulledFolders > 0 ||
            uploadedMedia > 0 || downloadedMedia > 0

    fun toHumanSummary(): String {
        if (!hasAnyChanges) return "已是最新，无需同步"
        val parts = mutableListOf<String>()
        if (pushedNotes > 0) parts.add("上传 $pushedNotes 篇")
        if (pulledNotes > 0) parts.add("拉取 $pulledNotes 篇")
        if (deletedRemoteNotes > 0 || deletedLocalNotes > 0) {
            parts.add("删除 ${deletedRemoteNotes + deletedLocalNotes} 篇")
        }
        if (conflictCopiesCreated > 0) parts.add("冲突副本 $conflictCopiesCreated 篇")
        if (pushedFolders > 0 || pulledFolders > 0) {
            parts.add("文件夹 ${pushedFolders + pulledFolders} 项")
        }
        if (uploadedMedia > 0 || downloadedMedia > 0) {
            parts.add("媒体 ${uploadedMedia + downloadedMedia} 个")
        }
        return parts.joinToString(" · ")
    }
}

enum class SyncStatus {
    IDLE,
    SYNCING,
    SUCCESS,
    ERROR,
    WAITING_WIFI
}

data class SyncUiState(
    val status: SyncStatus = SyncStatus.IDLE,
    val stageMessage: String = "",
    val lastSyncTimeIso: String = "",
    val lastSummary: String = "",
    val lastError: String? = null,
    val isTestingConnection: Boolean = false,
    val testConnectionResult: Result<String>? = null
)

interface SyncChangeNotifier {
    fun onLocalDataMutated()
}
