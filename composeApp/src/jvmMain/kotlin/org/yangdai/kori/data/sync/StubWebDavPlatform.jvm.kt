package org.yangdai.kori.data.sync

import java.security.MessageDigest

class StubCloudSyncTransport(
    override val provider: CloudSyncProvider
) : CloudSyncTransport {
    override val isSupported: Boolean = false

    private fun unsupported(): Result<Nothing> =
        Result.failure(UnsupportedOperationException("当前平台暂不支持云同步"))

    override suspend fun testConnection(config: CloudSyncConfig): Result<String> = unsupported()
    override suspend fun ensureDirectory(config: CloudSyncConfig, relativeDir: String): Result<Unit> = unsupported()
    override suspend fun getBytes(config: CloudSyncConfig, relativePath: String): Result<ByteArray?> = unsupported()
    override suspend fun putBytes(
        config: CloudSyncConfig,
        relativePath: String,
        bytes: ByteArray,
        contentType: String
    ): Result<Unit> = unsupported()

    override suspend fun uploadLocalMedia(
        config: CloudSyncConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Unit> = unsupported()

    override suspend fun downloadToLocalMedia(
        config: CloudSyncConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Boolean> = unsupported()

    override suspend fun getRemoteFileSize(config: CloudSyncConfig, relativePath: String): Result<Long?> = unsupported()
    override suspend fun deleteRemote(config: CloudSyncConfig, relativePath: String): Result<Unit> = unsupported()
}

class StubCloudSyncTransportRegistry : CloudSyncTransportRegistry {
    override val isSupported: Boolean = false
    override fun transportFor(provider: CloudSyncProvider): CloudSyncTransport = StubCloudSyncTransport(provider)
}

class StubOneDriveOAuthLauncher : OneDriveOAuthLauncher {
    override val isSupported: Boolean = false
    override suspend fun signIn(clientId: String): Result<OneDriveAuthTokens> =
        Result.failure(UnsupportedOperationException("当前平台暂不支持 OneDrive OAuth 登录"))

    override suspend fun refreshAccessToken(clientId: String, refreshToken: String): Result<OneDriveAuthTokens> =
        Result.failure(UnsupportedOperationException("当前平台暂不支持 OneDrive OAuth 登录"))

    override fun cancelPendingSignIn() = Unit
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
