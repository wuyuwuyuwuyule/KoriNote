package org.yangdai.kori.data.sync

interface WebDavTransport {
    val isSupported: Boolean

    suspend fun testConnection(config: WebDavConfig): Result<Unit>

    suspend fun ensureDirectory(config: WebDavConfig, relativeDir: String): Result<Unit>

    /**
     * Fetches raw bytes from [relativePath] under the configured remote sync directory.
     * Returns `Result.success(null)` when the remote file does not exist (HTTP 404).
     */
    suspend fun getBytes(config: WebDavConfig, relativePath: String): Result<ByteArray?>

    suspend fun putBytes(
        config: WebDavConfig,
        relativePath: String,
        bytes: ByteArray,
        contentType: String = "application/json; charset=utf-8"
    ): Result<Unit>

    suspend fun uploadLocalMedia(
        config: WebDavConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Unit>

    /**
     * Downloads a remote media asset into app internal storage.
     * Returns `Result.success(false)` if the remote media file is missing (HTTP 404).
     */
    suspend fun downloadToLocalMedia(
        config: WebDavConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Boolean>

    /**
     * Checks whether a remote file exists and returns its byte size if available (zero body traffic).
     * Returns `Result.success(null)` when the remote file does not exist (HTTP 404) or the backend
     * does not expose content length.
     */
    suspend fun getRemoteFileSize(config: WebDavConfig, relativePath: String): Result<Long?> =
        Result.success(null)

    /**
     * Deletes a remote file; HTTP 404 is treated as success (already deleted).
     */
    suspend fun deleteRemote(config: WebDavConfig, relativePath: String): Result<Unit>
}

interface SyncPlatformSupport {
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
