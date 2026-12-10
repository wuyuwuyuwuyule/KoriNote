package org.yangdai.kori.data.sync

import java.security.MessageDigest

class StubWebDavTransport : WebDavTransport {
    override val isSupported: Boolean = false

    private fun unsupported(): Result<Nothing> =
        Result.failure(UnsupportedOperationException("当前平台暂不支持 WebDAV 同步"))

    override suspend fun testConnection(config: WebDavConfig): Result<Unit> = unsupported()
    override suspend fun ensureDirectory(config: WebDavConfig, relativeDir: String): Result<Unit> = unsupported()
    override suspend fun getBytes(config: WebDavConfig, relativePath: String): Result<ByteArray?> = unsupported()
    override suspend fun putBytes(
        config: WebDavConfig,
        relativePath: String,
        bytes: ByteArray,
        contentType: String
    ): Result<Unit> = unsupported()

    override suspend fun uploadLocalMedia(
        config: WebDavConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Unit> = unsupported()

    override suspend fun downloadToLocalMedia(
        config: WebDavConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Boolean> = unsupported()

    override suspend fun getRemoteFileSize(config: WebDavConfig, relativePath: String): Result<Long?> = unsupported()
    override suspend fun deleteRemote(config: WebDavConfig, relativePath: String): Result<Unit> = unsupported()
}

class StubSyncPlatformSupport : SyncPlatformSupport {
    override fun isNetworkConnected(): Boolean = true
    override fun isWifiConnected(): Boolean = true
    override fun encryptSecret(plain: String): String = plain
    override fun decryptSecret(cipher: String): String = cipher
    override fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    override fun localMediaSize(relativePath: String): Long? = null
    override fun copyLocalMedia(sourceRelativePath: String, targetRelativePath: String): Boolean = false
    override fun deleteLocalMediaIfExists(relativePath: String) = Unit
    override fun clearThumbnailCache() = Unit
}
