package org.yangdai.kori.data.sync

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException

class AndroidWebDavTransport(
    private val context: Context
) : CloudSyncTransport {

    override val provider: CloudSyncProvider = CloudSyncProvider.WEBDAV
    override val isSupported: Boolean = true

    /**
     * Caches remote directory URLs already confirmed to exist (per server + user)
     * so creating nested directories like `media/<noteId>/` does not repeatedly send
     * redundant MKCOL requests for parent folders (`KoriNote/`, `KoriNote/media/`).
     * Automatically invalidated and retried if a PUT ever returns HTTP 404/409.
     */
    private val ensuredDirKeys = ConcurrentHashMap.newKeySet<String>()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun buildAuthHeader(config: WebDavConfig): String =
        Credentials.basic(config.username.trim(), config.password, Charsets.UTF_8)

    private fun buildUrl(config: WebDavConfig, relativePath: String = "", trailingSlash: Boolean = false): String {
        val base = config.normalizedServerUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("服务器地址格式不正确，请以 https:// 或 http:// 开头")
        val builder = base.newBuilder()
        val fullSegments = buildList {
            config.normalizedRemoteDir.split('/').filter { it.isNotBlank() }.forEach { add(it) }
            relativePath.replace('\\', '/').split('/').filter { it.isNotBlank() }.forEach { add(it) }
        }
        for (segment in fullSegments) {
            builder.addPathSegment(segment)
        }
        val built = builder.build().toString()
        return if (trailingSlash && !built.endsWith('/')) "$built/" else built
    }

    private fun buildBaseOnlyUrl(config: WebDavConfig): String {
        val base = config.normalizedServerUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("服务器地址格式不正确，请以 https:// 或 http:// 开头")
        val built = base.toString()
        return if (built.endsWith('/')) built else "$built/"
    }

    private fun configCachePrefix(config: WebDavConfig): String =
        "${config.normalizedServerUrl}|${config.username.trim()}|"

    private fun invalidateDirectoryCache(config: WebDavConfig) {
        val prefix = configCachePrefix(config)
        val it = ensuredDirKeys.iterator()
        while (it.hasNext()) {
            if (it.next().startsWith(prefix)) {
                it.remove()
            }
        }
    }

    private fun parseRetryAfterSeconds(header: String?): Long? =
        header?.trim()?.toLongOrNull()?.takeIf { it > 0L }

    private fun mapHttpError(
        code: Int,
        pathHint: String = "",
        retryAfterSeconds: Long? = null
    ): CloudSyncHttpException {
        val msg = when (code) {
            401 -> "认证失败（401）：请检查账号或应用密码（坚果云需使用应用密码）"
            403 -> "无访问权限（403）：请检查账号权限或目录设置"
            404 -> "路径不存在（404）：请检查服务器地址或目录 $pathHint"
            405 -> "服务器拒绝该操作（405），请检查 WebDAV 地址是否正确"
            409 -> "父目录不存在或路径冲突（409）"
            423 -> "云端资源被锁定（423），请稍后重试"
            429 -> "请求过于频繁（429）：网盘触发限流，请稍后再试"
            503 -> "服务暂时不可用或触发限流（503），请稍后再试"
            507 -> "云端存储空间不足（507）"
            in 500..599 -> "云端服务器异常（$code），请稍后再试"
            else -> "WebDAV 请求失败（HTTP $code）"
        }
        return CloudSyncHttpException(code, msg, retryAfterSeconds)
    }

    private fun mapThrowable(t: Throwable): Throwable = when (t) {
        is CloudSyncHttpException -> t
        is IllegalArgumentException -> t
        is UnknownHostException -> IOException("无法连接服务器：域名无法解析，请检查网络或地址", t)
        is SocketTimeoutException -> IOException("连接超时：请检查网络或服务器响应状态", t)
        is SSLHandshakeException -> IOException("HTTPS 证书校验失败：请检查服务器 TLS 证书", t)
        is IOException -> IOException("网络请求失败：${t.message ?: "请检查网络连接"}", t)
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

    private fun ensureDirectoryChainSync(config: WebDavConfig, relativeDir: String) {
        val auth = buildAuthHeader(config)
        val segments = buildList {
            config.normalizedRemoteDir.split('/').filter { it.isNotBlank() }.forEach { add(it) }
            relativeDir.replace('\\', '/').split('/').filter { it.isNotBlank() }.forEach { add(it) }
        }
        if (segments.isEmpty()) return

        val base = config.normalizedServerUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("服务器地址格式不正确")
        val prefix = configCachePrefix(config)
        val accumulated = mutableListOf<String>()
        for (segment in segments) {
            accumulated.add(segment)
            val builder = base.newBuilder()
            accumulated.forEach { builder.addPathSegment(it) }
            val url = builder.build().toString().let { if (it.endsWith('/')) it else "$it/" }
            val cacheKey = prefix + url
            if (ensuredDirKeys.contains(cacheKey)) {
                continue
            }
            val req = Request.Builder()
                .url(url)
                .header("Authorization", auth)
                .method("MKCOL", ByteArray(0).toRequestBody(null))
                .build()
            client.newCall(req).execute().use { resp ->
                val code = resp.code
                // 201 Created, 200 OK, 204 No Content, 301/302, 405 Method Not Allowed (already exists)
                if (code in 200..299 || code == 301 || code == 302 || code == 405) {
                    ensuredDirKeys.add(cacheKey)
                } else {
                    throw mapHttpError(
                        code,
                        accumulated.joinToString("/"),
                        parseRetryAfterSeconds(resp.header("Retry-After"))
                    )
                }
            }
        }
    }

    override suspend fun testConnection(config: CloudSyncConfig): Result<String> = withContext(Dispatchers.IO) {
        val dav = config.webDav
        runCatching {
            val auth = buildAuthHeader(dav)
            val baseUrl = buildBaseOnlyUrl(dav)
            val propfindBody = """
                <?xml version="1.0" encoding="utf-8"?>
                <d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/></d:prop></d:propfind>
            """.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType())

            val probeReq = Request.Builder()
                .url(baseUrl)
                .header("Authorization", auth)
                .header("Depth", "0")
                .method("PROPFIND", propfindBody)
                .build()

            client.newCall(probeReq).execute().use { resp ->
                val code = resp.code
                if (code !in 200..299 && code != 207) {
                    // Some servers disallow PROPFIND at root but allow direct MKCOL/GET under remoteDir
                    if (code == 401 || code == 403 || code == 429 || code in 500..599) {
                        throw mapHttpError(code, retryAfterSeconds = parseRetryAfterSeconds(resp.header("Retry-After")))
                    }
                }
            }

            // Always bypass stale cache when explicitly testing connection
            invalidateDirectoryCache(dav)
            // Ensure target sync folder exists and is writable
            ensureDirectoryChainSync(dav, "")

            // Verify read permission on sync_index.json (200 or 404 both indicate valid access)
            val indexUrl = buildUrl(dav, "sync_index.json")
            val getReq = Request.Builder()
                .url(indexUrl)
                .header("Authorization", auth)
                .get()
                .build()
            client.newCall(getReq).execute().use { resp ->
                val code = resp.code
                if (code !in 200..299 && code != 404) {
                    throw mapHttpError(
                        code,
                        "sync_index.json",
                        parseRetryAfterSeconds(resp.header("Retry-After"))
                    )
                }
            }
            "连接成功，WebDAV 目录读写正常"
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun ensureDirectory(config: CloudSyncConfig, relativeDir: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureDirectoryChainSync(config.webDav, relativeDir)
            }.recoverCatching { throw mapThrowable(it) }
        }

    override suspend fun getBytes(config: CloudSyncConfig, relativePath: String): Result<ByteArray?> =
        withContext(Dispatchers.IO) {
            val dav = config.webDav
            runCatching {
                val url = buildUrl(dav, relativePath)
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", buildAuthHeader(dav))
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    when {
                        resp.code == 404 -> null
                        resp.code in 200..299 -> resp.body?.bytes() ?: ByteArray(0)
                        else -> throw mapHttpError(
                            resp.code,
                            relativePath,
                            parseRetryAfterSeconds(resp.header("Retry-After"))
                        )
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
        val dav = config.webDav
        runCatching {
            val url = buildUrl(dav, relativePath)
            val auth = buildAuthHeader(dav)
            val mediaType = contentType.toMediaType()
            fun executePut(): Pair<Int, Long?> {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", auth)
                    .put(bytes.toRequestBody(mediaType))
                    .build()
                return client.newCall(req).execute().use { resp ->
                    resp.code to parseRetryAfterSeconds(resp.header("Retry-After"))
                }
            }

            var (code, retryAfter) = executePut()
            if (code == 404 || code == 409) {
                // Parent folder might have been deleted externally while cached; recreate and retry once
                invalidateDirectoryCache(dav)
                val parentDir = relativePath.replace('\\', '/').trim('/').substringBeforeLast('/', "")
                ensureDirectoryChainSync(dav, parentDir)
                val retried = executePut()
                code = retried.first
                retryAfter = retried.second
            }
            if (code !in 200..299) {
                throw mapHttpError(code, relativePath, retryAfter)
            }
            Unit
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun uploadLocalMedia(
        config: CloudSyncConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val dav = config.webDav
        runCatching {
            val localFile = resolveSafeLocalMediaFile(localMediaRelativePath)
            if (!localFile.exists() || !localFile.isFile) {
                return@runCatching
            }
            val url = buildUrl(dav, remoteRelativePath)
            val auth = buildAuthHeader(dav)
            val octetType = "application/octet-stream".toMediaType()
            fun executePut(): Pair<Int, Long?> {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", auth)
                    .put(localFile.asRequestBody(octetType))
                    .build()
                return client.newCall(req).execute().use { resp ->
                    resp.code to parseRetryAfterSeconds(resp.header("Retry-After"))
                }
            }

            var (code, retryAfter) = executePut()
            if (code == 404 || code == 409) {
                invalidateDirectoryCache(dav)
                val parentDir = remoteRelativePath.replace('\\', '/').trim('/').substringBeforeLast('/', "")
                ensureDirectoryChainSync(dav, parentDir)
                val retried = executePut()
                code = retried.first
                retryAfter = retried.second
            }
            if (code !in 200..299) {
                throw mapHttpError(code, remoteRelativePath, retryAfter)
            }
            Unit
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun getRemoteFileSize(
        config: CloudSyncConfig,
        relativePath: String
    ): Result<Long?> = withContext(Dispatchers.IO) {
        val dav = config.webDav
        runCatching {
            val url = buildUrl(dav, relativePath)
            val req = Request.Builder()
                .url(url)
                .header("Authorization", buildAuthHeader(dav))
                .head()
                .build()
            client.newCall(req).execute().use { resp ->
                when {
                    resp.code == 404 || resp.code == 405 || resp.code == 501 -> null
                    resp.code in 200..299 -> {
                        resp.header("Content-Length")?.trim()?.toLongOrNull()?.takeIf { it >= 0L }
                    }
                    else -> throw mapHttpError(
                        resp.code,
                        relativePath,
                        parseRetryAfterSeconds(resp.header("Retry-After"))
                    )
                }
            }
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun downloadToLocalMedia(
        config: CloudSyncConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val dav = config.webDav
        runCatching {
            val targetFile = resolveSafeLocalMediaFile(localMediaRelativePath)
            val url = buildUrl(dav, remoteRelativePath)
            val req = Request.Builder()
                .url(url)
                .header("Authorization", buildAuthHeader(dav))
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                when {
                    resp.code == 404 -> false
                    resp.code in 200..299 -> {
                        val body = resp.body ?: return@use false
                        targetFile.parentFile?.mkdirs()
                        val tempFile = File(targetFile.parentFile, "${targetFile.name}.sync.tmp")
                        try {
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

                    else -> throw mapHttpError(
                        resp.code,
                        remoteRelativePath,
                        parseRetryAfterSeconds(resp.header("Retry-After"))
                    )
                }
            }
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun deleteRemote(config: CloudSyncConfig, relativePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val dav = config.webDav
            runCatching {
                val url = buildUrl(dav, relativePath)
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", buildAuthHeader(dav))
                    .delete()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code !in 200..299 && resp.code != 404) {
                        throw mapHttpError(
                            resp.code,
                            relativePath,
                            parseRetryAfterSeconds(resp.header("Retry-After"))
                        )
                    }
                }
                Unit
            }.recoverCatching { throw mapThrowable(it) }
        }
}
