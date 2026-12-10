package org.yangdai.kori.data.sync

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException

class AndroidOneDriveTransport(
    private val context: Context,
    private val oauthLauncher: OneDriveOAuthLauncher
) : CloudSyncTransport {

    override val provider: CloudSyncProvider = CloudSyncProvider.ONEDRIVE
    override val isSupported: Boolean = true

    @Volatile
    var tokenUpdater: OneDriveTokenUpdater? = null

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val tokenRefreshMutex = Mutex()

    @Volatile
    private var cachedTokenClientId: String = ""

    @Volatile
    private var cachedAccessToken: String = ""

    @Volatile
    private var cachedRefreshToken: String = ""

    @Volatile
    private var cachedExpiresAtMs: Long = 0L

    private val graphClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Separate client for pre-authenticated Azure Blob Storage / OneDrive CDN URLs
     * (download redirects and resumable uploadUrl) where Authorization headers MUST NOT be sent.
     */
    private val transferClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private suspend fun ensureValidAccessToken(
        oneDrive: OneDriveSyncConfig,
        forceRefresh: Boolean = false
    ): String {
        val clientId = oneDrive.normalizedClientId
        val nowMs = System.currentTimeMillis()
        if (!forceRefresh &&
            cachedTokenClientId == clientId &&
            cachedAccessToken.isNotBlank() &&
            nowMs + TOKEN_REFRESH_LEAD_MS < cachedExpiresAtMs
        ) {
            return cachedAccessToken
        }

        if (!forceRefresh &&
            oneDrive.accessToken.isNotBlank() &&
            nowMs + TOKEN_REFRESH_LEAD_MS < oneDrive.accessTokenExpiresAtMs
        ) {
            cachedTokenClientId = clientId
            cachedAccessToken = oneDrive.accessToken
            cachedRefreshToken = oneDrive.refreshToken
            cachedExpiresAtMs = oneDrive.accessTokenExpiresAtMs
            return oneDrive.accessToken
        }

        return tokenRefreshMutex.withLock {
            val recheckNow = System.currentTimeMillis()
            if (!forceRefresh &&
                cachedTokenClientId == clientId &&
                cachedAccessToken.isNotBlank() &&
                recheckNow + TOKEN_REFRESH_LEAD_MS < cachedExpiresAtMs
            ) {
                return@withLock cachedAccessToken
            }

            val activeRefreshToken = when {
                cachedTokenClientId == clientId && cachedRefreshToken.isNotBlank() -> cachedRefreshToken
                oneDrive.refreshToken.isNotBlank() -> oneDrive.refreshToken
                else -> ""
            }
            if (activeRefreshToken.isBlank()) {
                if (!forceRefresh && oneDrive.accessToken.isNotBlank()) {
                    return@withLock oneDrive.accessToken
                }
                throw CloudSyncHttpException(401, "OneDrive 登录状态已失效，请在设置中重新登录 Microsoft 账号")
            }

            val refreshed = oauthLauncher.refreshAccessToken(clientId, activeRefreshToken).getOrThrow()
            cachedTokenClientId = clientId
            cachedAccessToken = refreshed.accessToken
            cachedRefreshToken = refreshed.refreshToken
            cachedExpiresAtMs = refreshed.expiresAtMs
            runCatching { tokenUpdater?.onTokensRefreshed(refreshed) }
            refreshed.accessToken
        }
    }

    private suspend fun <T> withValidToken(
        oneDrive: OneDriveSyncConfig,
        block: (accessToken: String) -> T
    ): T {
        val firstToken = ensureValidAccessToken(oneDrive, forceRefresh = false)
        return try {
            block(firstToken)
        } catch (e: CloudSyncHttpException) {
            if (e.statusCode == 401 && oneDrive.refreshToken.isNotBlank()) {
                val freshToken = ensureValidAccessToken(oneDrive, forceRefresh = true)
                block(freshToken)
            } else {
                throw e
            }
        }
    }

    private fun buildAppRootPathUrl(
        oneDrive: OneDriveSyncConfig,
        relativePath: String,
        suffix: String = ""
    ): String {
        val segments = buildList {
            oneDrive.normalizedRemoteDir.split('/').filter { it.isNotBlank() }.forEach { add(it) }
            relativePath.replace('\\', '/').split('/').filter { it.isNotBlank() }.forEach { add(it) }
        }
        if (segments.isEmpty()) {
            return if (suffix.isEmpty()) APPROOT_BASE else "$APPROOT_BASE/$suffix"
        }
        val encodedPath = segments.joinToString("/") { Uri.encode(it) }
        return if (suffix.isEmpty()) {
            "$APPROOT_BASE:/$encodedPath:"
        } else {
            "$APPROOT_BASE:/$encodedPath:/$suffix"
        }
    }

    private fun parseRetryAfterSeconds(resp: Response): Long? =
        resp.header("Retry-After")?.trim()?.toLongOrNull()?.takeIf { it > 0L }

    private fun mapHttpError(resp: Response, hint: String = ""): CloudSyncHttpException {
        val code = resp.code
        val retryAfter = parseRetryAfterSeconds(resp)
        val bodyText = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
        val apiMsg = runCatching {
            json.decodeFromString<GraphErrorEnvelope>(bodyText).error?.message
        }.getOrNull().orEmpty()

        val msg = when (code) {
            401 -> "OneDrive 授权已过期（401），请重新登录 Microsoft 账号"
            403 -> "OneDrive 无访问权限（403）：请确认 Azure 应用已授予 Files.ReadWrite.AppFolder 权限"
            404 -> "OneDrive 路径不存在（404）：$hint"
            409 -> "OneDrive 资源冲突（409），请稍后重试"
            413 -> "单个文件体积过大（413）"
            423 -> "OneDrive 文件被锁定（423），请稍后重试"
            429 -> "OneDrive 请求过于频繁（429），已触发限流，请稍后再试"
            503 -> "OneDrive 服务暂时不可用（503），请稍后再试"
            507 -> "OneDrive 存储空间不足（507）"
            in 500..599 -> "OneDrive 服务器异常（$code），请稍后再试"
            else -> "OneDrive 请求失败（HTTP $code）${if (apiMsg.isNotBlank()) "：$apiMsg" else ""}"
        }
        return CloudSyncHttpException(code, msg, retryAfter)
    }

    private fun mapThrowable(t: Throwable): Throwable = when (t) {
        is CloudSyncHttpException -> t
        is IllegalArgumentException -> t
        is IllegalStateException -> t
        is UnknownHostException -> IOException("无法连接 OneDrive（graph.microsoft.com），请检查网络", t)
        is SocketTimeoutException -> IOException("连接 OneDrive 超时，请稍后重试", t)
        is SSLHandshakeException -> IOException("OneDrive HTTPS 证书校验失败，请检查网络环境", t)
        is IOException -> IOException("OneDrive 网络请求失败：${t.message ?: "请检查网络"}", t)
        else -> t
    }

    private fun resolveSafeLocalMediaFile(relativePath: String): File {
        val cleaned = relativePath.replace('\\', '/').trimStart('/')
        require(cleaned.isNotEmpty() && !cleaned.split('/').any { it.isEmpty() || it == "." || it == ".." }) {
            "非法本地媒体路径：$relativePath"
        }
        val rootCanonical = context.filesDir.canonicalPath
        val target = File(context.filesDir, cleaned)
        require(target.canonicalPath.startsWith(rootCanonical)) {
            "非法本地媒体路径越界：$relativePath"
        }
        return target
    }

    override suspend fun beginSyncSession(config: CloudSyncConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ensureValidAccessToken(config.oneDrive, forceRefresh = false)
            Unit
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun testConnection(config: CloudSyncConfig): Result<String> = withContext(Dispatchers.IO) {
        val od = config.oneDrive
        runCatching {
            require(od.isConfigured) { "请先完成 Microsoft 账号授权登录" }
            withValidToken(od) { token ->
                val rootReq = Request.Builder()
                    .url("$APPROOT_BASE?\$select=id,name")
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                val appFolderName = graphClient.newCall(rootReq).execute().use { resp ->
                    if (resp.code !in 200..299) {
                        throw mapHttpError(resp, "special/approot")
                    }
                    val body = resp.body?.string().orEmpty()
                    runCatching { json.decodeFromString<GraphDriveItem>(body).name }.getOrNull()
                        ?.takeIf { it.isNotBlank() } ?: "KoriNote"
                }

                // Verify sync_index.json read access (200 or 404 both indicate valid access)
                val indexUrl = "${buildAppRootPathUrl(od, CloudSyncEngine.INDEX_FILE)}?\$select=id,size"
                val indexReq = Request.Builder()
                    .url(indexUrl)
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                graphClient.newCall(indexReq).execute().use { resp ->
                    if (resp.code !in 200..299 && resp.code != 404) {
                        throw mapHttpError(resp, CloudSyncEngine.INDEX_FILE)
                    }
                }
                val folderDisplay = if (od.normalizedRemoteDir.isBlank()) {
                    "Apps/$appFolderName"
                } else {
                    "Apps/$appFolderName/${od.normalizedRemoteDir}"
                }
                "连接成功：OneDrive 应用目录（$folderDisplay）可正常读写"
            }
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun ensureDirectory(config: CloudSyncConfig, relativeDir: String): Result<Unit> =
        Result.success(Unit) // Microsoft Graph path uploads auto-create intermediate folders

    override suspend fun getBytes(config: CloudSyncConfig, relativePath: String): Result<ByteArray?> =
        withContext(Dispatchers.IO) {
            val od = config.oneDrive
            runCatching {
                withValidToken(od) { token ->
                    val url = buildAppRootPathUrl(od, relativePath, "content")
                    val req = Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $token")
                        .get()
                        .build()
                    graphClient.newCall(req).execute().use { resp ->
                        when (resp.code) {
                            404 -> null
                            in 200..299 -> resp.body?.bytes() ?: ByteArray(0)
                            301, 302, 303, 307, 308 -> {
                                val location = resp.header("Location")
                                    ?: throw IOException("OneDrive 下载重定向缺少 Location")
                                val dlReq = Request.Builder().url(location).get().build()
                                transferClient.newCall(dlReq).execute().use { dlResp ->
                                    when {
                                        dlResp.code == 404 -> null
                                        dlResp.code in 200..299 -> dlResp.body?.bytes() ?: ByteArray(0)
                                        else -> throw mapHttpError(dlResp, relativePath)
                                    }
                                }
                            }
                            else -> throw mapHttpError(resp, relativePath)
                        }
                    }
                }
            }.recoverCatching { throw mapThrowable(it) }
        }

    override suspend fun putBytes(
        config: CloudSyncConfig,
        relativePath: String,
        bytes: ByteArray,
        contentType: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val od = config.oneDrive
        runCatching {
            withValidToken(od) { token ->
                if (bytes.size.toLong() <= SIMPLE_UPLOAD_LIMIT_BYTES) {
                    val url = buildAppRootPathUrl(od, relativePath, "content")
                    val req = Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $token")
                        .put(bytes.toRequestBody(contentType.toMediaType()))
                        .build()
                    graphClient.newCall(req).execute().use { resp ->
                        if (resp.code !in 200..299) {
                            throw mapHttpError(resp, relativePath)
                        }
                    }
                } else {
                    val tempFile = File.createTempFile("od_put_", ".bin", context.cacheDir)
                    try {
                        tempFile.writeBytes(bytes)
                        uploadFileViaSessionSync(od, token, relativePath, tempFile)
                    } finally {
                        tempFile.delete()
                    }
                }
            }
            Unit
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun uploadLocalMedia(
        config: CloudSyncConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val od = config.oneDrive
        runCatching {
            val localFile = resolveSafeLocalMediaFile(localMediaRelativePath)
            if (!localFile.exists() || !localFile.isFile) {
                return@runCatching
            }
            withValidToken(od) { token ->
                if (localFile.length() <= SIMPLE_UPLOAD_LIMIT_BYTES) {
                    val url = buildAppRootPathUrl(od, remoteRelativePath, "content")
                    val req = Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $token")
                        .put(localFile.asRequestBody(OCTET_STREAM))
                        .build()
                    graphClient.newCall(req).execute().use { resp ->
                        if (resp.code !in 200..299) {
                            throw mapHttpError(resp, remoteRelativePath)
                        }
                    }
                } else {
                    uploadFileViaSessionSync(od, token, remoteRelativePath, localFile)
                }
            }
            Unit
        }.recoverCatching { throw mapThrowable(it) }
    }

    /**
     * Uploads files larger than 4 MiB using Microsoft Graph resumable Upload Sessions
     * in 320 KiB-aligned chunks (3.2 MiB per request) with O(1) memory footprint.
     */
    private fun uploadFileViaSessionSync(
        oneDrive: OneDriveSyncConfig,
        accessToken: String,
        remoteRelativePath: String,
        localFile: File
    ) {
        val totalSize = localFile.length()
        if (totalSize <= 0L) return

        val createUrl = buildAppRootPathUrl(oneDrive, remoteRelativePath, "createUploadSession")
        val createBody = """{"item":{"@microsoft.graph.conflictBehavior":"replace"}}"""
            .toRequestBody(JSON_MEDIA_TYPE)
        val createReq = Request.Builder()
            .url(createUrl)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .post(createBody)
            .build()

        val uploadUrl = graphClient.newCall(createReq).execute().use { resp ->
            if (resp.code !in 200..299) {
                throw mapHttpError(resp, remoteRelativePath)
            }
            val body = resp.body?.string().orEmpty()
            json.decodeFromString<UploadSessionResponse>(body).uploadUrl
                .takeIf { it.isNotBlank() }
                ?: throw IOException("OneDrive 创建分片上传会话未返回 uploadUrl")
        }

        val buffer = ByteArray(UPLOAD_CHUNK_SIZE)
        FileInputStream(localFile).use { fis ->
            var offset = 0L
            while (offset < totalSize) {
                var chunkLen = 0
                while (chunkLen < buffer.size && offset + chunkLen < totalSize) {
                    val read = fis.read(buffer, chunkLen, buffer.size - chunkLen)
                    if (read <= 0) break
                    chunkLen += read
                }
                if (chunkLen <= 0) break

                val endInclusive = offset + chunkLen - 1L
                val chunkBody = buffer.toRequestBody(OCTET_STREAM, 0, chunkLen)
                val chunkReq = Request.Builder()
                    .url(uploadUrl)
                    .header("Content-Range", "bytes $offset-$endInclusive/$totalSize")
                    .put(chunkBody)
                    .build()

                transferClient.newCall(chunkReq).execute().use { resp ->
                    if (resp.code !in 200..299) {
                        throw mapHttpError(resp, "$remoteRelativePath (chunk $offset-$endInclusive)")
                    }
                }
                offset += chunkLen
            }
        }
    }

    override suspend fun getRemoteFileSize(
        config: CloudSyncConfig,
        relativePath: String
    ): Result<Long?> = withContext(Dispatchers.IO) {
        val od = config.oneDrive
        runCatching {
            withValidToken(od) { token ->
                val url = "${buildAppRootPathUrl(od, relativePath)}?\$select=size"
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                graphClient.newCall(req).execute().use { resp ->
                    when {
                        resp.code == 404 -> null
                        resp.code in 200..299 -> {
                            val body = resp.body?.string().orEmpty()
                            runCatching { json.decodeFromString<GraphDriveItem>(body).size }.getOrNull()
                        }
                        else -> throw mapHttpError(resp, relativePath)
                    }
                }
            }
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun downloadToLocalMedia(
        config: CloudSyncConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val od = config.oneDrive
        runCatching {
            val targetFile = resolveSafeLocalMediaFile(localMediaRelativePath)
            withValidToken(od) { token ->
                val url = buildAppRootPathUrl(od, remoteRelativePath, "content")
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                graphClient.newCall(req).execute().use { resp ->
                    when (resp.code) {
                        404 -> false
                        in 200..299 -> streamResponseToFile(resp, targetFile)
                        301, 302, 303, 307, 308 -> {
                            val location = resp.header("Location")
                                ?: throw IOException("OneDrive 下载重定向缺少 Location")
                            val dlReq = Request.Builder().url(location).get().build()
                            transferClient.newCall(dlReq).execute().use { dlResp ->
                                when {
                                    dlResp.code == 404 -> false
                                    dlResp.code in 200..299 -> streamResponseToFile(dlResp, targetFile)
                                    else -> throw mapHttpError(dlResp, remoteRelativePath)
                                }
                            }
                        }
                        else -> throw mapHttpError(resp, remoteRelativePath)
                    }
                }
            }
        }.recoverCatching { throw mapThrowable(it) }
    }

    private fun streamResponseToFile(resp: Response, targetFile: File): Boolean {
        val body = resp.body ?: return false
        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.sync.tmp")
        return try {
            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            true
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    override suspend fun deleteRemote(config: CloudSyncConfig, relativePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val od = config.oneDrive
            runCatching {
                withValidToken(od) { token ->
                    val url = buildAppRootPathUrl(od, relativePath)
                    val req = Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $token")
                        .delete()
                        .build()
                    graphClient.newCall(req).execute().use { resp ->
                        if (resp.code !in 200..299 && resp.code != 404) {
                            throw mapHttpError(resp, relativePath)
                        }
                    }
                }
                Unit
            }.recoverCatching { throw mapThrowable(it) }
        }

    @Serializable
    private data class GraphErrorBody(
        val code: String = "",
        val message: String = ""
    )

    @Serializable
    private data class GraphErrorEnvelope(
        val error: GraphErrorBody? = null
    )

    @Serializable
    private data class GraphDriveItem(
        val id: String = "",
        val name: String = "",
        val size: Long? = null
    )

    @Serializable
    private data class UploadSessionResponse(
        val uploadUrl: String = ""
    )

    companion object {
        private const val APPROOT_BASE = "https://graph.microsoft.com/v1.0/me/drive/special/approot"
        private const val TOKEN_REFRESH_LEAD_MS = 120_000L
        private const val SIMPLE_UPLOAD_LIMIT_BYTES = 4L * 1024L * 1024L
        // Must be an exact multiple of 320 KiB per Microsoft Graph upload session requirements
        private const val UPLOAD_CHUNK_SIZE = 10 * 320 * 1024
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val OCTET_STREAM = "application/octet-stream".toMediaType()
    }
}
