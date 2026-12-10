package org.yangdai.kori.data.sync

import android.content.Context
import android.util.Base64
import android.util.Base64OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException

class AndroidGitHubTransport(
    private val context: Context
) : CloudSyncTransport {

    override val provider: CloudSyncProvider = CloudSyncProvider.GITHUB
    override val isSupported: Boolean = true

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private data class RemoteTreeEntry(
        val sha: String,
        val size: Long?
    )

    private class GitHubSessionState {
        var baseCommitSha: String? = null
        var baseTreeSha: String? = null
        var isRepoEmpty: Boolean = false
        var treeTruncated: Boolean = false
        val remoteTree: MutableMap<String, RemoteTreeEntry> = HashMap()
        // path -> new blob sha (non-null) or null (deletion)
        val pendingUpdates: MutableMap<String, String?> = LinkedHashMap()
        val pendingSizes: MutableMap<String, Long> = HashMap()
    }

    @Volatile
    private var activeSession: GitHubSessionState? = null

    private fun requireSession(): GitHubSessionState =
        activeSession ?: GitHubSessionState().also { activeSession = it }

    private fun repoApiUrl(gh: GitHubSyncConfig, vararg pathSegments: String): HttpUrl {
        val builder = API_BASE.toHttpUrl().newBuilder()
            .addPathSegment("repos")
            .addPathSegment(gh.owner)
            .addPathSegment(gh.repoName)
        for (segment in pathSegments) {
            for (part in segment.split('/').filter { it.isNotBlank() }) {
                builder.addPathSegment(part)
            }
        }
        return builder.build()
    }

    private fun fullRepoPath(gh: GitHubSyncConfig, relativePath: String): String {
        val parts = buildList {
            gh.normalizedRemoteDir.split('/').filter { it.isNotBlank() }.forEach { add(it) }
            relativePath.replace('\\', '/').split('/').filter { it.isNotBlank() }.forEach { add(it) }
        }
        return parts.joinToString("/")
    }

    private fun requestBuilder(
        gh: GitHubSyncConfig,
        url: HttpUrl,
        accept: String = ACCEPT_JSON
    ): Request.Builder = Request.Builder()
        .url(url)
        .header("Authorization", "Bearer ${gh.token.trim()}")
        .header("Accept", accept)
        .header("X-GitHub-Api-Version", API_VERSION)
        .header("User-Agent", USER_AGENT)

    private fun parseRateLimitRetryAfter(resp: Response): Long? {
        resp.header("Retry-After")?.trim()?.toLongOrNull()?.takeIf { it > 0L }?.let { return it }
        val remaining = resp.header("X-RateLimit-Remaining")?.trim()?.toLongOrNull()
        val resetEpochSec = resp.header("X-RateLimit-Reset")?.trim()?.toLongOrNull()
        if (remaining == 0L && resetEpochSec != null) {
            val nowSec = System.currentTimeMillis() / 1000L
            val delta = resetEpochSec - nowSec
            if (delta > 0L) return delta
        }
        return null
    }

    private fun mapHttpError(resp: Response, hint: String = ""): CloudSyncHttpException {
        val code = resp.code
        val bodyText = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
        val apiMsg = runCatching {
            json.decodeFromString<GitHubErrorResponse>(bodyText).message
        }.getOrNull().orEmpty()
        val retryAfter = parseRateLimitRetryAfter(resp)
        val isGitHubRateLimit = code == 429 ||
            (code == 403 && (retryAfter != null || apiMsg.contains("rate limit", ignoreCase = true)))

        if (isGitHubRateLimit) {
            return CloudSyncHttpException(
                statusCode = 429,
                message = "GitHub API 触发请求频率限制，请稍后重试",
                retryAfterSeconds = retryAfter
            )
        }

        val msg = when (code) {
            401 -> "GitHub Token 无效或已过期（401），请重新生成 Fine-grained PAT"
            403 -> "无权访问该仓库（403）：请确认 Token 已授予该仓库 Contents 读写权限"
            404 -> "仓库或路径不存在（404）：请检查仓库名 $hint 及 Token 仓库授权范围"
            409 -> "GitHub 仓库状态冲突（409）：${apiMsg.ifBlank { "请稍后重试" }}"
            422 -> "GitHub 提交被拒绝（422）：${apiMsg.ifBlank { "远端分支有新提交，请重试同步" }}"
            503 -> "GitHub 服务暂时不可用（503），请稍后重试"
            in 500..599 -> "GitHub 服务器异常（$code），请稍后重试"
            else -> "GitHub 请求失败（HTTP $code）${if (apiMsg.isNotBlank()) "：$apiMsg" else ""}"
        }
        return CloudSyncHttpException(code, msg, retryAfter)
    }

    private fun mapThrowable(t: Throwable): Throwable = when (t) {
        is CloudSyncHttpException -> t
        is IllegalArgumentException -> t
        is IllegalStateException -> t
        is UnknownHostException -> IOException("无法连接 GitHub（api.github.com）：请检查网络或代理设置", t)
        is SocketTimeoutException -> IOException("连接 GitHub 超时：请检查网络状况后重试", t)
        is SSLHandshakeException -> IOException("GitHub HTTPS 证书校验失败，请检查网络环境", t)
        is IOException -> IOException("GitHub 网络请求失败：${t.message ?: "请检查网络"}", t)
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

    private fun fetchRepoMetadataSync(gh: GitHubSyncConfig): GitHubRepoResponse {
        val url = repoApiUrl(gh)
        val req = requestBuilder(gh, url).get().build()
        client.newCall(req).execute().use { resp ->
            if (resp.code !in 200..299) {
                throw mapHttpError(resp, gh.normalizedRepository)
            }
            val body = resp.body?.string() ?: throw IOException("GitHub 仓库信息响应为空")
            return json.decodeFromString(body)
        }
    }

    private fun ensureRepoInitializedSync(gh: GitHubSyncConfig, session: GitHubSessionState) {
        if (!session.isRepoEmpty && session.baseCommitSha != null && session.baseTreeSha != null) {
            return
        }
        val markerPath = fullRepoPath(gh, ".korinote-sync")
        val contentBase64 = Base64.encodeToString(
            "KoriNote cloud sync storage\n".toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )
        val payload = buildJsonObject {
            put("message", "Initialize KoriNote sync")
            put("content", contentBase64)
            put("branch", gh.normalizedBranch)
        }.toString()

        val url = repoApiUrl(gh, "contents", markerPath)
        val req = requestBuilder(gh, url)
            .put(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code !in 200..299) {
                throw mapHttpError(resp, markerPath)
            }
            val body = resp.body?.string() ?: throw IOException("初始化仓库响应为空")
            val parsed = json.decodeFromString<GitHubContentCommitResponse>(body)
            session.baseCommitSha = parsed.commit.sha
            session.baseTreeSha = parsed.commit.tree.sha
            session.isRepoEmpty = false
            parsed.content?.let {
                session.remoteTree[markerPath] = RemoteTreeEntry(it.sha, it.size)
            }
        }
    }

    private fun createBlobFromBytesSync(gh: GitHubSyncConfig, bytes: ByteArray): String {
        val base64Content = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val bodyStr = buildJsonObject {
            put("content", base64Content)
            put("encoding", "base64")
        }.toString()
        val url = repoApiUrl(gh, "git", "blobs")
        val req = requestBuilder(gh, url)
            .post(bodyStr.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.code !in 200..299) {
                throw mapHttpError(resp, "git/blobs")
            }
            val body = resp.body?.string() ?: throw IOException("创建 Git Blob 响应为空")
            return json.decodeFromString<GitHubShaResponse>(body).sha
        }
    }

    /**
     * Streams a local media file through Base64OutputStream into a temporary JSON file
     * so multi-MB images/audio never load entirely into RAM.
     */
    private fun createBlobFromFileSync(gh: GitHubSyncConfig, file: File): String {
        val tempJson = File.createTempFile("gh_blob_", ".json", context.cacheDir)
        try {
            FileOutputStream(tempJson).use { fos ->
                BufferedOutputStream(fos, 32 * 1024).use { bos ->
                    bos.write("{\"encoding\":\"base64\",\"content\":\"".toByteArray(Charsets.UTF_8))
                    val b64Out = Base64OutputStream(bos, Base64.NO_WRAP or Base64.NO_CLOSE)
                    FileInputStream(file).use { fis ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = fis.read(buffer)
                            if (read <= 0) break
                            b64Out.write(buffer, 0, read)
                        }
                    }
                    b64Out.flush()
                    b64Out.close()
                    bos.write("\"}".toByteArray(Charsets.UTF_8))
                    bos.flush()
                }
            }

            val url = repoApiUrl(gh, "git", "blobs")
            val req = requestBuilder(gh, url)
                .post(tempJson.asRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code !in 200..299) {
                    throw mapHttpError(resp, "git/blobs")
                }
                val body = resp.body?.string() ?: throw IOException("上传媒体 Blob 响应为空")
                return json.decodeFromString<GitHubShaResponse>(body).sha
            }
        } finally {
            tempJson.delete()
        }
    }

    override suspend fun testConnection(config: CloudSyncConfig): Result<String> = withContext(Dispatchers.IO) {
        val gh = config.gitHub
        runCatching {
            require(gh.isConfigured) { "请完整填写仓库名（owner/repo）与 Fine-grained Token" }
            val repo = fetchRepoMetadataSync(gh)
            if (repo.permissions?.push == false) {
                throw CloudSyncHttpException(
                    403,
                    "当前 Token 对仓库 ${gh.normalizedRepository} 没有写入权限，请确保授予 Contents: Read and write"
                )
            }

            val privacyNote = if (!repo.isPrivate) "（提醒：当前为公开仓库，建议改为 Private 保护笔记隐私）" else ""
            val refUrl = repoApiUrl(gh, "git", "ref", "heads", gh.normalizedBranch)
            val refReq = requestBuilder(gh, refUrl).get().build()
            client.newCall(refReq).execute().use { resp ->
                when (resp.code) {
                    in 200..299 ->
                        "连接成功：仓库 ${gh.normalizedRepository}（${gh.normalizedBranch}）可正常读写$privacyNote"
                    409 ->
                        "连接成功：仓库 ${gh.normalizedRepository} 当前为空，首次同步时将自动初始化$privacyNote"
                    404 -> {
                        if (repo.size == 0L) {
                            "连接成功：仓库 ${gh.normalizedRepository} 当前为空，首次同步时将自动初始化$privacyNote"
                        } else {
                            val defaultBr = repo.defaultBranch.ifBlank { "main" }
                            throw CloudSyncHttpException(
                                404,
                                "分支 ${gh.normalizedBranch} 不存在（该仓库默认分支为 $defaultBr）"
                            )
                        }
                    }
                    else -> throw mapHttpError(resp, gh.normalizedBranch)
                }
            }
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun beginSyncSession(config: CloudSyncConfig): Result<Unit> = withContext(Dispatchers.IO) {
        val gh = config.gitHub
        runCatching {
            val session = GitHubSessionState()
            val refUrl = repoApiUrl(gh, "git", "ref", "heads", gh.normalizedBranch)
            val refReq = requestBuilder(gh, refUrl).get().build()
            val refResult = client.newCall(refReq).execute().use { resp ->
                when (resp.code) {
                    in 200..299 -> {
                        val body = resp.body?.string() ?: throw IOException("读取分支引用失败")
                        json.decodeFromString<GitHubRefResponse>(body).obj.sha
                    }
                    409 -> {
                        session.isRepoEmpty = true
                        null
                    }
                    404 -> {
                        val repo = fetchRepoMetadataSync(gh)
                        if (repo.size == 0L) {
                            session.isRepoEmpty = true
                            null
                        } else {
                            val defaultBr = repo.defaultBranch.ifBlank { "main" }
                            throw CloudSyncHttpException(
                                404,
                                "分支 ${gh.normalizedBranch} 不存在（该仓库默认分支为 $defaultBr）"
                            )
                        }
                    }
                    else -> throw mapHttpError(resp, gh.normalizedBranch)
                }
            }

            if (refResult != null) {
                session.baseCommitSha = refResult
                val commitUrl = repoApiUrl(gh, "git", "commits", refResult)
                val commitTreeSha = client.newCall(requestBuilder(gh, commitUrl).get().build()).execute().use { resp ->
                    if (resp.code !in 200..299) {
                        throw mapHttpError(resp, "git/commits/$refResult")
                    }
                    val body = resp.body?.string() ?: throw IOException("读取 Commit 信息失败")
                    json.decodeFromString<GitHubCommitResponse>(body).tree.sha
                }
                session.baseTreeSha = commitTreeSha

                val treeUrl = repoApiUrl(gh, "git", "trees", commitTreeSha)
                    .newBuilder()
                    .addQueryParameter("recursive", "1")
                    .build()
                client.newCall(requestBuilder(gh, treeUrl).get().build()).execute().use { resp ->
                    if (resp.code !in 200..299) {
                        throw mapHttpError(resp, "git/trees/$commitTreeSha")
                    }
                    val body = resp.body?.string() ?: throw IOException("读取仓库文件树失败")
                    val treeResp = json.decodeFromString<GitHubTreeResponse>(body)
                    session.treeTruncated = treeResp.truncated
                    for (item in treeResp.tree) {
                        if (item.type == "blob" && item.sha != null) {
                            session.remoteTree[item.path] = RemoteTreeEntry(item.sha, item.size)
                        }
                    }
                }
            }

            activeSession = session
            Unit
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun endSyncSession(config: CloudSyncConfig) {
        activeSession = null
    }

    override suspend fun ensureDirectory(config: CloudSyncConfig, relativeDir: String): Result<Unit> =
        Result.success(Unit) // Git tracks paths implicitly inside tree entries

    override suspend fun getRemoteFileSize(config: CloudSyncConfig, relativePath: String): Result<Long?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val session = activeSession ?: return@runCatching null
                val path = fullRepoPath(config.gitHub, relativePath)
                session.pendingSizes[path] ?: session.remoteTree[path]?.size
            }
        }

    override suspend fun getBytes(config: CloudSyncConfig, relativePath: String): Result<ByteArray?> =
        withContext(Dispatchers.IO) {
            val gh = config.gitHub
            runCatching {
                val session = requireSession()
                if (session.isRepoEmpty) return@runCatching null

                val repoPath = fullRepoPath(gh, relativePath)
                val entry = session.remoteTree[repoPath]
                if (entry != null) {
                    val blobUrl = repoApiUrl(gh, "git", "blobs", entry.sha)
                    val req = requestBuilder(gh, blobUrl, accept = ACCEPT_RAW).get().build()
                    return@runCatching client.newCall(req).execute().use { resp ->
                        when {
                            resp.code == 404 -> null
                            resp.code in 200..299 -> resp.body?.bytes() ?: ByteArray(0)
                            else -> throw mapHttpError(resp, repoPath)
                        }
                    }
                }

                if (!session.treeTruncated) {
                    return@runCatching null
                }

                // Fallback for very large repositories whose recursive tree was truncated by GitHub
                val contentsUrl = repoApiUrl(gh, "contents", repoPath)
                    .newBuilder()
                    .addQueryParameter("ref", gh.normalizedBranch)
                    .build()
                val req = requestBuilder(gh, contentsUrl, accept = ACCEPT_RAW).get().build()
                client.newCall(req).execute().use { resp ->
                    when {
                        resp.code == 404 -> null
                        resp.code in 200..299 -> resp.body?.bytes() ?: ByteArray(0)
                        else -> throw mapHttpError(resp, repoPath)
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
        val gh = config.gitHub
        runCatching {
            val session = requireSession()
            ensureRepoInitializedSync(gh, session)
            val repoPath = fullRepoPath(gh, relativePath)
            val blobSha = createBlobFromBytesSync(gh, bytes)
            session.pendingUpdates[repoPath] = blobSha
            session.pendingSizes[repoPath] = bytes.size.toLong()
            Unit
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun uploadLocalMedia(
        config: CloudSyncConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val gh = config.gitHub
        runCatching {
            val localFile = resolveSafeLocalMediaFile(localMediaRelativePath)
            if (!localFile.exists() || !localFile.isFile) {
                return@runCatching
            }
            val size = localFile.length()
            if (size > GitHubSyncConfig.MAX_SINGLE_MEDIA_BYTES) {
                throw IllegalStateException(
                    "媒体文件 ${localFile.name}（${size / (1024 * 1024)}MB）超过 GitHub 单文件 50MB 同步上限"
                )
            }
            val session = requireSession()
            ensureRepoInitializedSync(gh, session)
            val repoPath = fullRepoPath(gh, remoteRelativePath)
            val blobSha = createBlobFromFileSync(gh, localFile)
            session.pendingUpdates[repoPath] = blobSha
            session.pendingSizes[repoPath] = size
            Unit
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun downloadToLocalMedia(
        config: CloudSyncConfig,
        remoteRelativePath: String,
        localMediaRelativePath: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val gh = config.gitHub
        runCatching {
            val session = requireSession()
            if (session.isRepoEmpty) return@runCatching false

            val repoPath = fullRepoPath(gh, remoteRelativePath)
            val entry = session.remoteTree[repoPath]
            val url = when {
                entry != null -> repoApiUrl(gh, "git", "blobs", entry.sha)
                session.treeTruncated -> repoApiUrl(gh, "contents", repoPath)
                    .newBuilder()
                    .addQueryParameter("ref", gh.normalizedBranch)
                    .build()
                else -> return@runCatching false
            }

            val targetFile = resolveSafeLocalMediaFile(localMediaRelativePath)
            val req = requestBuilder(gh, url, accept = ACCEPT_RAW).get().build()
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
                    else -> throw mapHttpError(resp, repoPath)
                }
            }
        }.recoverCatching { throw mapThrowable(it) }
    }

    override suspend fun deleteRemote(config: CloudSyncConfig, relativePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val session = requireSession()
                val repoPath = fullRepoPath(config.gitHub, relativePath)
                session.pendingSizes.remove(repoPath)
                if (session.remoteTree.containsKey(repoPath)) {
                    session.pendingUpdates[repoPath] = null
                } else {
                    session.pendingUpdates.remove(repoPath)
                }
                Unit
            }
        }

    override suspend fun commitCheckpoint(
        config: CloudSyncConfig,
        indexRelativePath: String,
        indexBytes: ByteArray,
        commitMessage: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val gh = config.gitHub
        runCatching {
            val session = requireSession()
            ensureRepoInitializedSync(gh, session)

            val baseCommitSha = session.baseCommitSha
                ?: throw IllegalStateException("GitHub 同步会话未初始化基础 Commit")
            val baseTreeSha = session.baseTreeSha
                ?: throw IllegalStateException("GitHub 同步会话未初始化基础 Tree")

            // Stage sync_index.json blob together with all pending note/media changes
            val indexPath = fullRepoPath(gh, indexRelativePath)
            val indexBlobSha = createBlobFromBytesSync(gh, indexBytes)
            session.pendingUpdates[indexPath] = indexBlobSha
            session.pendingSizes[indexPath] = indexBytes.size.toLong()

            if (session.pendingUpdates.isEmpty()) return@runCatching

            // 1. Create a single Git tree containing all staged additions, updates, and deletions
            val treeBody = buildJsonObject {
                put("base_tree", baseTreeSha)
                put("tree", buildJsonArray {
                    for ((path, blobSha) in session.pendingUpdates) {
                        addJsonObject {
                            put("path", path)
                            put("mode", "100644")
                            put("type", "blob")
                            if (blobSha != null) {
                                put("sha", JsonPrimitive(blobSha))
                            } else {
                                put("sha", JsonNull)
                            }
                        }
                    }
                })
            }.toString()

            val createTreeUrl = repoApiUrl(gh, "git", "trees")
            val newTreeSha = client.newCall(
                requestBuilder(gh, createTreeUrl)
                    .post(treeBody.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
            ).execute().use { resp ->
                if (resp.code !in 200..299) {
                    throw mapHttpError(resp, "git/trees")
                }
                val body = resp.body?.string() ?: throw IOException("创建 Git Tree 响应为空")
                json.decodeFromString<GitHubShaResponse>(body).sha
            }

            // 2. Create atomic Git commit pointing to newTreeSha
            val commitBody = buildJsonObject {
                put("message", commitMessage)
                put("tree", newTreeSha)
                put("parents", buildJsonArray { add(JsonPrimitive(baseCommitSha)) })
            }.toString()

            val createCommitUrl = repoApiUrl(gh, "git", "commits")
            val newCommitSha = client.newCall(
                requestBuilder(gh, createCommitUrl)
                    .post(commitBody.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
            ).execute().use { resp ->
                if (resp.code !in 200..299) {
                    throw mapHttpError(resp, "git/commits")
                }
                val body = resp.body?.string() ?: throw IOException("创建 Git Commit 响应为空")
                json.decodeFromString<GitHubShaResponse>(body).sha
            }

            // 3. Fast-forward branch ref (force = false prevents silent overwrite on concurrent push)
            val updateRefBody = buildJsonObject {
                put("sha", newCommitSha)
                put("force", false)
            }.toString()
            val updateRefUrl = repoApiUrl(gh, "git", "refs", "heads", gh.normalizedBranch)
            client.newCall(
                requestBuilder(gh, updateRefUrl)
                    .patch(updateRefBody.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
            ).execute().use { resp ->
                if (resp.code == 422) {
                    throw CloudSyncHttpException(
                        422,
                        "远端 GitHub 仓库在同步期间产生了新提交，请再次点击同步以安全合并"
                    )
                }
                if (resp.code !in 200..299) {
                    throw mapHttpError(resp, gh.normalizedBranch)
                }
            }

            // Update local session cache so subsequent checkpoints in this run build cleanly on newCommitSha
            session.baseCommitSha = newCommitSha
            session.baseTreeSha = newTreeSha
            for ((path, blobSha) in session.pendingUpdates) {
                if (blobSha != null) {
                    session.remoteTree[path] = RemoteTreeEntry(blobSha, session.pendingSizes[path])
                } else {
                    session.remoteTree.remove(path)
                }
            }
            session.pendingUpdates.clear()
            session.pendingSizes.clear()
            Unit
        }.recoverCatching { throw mapThrowable(it) }
    }

    @Serializable
    private data class GitHubErrorResponse(
        val message: String = ""
    )

    @Serializable
    private data class GitHubPermissions(
        val push: Boolean = false
    )

    @Serializable
    private data class GitHubRepoResponse(
        @SerialName("private") val isPrivate: Boolean = true,
        @SerialName("default_branch") val defaultBranch: String = "main",
        val size: Long = 0L,
        val permissions: GitHubPermissions? = null
    )

    @Serializable
    private data class GitHubRefObject(
        val sha: String
    )

    @Serializable
    private data class GitHubRefResponse(
        @SerialName("object") val obj: GitHubRefObject
    )

    @Serializable
    private data class GitHubShaResponse(
        val sha: String
    )

    @Serializable
    private data class GitHubCommitResponse(
        val sha: String = "",
        val tree: GitHubShaResponse
    )

    @Serializable
    private data class GitHubTreeItem(
        val path: String,
        val type: String = "",
        val sha: String? = null,
        val size: Long? = null
    )

    @Serializable
    private data class GitHubTreeResponse(
        val tree: List<GitHubTreeItem> = emptyList(),
        val truncated: Boolean = false
    )

    @Serializable
    private data class GitHubContentItem(
        val sha: String,
        val size: Long? = null
    )

    @Serializable
    private data class GitHubContentCommitResponse(
        val content: GitHubContentItem? = null,
        val commit: GitHubCommitResponse
    )

    companion object {
        private const val API_BASE = "https://api.github.com"
        private const val ACCEPT_JSON = "application/vnd.github+json"
        private const val ACCEPT_RAW = "application/vnd.github.raw+json"
        private const val API_VERSION = "2022-11-28"
        private const val USER_AGENT = "KoriNote-Android"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
