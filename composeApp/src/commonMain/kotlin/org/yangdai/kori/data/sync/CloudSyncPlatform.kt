package org.yangdai.kori.data.sync

interface CloudSyncTransport {
    val provider: CloudSyncProvider
    val isSupported: Boolean

    /**
     * Optional session lifecycle hook invoked before a sync run starts.
     * For example, GitHub fetches the branch ref + recursive tree once,
     * and OneDrive ensures a fresh OAuth access token.
     */
    suspend fun beginSyncSession(config: CloudSyncConfig): Result<Unit> = Result.success(Unit)

    /**
     * Flushes the updated sync_index.json (checkpoint or final commit).
     * Transports that batch changes atomically (such as GitHub Git Data API)
     * commit all staged blobs/deletions together with the index file here.
     */
    suspend fun commitCheckpoint(
        config: CloudSyncConfig,
        indexRelativePath: String,
        indexBytes: ByteArray,
        commitMessage: String
    ): Result<Unit> = putBytes(config, indexRelativePath, indexBytes)

    /**
     * Optional cleanup hook always invoked in a finally block after a sync run.
     */
    suspend fun endSyncSession(config: CloudSyncConfig) = Unit

    /**
     * Validates remote credentials and directory/repository accessibility.
     * Returns a user-facing success message on success.
     */
    suspend fun testConnection(config: CloudSyncConfig): Result<String>

    suspend fun ensureDirectory(config: CloudSyncConfig, relativeDir: String): Result<Unit>

    /**
     * Fetches raw bytes from [relativePath] under the configured remote sync directory.
     * Returns `Result.success(null)` when the remote file does not exist (HTTP 404).
     */
    suspend fun getBytes(config: CloudSyncConfig, relativePath: String): Result<ByteArray?>

    suspend fun putBytes(
        config: CloudSyncConfig,
        relativePath: String,
        bytes: ByteArray,
        contentType: String = "application/json; charset=utf-8"
    ): Result<Unit>

    suspend fun uploadLocalMedia(
        config: CloudSyncConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Unit>

    /**
     * Downloads a remote media asset into app internal storage.
     * Returns `Result.success(false)` if the remote media file is missing (HTTP 404).
     */
    suspend fun downloadToLocalMedia(
        config: CloudSyncConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Boolean>

    /**
     * Checks whether a remote file exists and returns its byte size if available (zero body traffic).
     * Returns `Result.success(null)` when the remote file does not exist or content length is unavailable.
     */
    suspend fun getRemoteFileSize(config: CloudSyncConfig, relativePath: String): Result<Long?> =
        Result.success(null)

    /**
     * Deletes a remote file; missing files are treated as success (already deleted).
     */
    suspend fun deleteRemote(config: CloudSyncConfig, relativePath: String): Result<Unit>
}

interface CloudSyncTransportRegistry {
    val isSupported: Boolean
    fun transportFor(provider: CloudSyncProvider): CloudSyncTransport
    fun bindOneDriveTokenUpdater(updater: OneDriveTokenUpdater) = Unit
}

interface OneDriveOAuthLauncher {
    val isSupported: Boolean
    suspend fun signIn(clientId: String): Result<OneDriveAuthTokens>
    suspend fun refreshAccessToken(clientId: String, refreshToken: String): Result<OneDriveAuthTokens>
    fun cancelPendingSignIn()
}

interface OneDriveTokenUpdater {
    suspend fun onTokensRefreshed(tokens: OneDriveAuthTokens)
}

interface SyncPlatformSupport {
    val defaultOneDriveClientId: String
        get() = ""

    fun isNetworkConnected(): Boolean
    fun isWifiConnected(): Boolean
    fun encryptSecret(plain: String): String
    fun decryptSecret(cipher: String): String
    fun sha256Hex(bytes: ByteArray): String
    fun localMediaSize(relativePath: String): Long?
    fun copyLocalMedia(sourceRelativePath: String, targetRelativePath: String): Boolean
    fun deleteLocalMediaIfExists(relativePath: String)
    fun clearThumbnailCache()
}
