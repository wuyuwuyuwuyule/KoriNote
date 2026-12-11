package org.yangdai.kori.data.sync

import kotlinx.serialization.Serializable
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.TodoEntity

enum class CloudSyncProvider(
    val id: String,
    val displayName: String,
    val isUiVisible: Boolean = true
) {
    WEBDAV("webdav", "WebDAV", isUiVisible = true),
    GITHUB("github", "GitHub", isUiVisible = true),
    ONEDRIVE("onedrive", "OneDrive", isUiVisible = false);

    companion object {
        val visibleEntries: List<CloudSyncProvider>
            get() = entries.filter { it.isUiVisible }

        fun fromId(id: String): CloudSyncProvider =
            entries.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) } ?: WEBDAV
    }
}

data class WebDavConfig(
    val serverUrl: String = "",
    val remoteDir: String = DEFAULT_REMOTE_DIR,
    val username: String = "",
    val password: String = ""
) {
    val normalizedServerUrl: String
        get() = serverUrl.trim().trimEnd('/')

    val normalizedRemoteDir: String
        get() = remoteDir.trim().replace('\\', '/').trim('/')
            .ifBlank { DEFAULT_REMOTE_DIR }

    val hasValidServerUrl: Boolean
        get() = normalizedServerUrl.startsWith("http://", ignoreCase = true) ||
            normalizedServerUrl.startsWith("https://", ignoreCase = true)

    val isConfigured: Boolean
        get() = hasValidServerUrl && username.isNotBlank() && password.isNotBlank()

    val displayTarget: String
        get() = "$normalizedServerUrl/$normalizedRemoteDir"

    companion object {
        const val DEFAULT_REMOTE_DIR = "KoriNote"
        const val JIANGUOYUN_URL = "https://dav.jianguoyun.com/dav/"
    }
}

data class GitHubSyncConfig(
    val repository: String = "",
    val branch: String = DEFAULT_BRANCH,
    val remoteDir: String = DEFAULT_REMOTE_DIR,
    val token: String = ""
) {
    /**
     * Normalizes inputs like "https://github.com/user/repo.git", "github.com/user/repo",
     * or "user/repo" into "user/repo".
     */
    val normalizedRepository: String
        get() {
            var raw = repository.trim()
            raw = raw.removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .trim('/')
                .removeSuffix(".git")
            val parts = raw.split('/').filter { it.isNotBlank() }
            return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else raw
        }

    val owner: String
        get() = normalizedRepository.substringBefore('/', "")

    val repoName: String
        get() = normalizedRepository.substringAfter('/', "").substringBefore('/')

    val normalizedBranch: String
        get() = branch.trim().ifBlank { DEFAULT_BRANCH }

    val normalizedRemoteDir: String
        get() = remoteDir.trim().replace('\\', '/').trim('/')

    val isConfigured: Boolean
        get() = owner.isNotBlank() && repoName.isNotBlank() && token.isNotBlank()

    val displayTarget: String
        get() = buildString {
            append(normalizedRepository)
            append(" (")
            append(normalizedBranch)
            append(")")
            if (normalizedRemoteDir.isNotBlank()) {
                append(" · ")
                append(normalizedRemoteDir)
            }
        }

    companion object {
        const val DEFAULT_BRANCH = "main"
        const val DEFAULT_REMOTE_DIR = "KoriNote"
        const val MAX_SINGLE_MEDIA_BYTES = 50L * 1024L * 1024L
    }
}

