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

class WebDavSyncManager(
    private val dataStoreRepository: DataStoreRepository,
    private val database: AppDatabase,
    private val transport: WebDavTransport,
    private val platformSupport: SyncPlatformSupport
) : SyncChangeNotifier {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engine = WebDavSyncEngine(database, transport, platformSupport)
    private val syncMutex = Mutex()

    private var debouncedSyncJob: Job? = null

    @Volatile
    private var pendingAutoResync: Boolean = false

    @Volatile
    private var lastAutoSyncAttemptMs: Long = 0L

    @Volatile
    private var rateLimitCooldownUntilMs: Long = 0L

    @Volatile
    private var activeEditingNoteId: String? = null

    val isSupported: Boolean
        get() = transport.isSupported

    val configFlow: StateFlow<WebDavConfig> = combine(
        combine(
            dataStoreRepository.booleanFlow(Constants.Preferences.WEBDAV_ENABLED, false),
            dataStoreRepository.stringFlow(Constants.Preferences.WEBDAV_SERVER_URL, ""),
            dataStoreRepository.stringFlow(
                Constants.Preferences.WEBDAV_REMOTE_DIR,
                WebDavConfig.DEFAULT_REMOTE_DIR
            ),
            dataStoreRepository.stringFlow(Constants.Preferences.WEBDAV_USERNAME, "")
        ) { enabled, serverUrl, remoteDir, username ->
            QuadConfig(enabled, serverUrl, remoteDir, username)
        },
        combine(
            dataStoreRepository.stringFlow(Constants.Preferences.WEBDAV_PASSWORD_ENC, ""),
            dataStoreRepository.booleanFlow(Constants.Preferences.WEBDAV_AUTO_SYNC, true),
            dataStoreRepository.booleanFlow(Constants.Preferences.WEBDAV_WIFI_ONLY, false)
        ) { encPassword, autoSync, wifiOnly ->
            Triple(platformSupport.decryptSecret(encPassword), autoSync, wifiOnly)
        }
    ) { left, right ->
        WebDavConfig(
            enabled = left.enabled,
            serverUrl = left.serverUrl,
            remoteDir = left.remoteDir.ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR },
            username = left.username,
            password = right.first,
            autoSyncEnabled = right.second,
            wifiOnly = right.third
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = readConfigBlocking()
    )

    private val _uiState = MutableStateFlow(
        SyncUiState(
            lastSyncTimeIso = dataStoreRepository.getString(Constants.Preferences.WEBDAV_LAST_SYNC_TIME, ""),
            lastSummary = dataStoreRepository.getString(Constants.Preferences.WEBDAV_LAST_SYNC_SUMMARY, "")
        )
    )
    val uiState: StateFlow<SyncUiState> = _uiState.asStateFlow()

    private fun readConfigBlocking(): WebDavConfig {
        val encPass = dataStoreRepository.getString(Constants.Preferences.WEBDAV_PASSWORD_ENC, "")
        return WebDavConfig(
            enabled = dataStoreRepository.getBoolean(Constants.Preferences.WEBDAV_ENABLED, false),
            serverUrl = dataStoreRepository.getString(Constants.Preferences.WEBDAV_SERVER_URL, ""),
            remoteDir = dataStoreRepository.getString(
                Constants.Preferences.WEBDAV_REMOTE_DIR,
                WebDavConfig.DEFAULT_REMOTE_DIR
            ).ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR },
            username = dataStoreRepository.getString(Constants.Preferences.WEBDAV_USERNAME, ""),
            password = platformSupport.decryptSecret(encPass),
            autoSyncEnabled = dataStoreRepository.getBoolean(Constants.Preferences.WEBDAV_AUTO_SYNC, true),
            wifiOnly = dataStoreRepository.getBoolean(Constants.Preferences.WEBDAV_WIFI_ONLY, false)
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

    suspend fun saveConfig(config: WebDavConfig) {
        dataStoreRepository.putBoolean(Constants.Preferences.WEBDAV_ENABLED, config.enabled)
        dataStoreRepository.putString(Constants.Preferences.WEBDAV_SERVER_URL, config.serverUrl.trim())
        dataStoreRepository.putString(
            Constants.Preferences.WEBDAV_REMOTE_DIR,
            config.normalizedRemoteDir
        )
        dataStoreRepository.putString(Constants.Preferences.WEBDAV_USERNAME, config.username.trim())
        dataStoreRepository.putString(
            Constants.Preferences.WEBDAV_PASSWORD_ENC,
            platformSupport.encryptSecret(config.password)
        )
        dataStoreRepository.putBoolean(Constants.Preferences.WEBDAV_AUTO_SYNC, config.autoSyncEnabled)
        dataStoreRepository.putBoolean(Constants.Preferences.WEBDAV_WIFI_ONLY, config.wifiOnly)
        rateLimitCooldownUntilMs = 0L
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

    fun testConnection(candidate: WebDavConfig) {
        scope.launch {
            _uiState.update {
                it.copy(
                    isTestingConnection = true,
                    testConnectionResult = null
                )
            }
            val result = if (!candidate.isConfigured) {
                Result.failure(IllegalArgumentException("请完整填写服务器地址、账号与密码"))
            } else if (!platformSupport.isNetworkConnected()) {
                Result.failure(IllegalStateException("当前未连接网络，请检查网络连接"))
            } else {
                transport.testConnection(candidate).map { "连接成功，WebDAV 目录读写正常" }
            }
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    testConnectionResult = result
                )
            }
        }
    }

    /**
     * Manual one-tap sync from Settings or Navigation Drawer.
     */
    fun syncNow() {
        scope.launch {
            executeSync(isManual = true)
        }
    }

    /**
     * Called on app launch / foreground resume (after unlock if app lock is set).
     */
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

    /**
     * Called whenever local notes or folders change (debounced to batch rapid edits).
     */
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

    /**
     * Clears local sync baselines so the next sync performs a full safe 3-way comparison
     * (useful if user manually cleared the remote WebDAV folder).
     */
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
                        lastError = "请先配置 WebDAV 服务器地址与账号密码"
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

                _uiState.update {
                    it.copy(
                        status = SyncStatus.SYNCING,
                        stageMessage = "正在连接 WebDAV…",
                        lastError = null
                    )
                }

                val deviceId = getOrCreateDeviceId()
                val result = engine.sync(
                    config = activeCfg,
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
                    dataStoreRepository.putString(Constants.Preferences.WEBDAV_LAST_SYNC_TIME, finishedIso)
                    dataStoreRepository.putString(Constants.Preferences.WEBDAV_LAST_SYNC_SUMMARY, summary)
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
                    val directRateLimit = (err as? WebDavHttpException)?.takeIf { it.isRateLimited }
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
                        dataStoreRepository.putString(Constants.Preferences.WEBDAV_LAST_SYNC_TIME, checkpointIso)
                        dataStoreRepository.putString(Constants.Preferences.WEBDAV_LAST_SYNC_SUMMARY, checkpointSummary)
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

    private data class QuadConfig(
        val enabled: Boolean,
        val serverUrl: String,
        val remoteDir: String,
        val username: String
    )

    companion object {
        private const val AUTO_SYNC_DEBOUNCE_MS = 3_000L
        private const val LAUNCH_SYNC_COOLDOWN_MS = 30_000L
        private const val MIN_RATE_LIMIT_COOLDOWN_SEC = 60L
        private const val DEFAULT_RATE_LIMIT_COOLDOWN_SEC = 10L * 60L
        private const val MAX_RATE_LIMIT_COOLDOWN_SEC = 60L * 60L
    }
}
