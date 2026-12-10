package org.yangdai.kori.data.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import org.yangdai.kori.data.local.AppDatabase
import org.yangdai.kori.domain.repository.DataStoreRepository
import org.yangdai.kori.presentation.util.Constants
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.uuid.Uuid

class CloudSyncManager(
    private val dataStoreRepository: DataStoreRepository,
    private val database: AppDatabase,
    private val transportRegistry: CloudSyncTransportRegistry,
    private val oneDriveOAuthLauncher: OneDriveOAuthLauncher,
    private val platformSupport: SyncPlatformSupport
) : SyncChangeNotifier, OneDriveTokenUpdater {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engine = CloudSyncEngine(database, platformSupport)
    private val syncMutex = Mutex()

    init {
        transportRegistry.bindOneDriveTokenUpdater(this)
    }

    private var debouncedSyncJob: Job? = null
    private var oneDriveSignInJob: Job? = null

    @Volatile
    private var pendingAutoResync: Boolean = false

    @Volatile
    private var lastAutoSyncAttemptMs: Long = 0L

    @Volatile
    private var rateLimitCooldownUntilMs: Long = 0L

    @Volatile
    private var activeEditingNoteId: String? = null

    val isSupported: Boolean
        get() = transportRegistry.isSupported

    val defaultOneDriveClientId: String
        get() = platformSupport.defaultOneDriveClientId

    private fun resolveActiveProvider(providerId: String): CloudSyncProvider {
        val parsed = CloudSyncProvider.fromId(providerId)
        return if (parsed.isUiVisible) parsed else CloudSyncProvider.WEBDAV
    }

    private val sharedFlow = combine(
        dataStoreRepository.stringFlow(Constants.Preferences.CLOUD_SYNC_PROVIDER, CloudSyncProvider.WEBDAV.id),
        dataStoreRepository.booleanFlow(Constants.Preferences.WEBDAV_ENABLED, false),
        dataStoreRepository.booleanFlow(Constants.Preferences.WEBDAV_AUTO_SYNC, true),
        dataStoreRepository.booleanFlow(Constants.Preferences.WEBDAV_WIFI_ONLY, false)
    ) { providerId, enabled, autoSync, wifiOnly ->
        SharedSyncSettings(
            activeProvider = resolveActiveProvider(providerId),
            enabled = enabled,
            autoSyncEnabled = autoSync,
            wifiOnly = wifiOnly
        )
    }

    private val webDavFlow = combine(
        dataStoreRepository.stringFlow(Constants.Preferences.WEBDAV_SERVER_URL, ""),
        dataStoreRepository.stringFlow(Constants.Preferences.WEBDAV_REMOTE_DIR, WebDavConfig.DEFAULT_REMOTE_DIR),
        dataStoreRepository.stringFlow(Constants.Preferences.WEBDAV_USERNAME, ""),
        dataStoreRepository.stringFlow(Constants.Preferences.WEBDAV_PASSWORD_ENC, "")
    ) { serverUrl, remoteDir, username, encPassword ->
        WebDavConfig(
            serverUrl = serverUrl,
            remoteDir = remoteDir.ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR },
            username = username,
            password = platformSupport.decryptSecret(encPassword)
        )
    }

    private val gitHubFlow = combine(
        dataStoreRepository.stringFlow(Constants.Preferences.GITHUB_REPOSITORY, ""),
        dataStoreRepository.stringFlow(Constants.Preferences.GITHUB_BRANCH, GitHubSyncConfig.DEFAULT_BRANCH),
        dataStoreRepository.stringFlow(Constants.Preferences.GITHUB_REMOTE_DIR, GitHubSyncConfig.DEFAULT_REMOTE_DIR),
        dataStoreRepository.stringFlow(Constants.Preferences.GITHUB_TOKEN_ENC, "")
    ) { repo, branch, remoteDir, encToken ->
        GitHubSyncConfig(
            repository = repo,
            branch = branch.ifBlank { GitHubSyncConfig.DEFAULT_BRANCH },
            remoteDir = remoteDir,
            token = platformSupport.decryptSecret(encToken)
        )
    }

    private val oneDriveFlow = combine(
        combine(
            dataStoreRepository.stringFlow(Constants.Preferences.ONEDRIVE_CLIENT_ID, ""),
            dataStoreRepository.stringFlow(Constants.Preferences.ONEDRIVE_REMOTE_DIR, OneDriveSyncConfig.DEFAULT_REMOTE_DIR),
            dataStoreRepository.stringFlow(Constants.Preferences.ONEDRIVE_ACCOUNT_EMAIL, "")
        ) { clientId, remoteDir, email ->
            Triple(clientId.ifBlank { platformSupport.defaultOneDriveClientId }, remoteDir, email)
        },
        combine(
            dataStoreRepository.stringFlow(Constants.Preferences.ONEDRIVE_ACCESS_TOKEN_ENC, ""),
            dataStoreRepository.stringFlow(Constants.Preferences.ONEDRIVE_REFRESH_TOKEN_ENC, ""),
            dataStoreRepository.stringFlow(Constants.Preferences.ONEDRIVE_TOKEN_EXPIRES_AT, "0")
        ) { encAccess, encRefresh, expiresStr ->
            Triple(
                platformSupport.decryptSecret(encAccess),
                platformSupport.decryptSecret(encRefresh),
                expiresStr.toLongOrNull() ?: 0L
            )
        }
    ) { left, right ->
        OneDriveSyncConfig(
            clientId = left.first,
            remoteDir = left.second,
            accountEmail = left.third,
            accessToken = right.first,
            refreshToken = right.second,
            accessTokenExpiresAtMs = right.third
        )
    }

    val configFlow: StateFlow<CloudSyncConfig> = combine(
        sharedFlow,
        webDavFlow,
        gitHubFlow,
        oneDriveFlow
    ) { shared, webDav, gitHub, oneDrive ->
        CloudSyncConfig(
            activeProvider = shared.activeProvider,
            enabled = shared.enabled,
            autoSyncEnabled = shared.autoSyncEnabled,
            wifiOnly = shared.wifiOnly,
            webDav = webDav,
            gitHub = gitHub,
            oneDrive = oneDrive
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = readConfigBlocking()
    )

    private val _uiState = MutableStateFlow(
        readInitialUiStateBlocking(readActiveProviderBlocking())
    )
    val uiState: StateFlow<SyncUiState> = _uiState.asStateFlow()

    private fun readActiveProviderBlocking(): CloudSyncProvider =
        resolveActiveProvider(
            dataStoreRepository.getString(Constants.Preferences.CLOUD_SYNC_PROVIDER, CloudSyncProvider.WEBDAV.id)
        )

    private fun lastSyncTimeKey(provider: CloudSyncProvider): String = when (provider) {
        CloudSyncProvider.WEBDAV -> Constants.Preferences.WEBDAV_LAST_SYNC_TIME
        CloudSyncProvider.GITHUB -> Constants.Preferences.GITHUB_LAST_SYNC_TIME
        CloudSyncProvider.ONEDRIVE -> Constants.Preferences.ONEDRIVE_LAST_SYNC_TIME
    }

    private fun lastSyncSummaryKey(provider: CloudSyncProvider): String = when (provider) {
        CloudSyncProvider.WEBDAV -> Constants.Preferences.WEBDAV_LAST_SYNC_SUMMARY
        CloudSyncProvider.GITHUB -> Constants.Preferences.GITHUB_LAST_SYNC_SUMMARY
        CloudSyncProvider.ONEDRIVE -> Constants.Preferences.ONEDRIVE_LAST_SYNC_SUMMARY
    }

    private fun readInitialUiStateBlocking(provider: CloudSyncProvider): SyncUiState = SyncUiState(
        lastSyncTimeIso = dataStoreRepository.getString(lastSyncTimeKey(provider), ""),
        lastSummary = dataStoreRepository.getString(lastSyncSummaryKey(provider), "")
    )

    private fun readConfigBlocking(): CloudSyncConfig {
        val activeProvider = readActiveProviderBlocking()
        val encWebDavPass = dataStoreRepository.getString(Constants.Preferences.WEBDAV_PASSWORD_ENC, "")
        val encGitHubToken = dataStoreRepository.getString(Constants.Preferences.GITHUB_TOKEN_ENC, "")
        val encOneDriveAccess = dataStoreRepository.getString(Constants.Preferences.ONEDRIVE_ACCESS_TOKEN_ENC, "")
        val encOneDriveRefresh = dataStoreRepository.getString(Constants.Preferences.ONEDRIVE_REFRESH_TOKEN_ENC, "")
        val storedOneDriveClientId = dataStoreRepository.getString(Constants.Preferences.ONEDRIVE_CLIENT_ID, "")

        return CloudSyncConfig(
            activeProvider = activeProvider,
            enabled = dataStoreRepository.getBoolean(Constants.Preferences.WEBDAV_ENABLED, false),
            autoSyncEnabled = dataStoreRepository.getBoolean(Constants.Preferences.WEBDAV_AUTO_SYNC, true),
            wifiOnly = dataStoreRepository.getBoolean(Constants.Preferences.WEBDAV_WIFI_ONLY, false),
            webDav = WebDavConfig(
                serverUrl = dataStoreRepository.getString(Constants.Preferences.WEBDAV_SERVER_URL, ""),
                remoteDir = dataStoreRepository.getString(
                    Constants.Preferences.WEBDAV_REMOTE_DIR,
                    WebDavConfig.DEFAULT_REMOTE_DIR
                ).ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR },
                username = dataStoreRepository.getString(Constants.Preferences.WEBDAV_USERNAME, ""),
                password = platformSupport.decryptSecret(encWebDavPass)
            ),
            gitHub = GitHubSyncConfig(
                repository = dataStoreRepository.getString(Constants.Preferences.GITHUB_REPOSITORY, ""),
                branch = dataStoreRepository.getString(
                    Constants.Preferences.GITHUB_BRANCH,
                    GitHubSyncConfig.DEFAULT_BRANCH
                ).ifBlank { GitHubSyncConfig.DEFAULT_BRANCH },
                remoteDir = dataStoreRepository.getString(
                    Constants.Preferences.GITHUB_REMOTE_DIR,
                    GitHubSyncConfig.DEFAULT_REMOTE_DIR
                ),
                token = platformSupport.decryptSecret(encGitHubToken)
            ),
            oneDrive = OneDriveSyncConfig(
                clientId = storedOneDriveClientId.ifBlank { platformSupport.defaultOneDriveClientId },
                remoteDir = dataStoreRepository.getString(
                    Constants.Preferences.ONEDRIVE_REMOTE_DIR,
                    OneDriveSyncConfig.DEFAULT_REMOTE_DIR
                ),
                accountEmail = dataStoreRepository.getString(Constants.Preferences.ONEDRIVE_ACCOUNT_EMAIL, ""),
                accessToken = platformSupport.decryptSecret(encOneDriveAccess),
                refreshToken = platformSupport.decryptSecret(encOneDriveRefresh),
                accessTokenExpiresAtMs = dataStoreRepository.getString(
                    Constants.Preferences.ONEDRIVE_TOKEN_EXPIRES_AT,
                    "0"
                ).toLongOrNull() ?: 0L
            )
        )
    }

    private suspend fun getOrCreateDeviceId(): String {
        val existing = dataStoreRepository.getString(Constants.Preferences.WEBDAV_DEVICE_ID, "")
        if (existing.isNotBlank()) return existing
        val created = Uuid.random().toString()
        dataStoreRepository.putString(Constants.Preferences.WEBDAV_DEVICE_ID, created)
        return created
    }

    fun setActiveEditingNoteId(noteId: String?) {
        activeEditingNoteId = noteId
    }

    fun clearTestConnectionResult() {
        _uiState.update { it.copy(testConnectionResult = null) }
    }

    fun clearOneDriveAuthError() {
        _uiState.update { it.copy(oneDriveAuthError = null) }
    }

    /**
     * Switches the single active cloud sync provider while keeping every provider's own
     * saved credentials intact. Resets local sync baselines so the new provider performs a
     * safe 3-way merge without false deletions.
     */
    suspend fun selectProvider(provider: CloudSyncProvider) {
        val current = configFlow.value.activeProvider
        if (current == provider) return
        syncMutex.lock()
        try {
            database.syncRecordDao().deleteAllRecords()
            dataStoreRepository.putString(Constants.Preferences.CLOUD_SYNC_PROVIDER, provider.id)
            rateLimitCooldownUntilMs = 0L
            val nextTime = dataStoreRepository.getString(lastSyncTimeKey(provider), "")
            val nextSummary = dataStoreRepository.getString(lastSyncSummaryKey(provider), "")
            _uiState.update {
                it.copy(
                    status = SyncStatus.IDLE,
                    stageMessage = "",
                    lastSyncTimeIso = nextTime,
                    lastSummary = nextSummary,
                    lastError = null,
                    testConnectionResult = null,
                    oneDriveAuthError = null
                )
            }
        } finally {
            syncMutex.unlock()
        }
    }

    private suspend fun activateProviderIfChanged(targetProvider: CloudSyncProvider) {
        val current = configFlow.value.activeProvider
        if (current != targetProvider) {
            syncMutex.lock()
            try {
                database.syncRecordDao().deleteAllRecords()
                dataStoreRepository.putString(Constants.Preferences.CLOUD_SYNC_PROVIDER, targetProvider.id)
            } finally {
                syncMutex.unlock()
            }
            val nextTime = dataStoreRepository.getString(lastSyncTimeKey(targetProvider), "")
            val nextSummary = dataStoreRepository.getString(lastSyncSummaryKey(targetProvider), "")
            _uiState.update {
                it.copy(
                    status = SyncStatus.IDLE,
                    stageMessage = "",
                    lastSyncTimeIso = nextTime,
                    lastSummary = nextSummary,
                    lastError = null
                )
            }
        }
    }

    suspend fun saveWebDavConfig(webDav: WebDavConfig, enableAndActivate: Boolean = true) {
        dataStoreRepository.putString(Constants.Preferences.WEBDAV_SERVER_URL, webDav.serverUrl.trim())
        dataStoreRepository.putString(Constants.Preferences.WEBDAV_REMOTE_DIR, webDav.normalizedRemoteDir)
        dataStoreRepository.putString(Constants.Preferences.WEBDAV_USERNAME, webDav.username.trim())
        dataStoreRepository.putString(
            Constants.Preferences.WEBDAV_PASSWORD_ENC,
            platformSupport.encryptSecret(webDav.password)
        )
        if (enableAndActivate) {
            activateProviderIfChanged(CloudSyncProvider.WEBDAV)
            dataStoreRepository.putBoolean(Constants.Preferences.WEBDAV_ENABLED, true)
        }
        rateLimitCooldownUntilMs = 0L
    }

    suspend fun saveGitHubConfig(gitHub: GitHubSyncConfig, enableAndActivate: Boolean = true) {
        dataStoreRepository.putString(Constants.Preferences.GITHUB_REPOSITORY, gitHub.normalizedRepository)
        dataStoreRepository.putString(Constants.Preferences.GITHUB_BRANCH, gitHub.normalizedBranch)
        dataStoreRepository.putString(Constants.Preferences.GITHUB_REMOTE_DIR, gitHub.normalizedRemoteDir)
        dataStoreRepository.putString(
            Constants.Preferences.GITHUB_TOKEN_ENC,
            platformSupport.encryptSecret(gitHub.token.trim())
        )
        if (enableAndActivate) {
            activateProviderIfChanged(CloudSyncProvider.GITHUB)
            dataStoreRepository.putBoolean(Constants.Preferences.WEBDAV_ENABLED, true)
        }
        rateLimitCooldownUntilMs = 0L
    }

    suspend fun saveOneDriveConfig(oneDrive: OneDriveSyncConfig, enableAndActivate: Boolean = true) {
        dataStoreRepository.putString(Constants.Preferences.ONEDRIVE_CLIENT_ID, oneDrive.normalizedClientId)
        dataStoreRepository.putString(Constants.Preferences.ONEDRIVE_REMOTE_DIR, oneDrive.normalizedRemoteDir)
        if (oneDrive.accountEmail.isNotBlank()) {
            dataStoreRepository.putString(Constants.Preferences.ONEDRIVE_ACCOUNT_EMAIL, oneDrive.accountEmail.trim())
        }
        if (oneDrive.accessToken.isNotBlank()) {
            dataStoreRepository.putString(
                Constants.Preferences.ONEDRIVE_ACCESS_TOKEN_ENC,
                platformSupport.encryptSecret(oneDrive.accessToken)
            )
        }
        if (oneDrive.refreshToken.isNotBlank()) {
            dataStoreRepository.putString(
                Constants.Preferences.ONEDRIVE_REFRESH_TOKEN_ENC,
                platformSupport.encryptSecret(oneDrive.refreshToken)
            )
        }
        if (oneDrive.accessTokenExpiresAtMs > 0L) {
            dataStoreRepository.putString(
                Constants.Preferences.ONEDRIVE_TOKEN_EXPIRES_AT,
                oneDrive.accessTokenExpiresAtMs.toString()
            )
        }
        if (enableAndActivate && oneDrive.isConfigured) {
            activateProviderIfChanged(CloudSyncProvider.ONEDRIVE)
            dataStoreRepository.putBoolean(Constants.Preferences.WEBDAV_ENABLED, true)
        }
        rateLimitCooldownUntilMs = 0L
    }

    override suspend fun onTokensRefreshed(tokens: OneDriveAuthTokens) {
        if (tokens.accessToken.isNotBlank()) {
            dataStoreRepository.putString(
                Constants.Preferences.ONEDRIVE_ACCESS_TOKEN_ENC,
                platformSupport.encryptSecret(tokens.accessToken)
            )
        }
        if (tokens.refreshToken.isNotBlank()) {
            dataStoreRepository.putString(
                Constants.Preferences.ONEDRIVE_REFRESH_TOKEN_ENC,
                platformSupport.encryptSecret(tokens.refreshToken)
            )
        }
        if (tokens.expiresAtMs > 0L) {
            dataStoreRepository.putString(
                Constants.Preferences.ONEDRIVE_TOKEN_EXPIRES_AT,
                tokens.expiresAtMs.toString()
            )
        }
        if (tokens.accountEmail.isNotBlank()) {
            dataStoreRepository.putString(
                Constants.Preferences.ONEDRIVE_ACCOUNT_EMAIL,
                tokens.accountEmail
            )
        }
    }

    fun signInOneDrive(clientId: String, remoteDir: String) {
        val cleanedClientId = clientId.trim()
        if (cleanedClientId.isBlank()) {
            _uiState.update {
                it.copy(oneDriveAuthError = "请先填写 Microsoft Azure 应用的 Client ID")
            }
            return
        }
        if (!oneDriveOAuthLauncher.isSupported) {
            _uiState.update {
                it.copy(oneDriveAuthError = "当前平台暂不支持 OneDrive OAuth 登录")
            }
            return
        }
        if (!platformSupport.isNetworkConnected()) {
            _uiState.update {
                it.copy(oneDriveAuthError = "当前未连接网络，请检查网络后重试")
            }
            return
        }

        oneDriveSignInJob?.cancel()
        oneDriveSignInJob = scope.launch {
            _uiState.update {
                it.copy(
                    isSigningInOneDrive = true,
                    oneDriveAuthError = null,
                    testConnectionResult = null
                )
            }
            // Persist clientId & remoteDir immediately so they survive activity lifecycle
            dataStoreRepository.putString(Constants.Preferences.ONEDRIVE_CLIENT_ID, cleanedClientId)
            dataStoreRepository.putString(
                Constants.Preferences.ONEDRIVE_REMOTE_DIR,
                remoteDir.trim().replace('\\', '/').trim('/')
            )

            val result = oneDriveOAuthLauncher.signIn(cleanedClientId)
            result.onSuccess { tokens ->
                onTokensRefreshed(tokens)
                _uiState.update {
                    it.copy(
                        isSigningInOneDrive = false,
                        oneDriveAuthError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSigningInOneDrive = false,
                        oneDriveAuthError = err.message ?: "OneDrive 授权失败，请重试"
                    )
                }
            }
        }
    }

    fun cancelOneDriveSignIn() {
        oneDriveSignInJob?.cancel()
        oneDriveSignInJob = null
        oneDriveOAuthLauncher.cancelPendingSignIn()
        _uiState.update {
            it.copy(
                isSigningInOneDrive = false,
                oneDriveAuthError = null
            )
        }
    }

    suspend fun signOutOneDrive() {
        oneDriveOAuthLauncher.cancelPendingSignIn()
        dataStoreRepository.putString(Constants.Preferences.ONEDRIVE_ACCOUNT_EMAIL, "")
        dataStoreRepository.putString(Constants.Preferences.ONEDRIVE_ACCESS_TOKEN_ENC, "")
        dataStoreRepository.putString(Constants.Preferences.ONEDRIVE_REFRESH_TOKEN_ENC, "")
        dataStoreRepository.putString(Constants.Preferences.ONEDRIVE_TOKEN_EXPIRES_AT, "0")
        if (configFlow.value.activeProvider == CloudSyncProvider.ONEDRIVE) {
            dataStoreRepository.putBoolean(Constants.Preferences.WEBDAV_ENABLED, false)
        }
        _uiState.update {
            it.copy(
                isSigningInOneDrive = false,
                oneDriveAuthError = null,
                testConnectionResult = null,
                lastError = null
            )
        }
    }

    suspend fun setEnabled(enabled: Boolean) {
        dataStoreRepository.putBoolean(Constants.Preferences.WEBDAV_ENABLED, enabled)
        if (enabled) {
            triggerAutoSyncOnLaunch(force = true)
        }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        dataStoreRepository.putBoolean(Constants.Preferences.WEBDAV_AUTO_SYNC, enabled)
    }

    suspend fun setWifiOnly(wifiOnly: Boolean) {
        dataStoreRepository.putBoolean(Constants.Preferences.WEBDAV_WIFI_ONLY, wifiOnly)
    }

    fun testConnection(candidate: CloudSyncConfig) {
        scope.launch {
            _uiState.update {
                it.copy(
                    isTestingConnection = true,
                    testConnectionResult = null
                )
            }
            val provider = candidate.activeProvider
            val transport = transportRegistry.transportFor(provider)
            val result = when {
                !transport.isSupported ->
                    Result.failure(UnsupportedOperationException("当前平台暂不支持 ${provider.displayName} 同步"))
                !candidate.isConfigured ->
                    Result.failure(IllegalArgumentException("请完整填写 ${provider.displayName} 连接信息"))
                !platformSupport.isNetworkConnected() ->
                    Result.failure(IllegalStateException("当前未连接网络，请检查网络连接"))
                else ->
                    transport.testConnection(candidate)
            }
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    testConnectionResult = result
                )
            }
        }
    }

    fun syncNow() {
        scope.launch {
            executeSync(isManual = true)
        }
    }

    fun triggerAutoSyncOnLaunch(force: Boolean = false) {
        val cfg = configFlow.value
        if (!cfg.isReadyToSync || !cfg.autoSyncEnabled) return
        val nowMs = Clock.System.now().toEpochMilliseconds()
        if (!force && nowMs < rateLimitCooldownUntilMs) return
        if (!force && nowMs - lastAutoSyncAttemptMs < LAUNCH_SYNC_COOLDOWN_MS) return
        lastAutoSyncAttemptMs = nowMs
        scope.launch {
            executeSync(isManual = false)
        }
    }

    override fun onLocalDataMutated() {
        val cfg = configFlow.value
        if (!cfg.isReadyToSync || !cfg.autoSyncEnabled) return
        if (Clock.System.now().toEpochMilliseconds() < rateLimitCooldownUntilMs) return
        scheduleDebouncedAutoSync()
    }

    fun scheduleDebouncedAutoSync(delayMs: Long = AUTO_SYNC_DEBOUNCE_MS) {
        val cfg = configFlow.value
        if (!cfg.isReadyToSync || !cfg.autoSyncEnabled) return
        if (Clock.System.now().toEpochMilliseconds() < rateLimitCooldownUntilMs) return
        debouncedSyncJob?.cancel()
        debouncedSyncJob = scope.launch {
            delay(delayMs)
            executeSync(isManual = false)
        }
    }

    fun resetSyncBaselinesAndSync() {
        scope.launch {
            syncMutex.lock()
            try {
                database.syncRecordDao().deleteAllRecords()
            } finally {
                syncMutex.unlock()
            }
            executeSync(isManual = true)
        }
    }

    private suspend fun executeSync(isManual: Boolean) {
        val cfg = configFlow.value
        if (!cfg.isConfigured) {
            if (isManual) {
                _uiState.update {
                    it.copy(
                        status = SyncStatus.ERROR,
                        lastError = "请先完成 ${cfg.activeProvider.displayName} 同步配置"
                    )
                }
            }
            return
        }
        if (!cfg.enabled && !isManual) return
        if (!isManual && Clock.System.now().toEpochMilliseconds() < rateLimitCooldownUntilMs) return

        if (!platformSupport.isNetworkConnected()) {
            if (isManual) {
                _uiState.update {
                    it.copy(
                        status = SyncStatus.ERROR,
                        lastError = "当前无网络连接，请检查网络后重试"
                    )
                }
            }
            return
        }

        if (cfg.wifiOnly && !platformSupport.isWifiConnected()) {
            _uiState.update {
                it.copy(
                    status = SyncStatus.WAITING_WIFI,
                    stageMessage = "",
                    lastError = if (isManual) "已开启「仅在 Wi-Fi 下同步」，请连接 Wi-Fi 后重试" else null
                )
            }
            return
        }

        if (!syncMutex.tryLock()) {
            pendingAutoResync = true
            return
        }

        try {
            do {
                pendingAutoResync = false
                val activeCfg = configFlow.value
                if (!activeCfg.isConfigured) break
                if (activeCfg.wifiOnly && !platformSupport.isWifiConnected()) {
                    _uiState.update {
                        it.copy(status = SyncStatus.WAITING_WIFI, stageMessage = "")
                    }
                    break
                }

                val provider = activeCfg.activeProvider
                val transport = transportRegistry.transportFor(provider)

                _uiState.update {
                    it.copy(
                        status = SyncStatus.SYNCING,
                        stageMessage = "正在连接 ${provider.displayName}…",
                        lastError = null
                    )
                }

                val deviceId = getOrCreateDeviceId()
                val result = engine.sync(
                    config = activeCfg,
                    transport = transport,
                    deviceId = deviceId,
                    activeEditingNoteId = activeEditingNoteId,
                    onStage = { stage ->
                        _uiState.update { current ->
                            if (current.status == SyncStatus.SYNCING) {
                                current.copy(stageMessage = stage)
                            } else current
                        }
                    }
                )

                result.onSuccess { report ->
                    rateLimitCooldownUntilMs = 0L
                    val finishedIso = Clock.System.now().toString()
                    val summary = report.toHumanSummary()
                    dataStoreRepository.putString(lastSyncTimeKey(provider), finishedIso)
                    dataStoreRepository.putString(lastSyncSummaryKey(provider), summary)
                    _uiState.update {
                        it.copy(
                            status = SyncStatus.SUCCESS,
                            stageMessage = "",
                            lastSyncTimeIso = finishedIso,
                            lastSummary = summary,
                            lastError = null
                        )
                    }
                }.onFailure { err ->
                    val interrupted = err as? SyncInterruptedException
                    val directRateLimit = (err as? CloudSyncHttpException)?.takeIf { it.isRateLimited }
                    val isRateLimited = interrupted?.isRateLimited == true || directRateLimit != null
                    if (isRateLimited) {
                        val retryAfterSec = interrupted?.retryAfterSeconds ?: directRateLimit?.retryAfterSeconds
                        val cooldownSec = (retryAfterSec ?: DEFAULT_RATE_LIMIT_COOLDOWN_SEC)
                            .coerceIn(MIN_RATE_LIMIT_COOLDOWN_SEC, MAX_RATE_LIMIT_COOLDOWN_SEC)
                        rateLimitCooldownUntilMs = Clock.System.now().toEpochMilliseconds() + cooldownSec * 1000L
                    }

                    if (interrupted != null && interrupted.checkpointSaved && interrupted.partialReport.hasAnyChanges) {
                        val checkpointIso = Clock.System.now().toString()
                        val checkpointSummary = "已保存断点 · ${interrupted.partialReport.toHumanSummary()}"
                        dataStoreRepository.putString(lastSyncTimeKey(provider), checkpointIso)
                        dataStoreRepository.putString(lastSyncSummaryKey(provider), checkpointSummary)
                        _uiState.update {
                            it.copy(
                                status = SyncStatus.ERROR,
                                stageMessage = "",
                                lastSyncTimeIso = checkpointIso,
                                lastSummary = checkpointSummary,
                                lastError = interrupted.message
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                status = SyncStatus.ERROR,
                                stageMessage = "",
                                lastError = err.message ?: "同步失败，请稍后重试"
                            )
                        }
                    }
                    pendingAutoResync = false
                }
            } while (pendingAutoResync)
        } finally {
            syncMutex.unlock()
        }
    }

    private data class SharedSyncSettings(
        val activeProvider: CloudSyncProvider,
        val enabled: Boolean,
        val autoSyncEnabled: Boolean,
        val wifiOnly: Boolean
    )

    companion object {
        private const val AUTO_SYNC_DEBOUNCE_MS = 3_000L
        private const val LAUNCH_SYNC_COOLDOWN_MS = 30_000L
        private const val MIN_RATE_LIMIT_COOLDOWN_SEC = 60L
        private const val DEFAULT_RATE_LIMIT_COOLDOWN_SEC = 10L * 60L
        private const val MAX_RATE_LIMIT_COOLDOWN_SEC = 60L * 60L
    }
}
