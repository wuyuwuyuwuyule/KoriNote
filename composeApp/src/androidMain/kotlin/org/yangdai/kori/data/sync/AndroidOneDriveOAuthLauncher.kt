package org.yangdai.kori.data.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException

class AndroidOneDriveOAuthLauncher(
    private val context: Context
) : OneDriveOAuthLauncher {

    override val isSupported: Boolean = true

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private fun generateRandomUrlSafeString(byteLength: Int): String {
        val bytes = ByteArray(byteLength)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun launchBrowser(uri: Uri) {
        runCatching {
            val customTabs = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabs.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            customTabs.launchUrl(context, uri)
        }.onFailure {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }

    override fun cancelPendingSignIn() {
        OneDriveOAuthBroker.cancelPending()
    }

    override suspend fun signIn(clientId: String): Result<OneDriveAuthTokens> {
        val cleanedClientId = clientId.trim()
        if (cleanedClientId.isBlank()) {
            return Result.failure(IllegalArgumentException("请先填写 Microsoft Azure 应用 Client ID"))
        }

        val codeVerifier = generateRandomUrlSafeString(64)
        val codeChallenge = sha256Base64Url(codeVerifier)
        val state = generateRandomUrlSafeString(24)

        val authUrl = AUTHORIZE_ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("client_id", cleanedClientId)
            .addQueryParameter("response_type", "code")
            .addQueryParameter("redirect_uri", OneDriveSyncConfig.REDIRECT_URI)
            .addQueryParameter("response_mode", "query")
            .addQueryParameter("scope", OneDriveSyncConfig.SCOPES)
            .addQueryParameter("code_challenge", codeChallenge)
            .addQueryParameter("code_challenge_method", "S256")
            .addQueryParameter("state", state)
            .addQueryParameter("prompt", "select_account")
            .build()
            .toString()

        val deferred = OneDriveOAuthBroker.beginAwait()

        val launchResult = withContext(Dispatchers.Main) {
            runCatching { launchBrowser(Uri.parse(authUrl)) }
        }
        if (launchResult.isFailure) {
            OneDriveOAuthBroker.cancelPending()
            return Result.failure(
                IOException("无法打开浏览器进行 Microsoft 授权，请检查系统浏览器设置", launchResult.exceptionOrNull())
            )
        }

        val callbackUri = try {
            withTimeoutOrNull(AUTH_TIMEOUT_MS) {
                deferred.await()
            }
        } catch (e: CancellationException) {
            OneDriveOAuthBroker.cancelPending()
            throw e
        } ?: run {
            OneDriveOAuthBroker.cancelPending()
            return Result.failure(IOException("Microsoft 授权超时，请重新点击登录"))
        }

        val error = callbackUri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            val desc = callbackUri.getQueryParameter("error_description").orEmpty()
            val message = if (error == "access_denied") {
                "已取消 Microsoft 账号授权"
            } else {
                "Microsoft 授权失败（$error）${if (desc.isNotBlank()) "：$desc" else ""}"
            }
            return Result.failure(IllegalStateException(message))
        }

        val returnedState = callbackUri.getQueryParameter("state")
        if (returnedState != state) {
            return Result.failure(SecurityException("OAuth state 校验失败，请重试登录"))
        }

        val code = callbackUri.getQueryParameter("code")
        if (code.isNullOrBlank()) {
            return Result.failure(IllegalStateException("未收到 Microsoft 授权码，请重试"))
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val formBody = FormBody.Builder()
                    .add("client_id", cleanedClientId)
                    .add("grant_type", "authorization_code")
                    .add("code", code)
                    .add("redirect_uri", OneDriveSyncConfig.REDIRECT_URI)
                    .add("code_verifier", codeVerifier)
                    .add("scope", OneDriveSyncConfig.SCOPES)
                    .build()

                val tokenResp = executeTokenRequest(formBody)
                val expiresAtMs = System.currentTimeMillis() + (tokenResp.expiresIn.coerceAtLeast(60L) * 1000L)
                val email = fetchMicrosoftAccountEmail(tokenResp.accessToken).orEmpty()

                OneDriveAuthTokens(
                    accessToken = tokenResp.accessToken,
                    refreshToken = tokenResp.refreshToken,
                    expiresAtMs = expiresAtMs,
                    accountEmail = email
                )
            }.recoverCatching { throw mapNetworkError(it) }
        }
    }

    override suspend fun refreshAccessToken(
        clientId: String,
        refreshToken: String
    ): Result<OneDriveAuthTokens> = withContext(Dispatchers.IO) {
        runCatching {
            require(clientId.isNotBlank() && refreshToken.isNotBlank()) {
                "OneDrive 登录凭证不完整，请重新登录 Microsoft 账号"
            }
            val formBody = FormBody.Builder()
                .add("client_id", clientId.trim())
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)
                .add("redirect_uri", OneDriveSyncConfig.REDIRECT_URI)
                .add("scope", OneDriveSyncConfig.SCOPES)
                .build()

            val tokenResp = executeTokenRequest(formBody)
            val expiresAtMs = System.currentTimeMillis() + (tokenResp.expiresIn.coerceAtLeast(60L) * 1000L)
            OneDriveAuthTokens(
                accessToken = tokenResp.accessToken,
                refreshToken = tokenResp.refreshToken.ifBlank { refreshToken },
                expiresAtMs = expiresAtMs,
                accountEmail = ""
            )
        }.recoverCatching { throw mapNetworkError(it) }
    }

    private fun executeTokenRequest(formBody: FormBody): OAuthTokenResponse {
        val req = Request.Builder()
            .url(TOKEN_ENDPOINT)
            .post(formBody)
            .header("Accept", "application/json")
            .build()

        client.newCall(req).execute().use { resp ->
            val bodyText = resp.body?.string().orEmpty()
            if (resp.code !in 200..299) {
                val errObj = runCatching { json.decodeFromString<OAuthErrorResponse>(bodyText) }.getOrNull()
                val errCode = errObj?.error.orEmpty()
                val errDesc = errObj?.errorDescription.orEmpty()
                val msg = when {
                    errCode == "invalid_grant" ->
                        "Microsoft 登录授权已过期，请在设置中重新登录 OneDrive"
                    errCode == "unauthorized_client" ->
                        "Azure 应用未开启公共客户端（Public client / Mobile）或不支持个人账号，请检查注册配置"
                    errDesc.isNotBlank() ->
                        "Microsoft 授权令牌获取失败：$errDesc"
                    else ->
                        "Microsoft 授权令牌获取失败（HTTP ${resp.code}）"
                }
                val mappedCode = if (resp.code == 400 && errCode == "invalid_grant") 401 else resp.code
                throw CloudSyncHttpException(mappedCode, msg)
            }
            val parsed = json.decodeFromString<OAuthTokenResponse>(bodyText)
            if (parsed.accessToken.isBlank()) {
                throw IOException("Microsoft 未返回有效的访问令牌")
            }
            return parsed
        }
    }

    private fun fetchMicrosoftAccountEmail(accessToken: String): String? = runCatching {
        val req = Request.Builder()
            .url(GRAPH_ME_ENDPOINT)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.code !in 200..299) return@use null
            val body = resp.body?.string() ?: return@use null
            val me = json.decodeFromString<GraphUserProfile>(body)
            me.mail?.takeIf { it.isNotBlank() }
                ?: me.userPrincipalName?.takeIf { it.isNotBlank() }
                ?: me.displayName?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun mapNetworkError(t: Throwable): Throwable = when (t) {
        is CloudSyncHttpException -> t
        is IllegalArgumentException -> t
        is IllegalStateException -> t
        is UnknownHostException -> IOException("无法连接 Microsoft 认证服务，请检查网络", t)
        is SocketTimeoutException -> IOException("连接 Microsoft 认证服务超时，请重试", t)
        is SSLHandshakeException -> IOException("Microsoft 认证服务 HTTPS 证书校验失败", t)
        is IOException -> IOException("Microsoft 认证请求失败：${t.message ?: "请检查网络"}", t)
        else -> t
    }

    @Serializable
    private data class OAuthTokenResponse(
        @SerialName("access_token") val accessToken: String = "",
        @SerialName("refresh_token") val refreshToken: String = "",
        @SerialName("expires_in") val expiresIn: Long = 3600L
    )

    @Serializable
    private data class OAuthErrorResponse(
        val error: String = "",
        @SerialName("error_description") val errorDescription: String = ""
    )

    @Serializable
    private data class GraphUserProfile(
        val displayName: String? = null,
        val mail: String? = null,
        val userPrincipalName: String? = null
    )

    companion object {
        private const val AUTHORIZE_ENDPOINT = "https://login.microsoftonline.com/common/oauth2/v2.0/authorize"
        private const val TOKEN_ENDPOINT = "https://login.microsoftonline.com/common/oauth2/v2.0/token"
        private const val GRAPH_ME_ENDPOINT =
            "https://graph.microsoft.com/v1.0/me?\$select=displayName,mail,userPrincipalName"
        private const val AUTH_TIMEOUT_MS = 5L * 60L * 1000L
    }
}