data class OneDriveSyncConfig(
    val clientId: String = "",
    val remoteDir: String = DEFAULT_REMOTE_DIR,
    val accountEmail: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val accessTokenExpiresAtMs: Long = 0L
) {
    val normalizedClientId: String
        get() = clientId.trim()

    val normalizedRemoteDir: String
        get() = remoteDir.trim().replace('\\', '/').trim('/')

    val isSignedIn: Boolean
        get() = refreshToken.isNotBlank() || accessToken.isNotBlank()

    val isConfigured: Boolean
        get() = normalizedClientId.isNotBlank() && isSignedIn

    val displayTarget: String
        get() {
            val accountPart = accountEmail.ifBlank { "Microsoft 账号" }
            val folderPart = if (normalizedRemoteDir.isBlank()) {
                "Apps/KoriNote"
            } else {
                "Apps/KoriNote/$normalizedRemoteDir"
            }
            return "$accountPart · $folderPart"
        }

    companion object {
        const val DEFAULT_REMOTE_DIR = "KoriNote"
        const val REDIRECT_URI = "korinote://oauth/onedrive"
        const val SCOPES = "Files.ReadWrite.AppFolder offline_access User.Read"
    }
}

data class OneDriveAuthTokens(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val accountEmail: String = ""
)

data class CloudSyncConfig(
    val activeProvider: CloudSyncProvider = CloudSyncProvider.WEBDAV,
    val enabled: Boolean = false,
    val autoSyncEnabled: Boolean = true,
    val wifiOnly: Boolean = false,
    val webDav: WebDavConfig = WebDavConfig(),
    val gitHub: GitHubSyncConfig = GitHubSyncConfig(),
    val oneDrive: OneDriveSyncConfig = OneDriveSyncConfig()
) {
    fun isProviderConfigured(provider: CloudSyncProvider): Boolean = when (provider) {
        CloudSyncProvider.WEBDAV -> webDav.isConfigured
        CloudSyncProvider.GITHUB -> gitHub.isConfigured
        CloudSyncProvider.ONEDRIVE -> oneDrive.isConfigured
    }

    val isConfigured: Boolean
        get() = isProviderConfigured(activeProvider)

    val isReadyToSync: Boolean
        get() = enabled && isConfigured

    val activeTargetDisplay: String
        get() = when (activeProvider) {
            CloudSyncProvider.WEBDAV -> webDav.displayTarget
            CloudSyncProvider.GITHUB -> gitHub.displayTarget
            CloudSyncProvider.ONEDRIVE -> oneDrive.displayTarget
        }
}

class CloudSyncHttpException(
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
data class SyncTodoPayload(
    val todo: TodoEntity,
    val hash: String,
    val updatedAt: String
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
    val mediaManifest: Map<String, Long> = emptyMap(),
    val todos: Map<String, SyncTodoPayload> = emptyMap(),
    val todoTombstones: Map<String, String> = emptyMap()
)

data class SyncReport(
    val pushedNotes: Int = 0,
    val pulledNotes: Int = 0,
    val deletedRemoteNotes: Int = 0,
    val deletedLocalNotes: Int = 0,
    val conflictCopiesCreated: Int = 0,
    val pushedFolders: Int = 0,
    val pulledFolders: Int = 0,
    val pushedTodos: Int = 0,
    val pulledTodos: Int = 0,
    val deletedRemoteTodos: Int = 0,
    val deletedLocalTodos: Int = 0,
    val uploadedMedia: Int = 0,
    val downloadedMedia: Int = 0
) {
    val hasAnyChanges: Boolean
        get() = pushedNotes > 0 || pulledNotes > 0 ||
            deletedRemoteNotes > 0 || deletedLocalNotes > 0 ||
            conflictCopiesCreated > 0 || pushedFolders > 0 || pulledFolders > 0 ||
            pushedTodos > 0 || pulledTodos > 0 ||
            deletedRemoteTodos > 0 || deletedLocalTodos > 0 ||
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
        val todoChanges = pushedTodos + pulledTodos + deletedRemoteTodos + deletedLocalTodos
        if (todoChanges > 0) {
            parts.add("待办 $todoChanges 项")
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
    val testConnectionResult: Result<String>? = null,
    val isSigningInOneDrive: Boolean = false,
    val oneDriveAuthError: String? = null
)

interface SyncChangeNotifier {
    fun onLocalDataMutated()
}
