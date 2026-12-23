package org.yangdai.kori.presentation.screen.main

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kfile.BackupExportResult
import kfile.PlatformFile
import kfile.fileName
import kfile.lastModified
import kfile.readText
import kfile.suitableNoteType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import org.yangdai.kori.data.local.dao.FolderDao
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSearchHit
import org.yangdai.kori.data.local.entity.NoteSummary
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.data.local.search.shouldUseSearchSnippet
import org.yangdai.kori.data.local.search.tokenizeSearchQuery
import org.yangdai.kori.data.local.entity.SyncRecordEntity
import org.yangdai.kori.data.local.entity.TodoEntity
import org.yangdai.kori.data.local.entity.TodoSubTask
import org.yangdai.kori.data.local.entity.decodeTodoSubTasks
import org.yangdai.kori.data.local.entity.defaultFolderColor
import org.yangdai.kori.data.local.entity.encodeTodoSubTasks
import org.yangdai.kori.presentation.screen.note.NoteLaunchCache
import kotlin.concurrent.Volatile
import org.yangdai.kori.data.sync.CloudSyncConfig
import org.yangdai.kori.data.sync.CloudSyncManager
import org.yangdai.kori.data.sync.CloudSyncProvider
import org.yangdai.kori.data.sync.GitHubSyncConfig
import org.yangdai.kori.data.sync.OneDriveSyncConfig
import org.yangdai.kori.data.sync.SyncUiState
import org.yangdai.kori.data.sync.WebDavConfig
import org.yangdai.kori.domain.model.FolderDeleteMode
import org.yangdai.kori.domain.model.FolderTreeNode
import org.yangdai.kori.domain.model.SubFolderSelection
import org.yangdai.kori.domain.model.buildFolderHierarchy
import org.yangdai.kori.domain.model.canAssignParentFolder
import org.yangdai.kori.domain.model.computeExcludedFolderIds
import org.yangdai.kori.domain.model.sanitizeTwoLevelFolders
import org.yangdai.kori.domain.repository.DataStoreRepository
import org.yangdai.kori.domain.repository.FolderRepository
import org.yangdai.kori.domain.repository.NoteRepository
import org.yangdai.kori.domain.repository.SnapshotRepository
import org.yangdai.kori.domain.repository.TodoRepository
import org.yangdai.kori.domain.sort.FolderSortType
import org.yangdai.kori.domain.sort.NoteSortType
import org.yangdai.kori.presentation.component.main.DrawerItem
import org.yangdai.kori.presentation.component.main.card.NoteCardUiModel
import org.yangdai.kori.presentation.component.main.card.toCardUiModel
import org.yangdai.kori.presentation.screen.settings.AppColor
import org.yangdai.kori.presentation.screen.settings.AppFontFamily
import org.yangdai.kori.presentation.screen.settings.AppPaletteStyle
import org.yangdai.kori.presentation.screen.settings.AppTheme
import org.yangdai.kori.presentation.screen.settings.DEFAULT_CUSTOM_SEED_COLOR
import org.yangdai.kori.presentation.screen.settings.DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR
import org.yangdai.kori.presentation.screen.settings.PinColorMode
import org.yangdai.kori.presentation.screen.settings.SubFolderPillColorMode
import org.yangdai.kori.presentation.screen.settings.BackupData
import org.yangdai.kori.presentation.screen.settings.BackupPackagePayload
import org.yangdai.kori.presentation.screen.settings.CardPaneState
import org.yangdai.kori.presentation.screen.settings.CardSize
import org.yangdai.kori.presentation.screen.settings.DataActionState
import org.yangdai.kori.presentation.screen.settings.EditorPaneState
import org.yangdai.kori.presentation.screen.settings.OpenNoteBackupData
import org.yangdai.kori.presentation.screen.settings.SecurityPaneState
import org.yangdai.kori.presentation.screen.settings.AppMotionStyle
import org.yangdai.kori.presentation.screen.settings.AppMotionStyle.Companion.toInt
import org.yangdai.kori.presentation.theme.DEFAULT_MOTION_SPEED
import org.yangdai.kori.presentation.theme.sanitizeMotionSpeed
import org.yangdai.kori.presentation.screen.settings.StylePaneState
import org.yangdai.kori.presentation.screen.settings.SubFolderBarAnimationMode
import org.yangdai.kori.presentation.screen.settings.TemplatePaneState
import org.yangdai.kori.presentation.screen.settings.decryptBackupDataWithCompatibility
import org.yangdai.kori.presentation.screen.settings.extractBackupMediaRelativePaths
import org.yangdai.kori.presentation.util.Constants
import org.yangdai.kori.presentation.util.SampleMarkdownNote
import org.yangdai.kori.presentation.util.SampleTodoNote
import kotlin.io.encoding.Base64
import kotlin.math.round
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

class MainViewModel(
    private val folderRepository: FolderRepository,
    private val noteRepository: NoteRepository,
    private val todoRepository: TodoRepository,
    private val snapshotRepository: SnapshotRepository,
    private val dataStoreRepository: DataStoreRepository,
    private val cloudSyncManager: CloudSyncManager
) : ViewModel() {

    val isCloudSyncSupported: Boolean
        get() = cloudSyncManager.isSupported

    val defaultOneDriveClientId: String
        get() = cloudSyncManager.defaultOneDriveClientId

    val cloudSyncConfig: StateFlow<CloudSyncConfig> = cloudSyncManager.configFlow
    val cloudSyncState: StateFlow<SyncUiState> = cloudSyncManager.uiState

    fun selectCloudSyncProvider(provider: CloudSyncProvider) {
        viewModelScope.launch {
            cloudSyncManager.selectProvider(provider)
        }
    }

    fun saveWebDavConfig(config: WebDavConfig, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            cloudSyncManager.saveWebDavConfig(config, enableAndActivate = true)
            onSaved()
        }
    }

    fun saveGitHubConfig(config: GitHubSyncConfig, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            cloudSyncManager.saveGitHubConfig(config, enableAndActivate = true)
            onSaved()
        }
    }

    fun saveOneDriveConfig(config: OneDriveSyncConfig, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            cloudSyncManager.saveOneDriveConfig(config, enableAndActivate = true)
            onSaved()
        }
    }

    fun signInOneDrive(clientId: String, remoteDir: String) {
        cloudSyncManager.signInOneDrive(clientId, remoteDir)
    }

    fun cancelOneDriveSignIn() {
        cloudSyncManager.cancelOneDriveSignIn()
    }

    fun clearOneDriveAuthError() {
        cloudSyncManager.clearOneDriveAuthError()
    }

    fun signOutOneDrive() {
        viewModelScope.launch {
            cloudSyncManager.signOutOneDrive()
        }
    }

    fun setCloudSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            cloudSyncManager.setEnabled(enabled)
        }
    }

    fun setCloudAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            cloudSyncManager.setAutoSyncEnabled(enabled)
        }
    }

    fun setCloudWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            cloudSyncManager.setWifiOnly(wifiOnly)
        }
    }

    fun testCloudSyncConnection(candidate: CloudSyncConfig) {
        cloudSyncManager.testConnection(candidate)
    }

    fun clearCloudSyncTestResult() {
        cloudSyncManager.clearTestConnectionResult()
    }

    fun syncCloudNow() {
        cloudSyncManager.syncNow()
    }

    fun resetCloudSyncBaselinesAndSync() {
        cloudSyncManager.resetSyncBaselinesAndSync()
    }

    fun triggerAutoSyncOnLaunch(force: Boolean = false) {
        cloudSyncManager.triggerAutoSyncOnLaunch(force)
    }

    private var _pendingSettingsSection: Int? = null

    fun openSettingsSection(sectionId: Int) {
        _pendingSettingsSection = sectionId
    }

    fun consumePendingSettingsSection(): Int? {
        val next = _pendingSettingsSection
        _pendingSettingsSection = null
        return next
    }

    val isAppProtected: StateFlow<Boolean> = dataStoreRepository
        .stringFlow(Constants.Preferences.PASSWORD)
        .map { password -> password.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _currentDrawerItem = MutableStateFlow<DrawerItem>(DrawerItem.AllNotes)
    val currentDrawerItem: StateFlow<DrawerItem> = _currentDrawerItem.asStateFlow()
    private var lastNotesDrawerItem: DrawerItem = DrawerItem.AllNotes

    private val _selectedSubFolderByParent = MutableStateFlow<Map<String, SubFolderSelection>>(emptyMap())
    val selectedSubFolderByParent: StateFlow<Map<String, SubFolderSelection>> =
        _selectedSubFolderByParent.asStateFlow()

    fun selectDrawerItem(item: DrawerItem) {
        clearSearchAndDateFilter()
        if (item is DrawerItem.Folder && item.folder.isSubFolder) {
            val parentId = item.folder.parentId
            val parent = foldersWithNoteCounts.value.firstOrNull { it.folder.id == parentId }?.folder
            if (parent != null) {
                val parentItem = DrawerItem.Folder(parent)
                lastNotesDrawerItem = parentItem
                _currentDrawerItem.value = parentItem
                selectSubFolder(parent.id, SubFolderSelection.SubFolder(item.folder.id))
                return
            }
        }
        if (item !is DrawerItem.Todo && item !is DrawerItem.Trash) {
            lastNotesDrawerItem = item
        }
        _currentDrawerItem.value = item
    }

    fun selectTopFolderFromDrawer(folder: FolderEntity) {
        clearSearchAndDateFilter()
        val folderItem = DrawerItem.Folder(folder)
        lastNotesDrawerItem = folderItem
        _currentDrawerItem.value = folderItem
        selectSubFolder(folder.id, SubFolderSelection.All)
    }

    fun returnToNotesSection() {
        val target = when (val previous = lastNotesDrawerItem) {
            is DrawerItem.Folder -> {
                val matched = foldersWithNoteCounts.value
                    .firstOrNull { it.folder.id == previous.folder.id }
                    ?.folder
                if (matched != null) DrawerItem.Folder(matched) else DrawerItem.AllNotes
            }
            is DrawerItem.Todo, is DrawerItem.Trash -> DrawerItem.AllNotes
            else -> previous
        }
        selectDrawerItem(target)
    }

    fun returnToNotesFromTodo() = returnToNotesSection()

    fun selectSubFolder(parentFolderId: String, selection: SubFolderSelection) {
        _selectedSubFolderByParent.update { current ->
            if (current[parentFolderId] == selection) current
            else current + (parentFolderId to selection)
        }
    }

    private val _searchKeyword = MutableStateFlow("")
    val searchKeyword: StateFlow<String> = _searchKeyword.asStateFlow()
    private val _dateFilter = MutableStateFlow<NoteDateFilter?>(null)
    val dateFilter: StateFlow<NoteDateFilter?> = _dateFilter.asStateFlow()
    private var searchHistoryJob: Job? = null

    val searchHistorySet: StateFlow<Set<String>> = dataStoreRepository
        .stringSetFlow(Constants.Preferences.SEARCH_HISTORY)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())

    // 排序相关
    var noteSortType by mutableStateOf(NoteSortType.UPDATE_TIME_DESC)
        private set

    private val _noteSortTypeFlow = dataStoreRepository
        .intFlow(Constants.Preferences.NOTE_SORT_TYPE)
        .map { NoteSortType.fromValue(it).also { sortType -> noteSortType = sortType } }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val allNoteSummaries: StateFlow<List<NoteSummary>> = _noteSortTypeFlow
        .flatMapLatest { sortType ->
            noteRepository.getAllNoteSummaries(sortType)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    private data class CardCacheKey(
        val id: String,
        val createdAt: String,
        val updatedAt: String,
        val isPinned: Boolean,
        val folderId: String?,
        val noteType: NoteType,
        val title: String,
        val previewTitle: String,
        val previewText: String,
        val formattedPreview: String,
        val firstImageUrl: String?,
        val summaryVersion: Int
    )

    private fun NoteSummary.toCardCacheKey(): CardCacheKey = CardCacheKey(
        id = id,
        createdAt = createdAt,
        updatedAt = updatedAt,
        isPinned = isPinned,
        folderId = folderId,
        noteType = noteType,
        title = title,
        previewTitle = previewTitle,
        previewText = previewText,
        formattedPreview = formattedPreview,
        firstImageUrl = firstImageUrl,
        summaryVersion = summaryVersion
    )

    // Pre-computed card models mapped incrementally off the main thread without reading `content`.
    private var lastCardCacheDay: LocalDate? = null
    @Volatile
    private var cardModelCacheSnapshot: Pair<LocalDate?, Map<CardCacheKey, NoteCardUiModel>> =
        Pair(null, emptyMap())

    private fun mapSummariesToCardUiModels(summaries: List<NoteSummary>): List<NoteCardUiModel> {
        if (summaries.isEmpty()) {
            lastCardCacheDay = null
            cardModelCacheSnapshot = Pair(null, emptyMap())
            return emptyList()
        }
        val tz = TimeZone.currentSystemDefault()
        val today = Clock.System.now().toLocalDateTime(tz).date
        val (snapshotDay, snapshotMap) = cardModelCacheSnapshot
        val previousCache = if (lastCardCacheDay == today && snapshotDay == today) snapshotMap else emptyMap()
        val nextCache = HashMap<CardCacheKey, NoteCardUiModel>(summaries.size)
        val result = ArrayList<NoteCardUiModel>(summaries.size)
        for (summary in summaries) {
            val key = summary.toCardCacheKey()
            val cached = previousCache[key]
            val model = cached ?: summary.toCardUiModel(tz = tz, today = today)
            nextCache[key] = model
            result.add(model)
        }
        lastCardCacheDay = today
        cardModelCacheSnapshot = Pair(today, nextCache)
        return result
    }

    private fun mapSummariesReusingCache(summaries: List<NoteSummary>): List<NoteCardUiModel> {
        if (summaries.isEmpty()) return emptyList()
        val tz = TimeZone.currentSystemDefault()
        val today = Clock.System.now().toLocalDateTime(tz).date
        val (snapshotDay, snapshotMap) = cardModelCacheSnapshot
        val cache = if (snapshotDay == today) snapshotMap else emptyMap()
        val result = ArrayList<NoteCardUiModel>(summaries.size)
        for (summary in summaries) {
            val model = cache[summary.toCardCacheKey()] ?: summary.toCardUiModel(tz = tz, today = today)
            result.add(model)
        }
        return result
    }

    val allNoteCards: StateFlow<List<NoteCardUiModel>> = allNoteSummaries
        .map { summaries -> mapSummariesToCardUiModels(summaries) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val noteCardsByFolderId: StateFlow<Map<String?, List<NoteCardUiModel>>> = allNoteCards
        .map { cards -> cards.groupBy { it.folderId } }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyMap()
        )

    val uncategorizedNoteCards: StateFlow<List<NoteCardUiModel>> = allNoteCards
        .map { cards -> cards.filter { it.folderId == null } }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    // 计数（uncategorized 直接从 allNoteSummaries 派生，避免冷启动额外并发查库）
    val uncategorizedNotesCount: StateFlow<Int> = allNoteSummaries
        .map { notes -> notes.count { it.folderId == null } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val pinnedNoteIds: StateFlow<Set<String>> = allNoteSummaries
        .map { notes -> notes.asSequence().filter { it.isPinned }.map { it.id }.toSet() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())

    val trashNotesCount: StateFlow<Int> = noteRepository.getTrashNotesCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    val allTodos: StateFlow<List<TodoEntity>> = todoRepository.getAllTodos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val activeTodosCount: StateFlow<Int> = todoRepository.getActiveTodosCount()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun addTodo(
        title: String,
        note: String = "",
        isPinned: Boolean = false,
        dueDate: String? = null,
        subTasks: List<TodoSubTask> = emptyList()
    ) {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return
        val cleanedSubTasks = subTasks
            .map { it.copy(title = it.title.trim()) }
            .filter { it.title.isNotEmpty() }
        viewModelScope.launch {
            val now = Clock.System.now().toString()
            val minOrder = todoRepository.getMinSortOrder(isPinned) ?: 0
            val todo = TodoEntity(
                id = Uuid.random().toString(),
                title = trimmedTitle,
                note = note.trim(),
                isCompleted = false,
                isPinned = isPinned,
                dueDate = dueDate?.takeIf { it.isNotBlank() },
                subtasksJson = encodeTodoSubTasks(cleanedSubTasks),
                sortOrder = minOrder - 1,
                createdAt = now,
                updatedAt = now,
                completedAt = null
            )
            todoRepository.insertTodo(todo)
        }
    }

    fun toggleTodoCompleted(todo: TodoEntity) {
        viewModelScope.launch {
            val now = Clock.System.now().toString()
            val updated = if (!todo.isCompleted) {
                todo.copy(
                    isCompleted = true,
                    completedAt = now,
                    updatedAt = now
                )
            } else {
                val minOrder = todoRepository.getMinSortOrder(todo.isPinned) ?: 0
                todo.copy(
                    isCompleted = false,
                    completedAt = null,
                    sortOrder = minOrder - 1,
                    updatedAt = now
                )
            }
            todoRepository.updateTodo(updated)
        }
    }

    fun toggleTodoPinned(todo: TodoEntity) {
        viewModelScope.launch {
            val now = Clock.System.now().toString()
            val newPinned = !todo.isPinned
            val newSortOrder = if (!todo.isCompleted) {
                (todoRepository.getMinSortOrder(newPinned) ?: 0) - 1
            } else {
                todo.sortOrder
            }
            todoRepository.updateTodo(
                todo.copy(
                    isPinned = newPinned,
                    sortOrder = newSortOrder,
                    updatedAt = now
                )
            )
        }
    }

    fun updateTodoDetails(
        todo: TodoEntity,
        title: String,
        note: String,
        isPinned: Boolean,
        dueDate: String?,
        subTasks: List<TodoSubTask>,
        isCompleted: Boolean
    ) {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return
        val cleanedSubTasks = subTasks
            .map { it.copy(title = it.title.trim()) }
            .filter { it.title.isNotEmpty() }
        viewModelScope.launch {
            val now = Clock.System.now().toString()
            val nextCompletedAt = when {
                isCompleted && !todo.isCompleted -> now
                isCompleted -> todo.completedAt ?: now
                else -> null
            }
            val nextSortOrder = if (!isCompleted && (isPinned != todo.isPinned || todo.isCompleted)) {
                (todoRepository.getMinSortOrder(isPinned) ?: 0) - 1
            } else {
                todo.sortOrder
            }
            todoRepository.updateTodo(
                todo.copy(
                    title = trimmedTitle,
                    note = note.trim(),
                    isPinned = isPinned,
                    dueDate = dueDate?.takeIf { it.isNotBlank() },
                    subtasksJson = encodeTodoSubTasks(cleanedSubTasks),
                    isCompleted = isCompleted,
                    completedAt = nextCompletedAt,
                    sortOrder = nextSortOrder,
                    updatedAt = now
                )
            )
        }
    }

    fun toggleTodoSubTask(todo: TodoEntity, subTaskId: String) {
        viewModelScope.launch {
            val current = decodeTodoSubTasks(todo.subtasksJson)
            val updatedList = current.map { sub ->
                if (sub.id == subTaskId) sub.copy(isCompleted = !sub.isCompleted) else sub
            }
            todoRepository.updateTodo(
                todo.copy(
                    subtasksJson = encodeTodoSubTasks(updatedList),
                    updatedAt = Clock.System.now().toString()
                )
            )
        }
    }

    fun reorderTodos(orderedIds: List<String>) {
        if (orderedIds.isEmpty()) return
        viewModelScope.launch {
            todoRepository.updateTodosOrder(orderedIds)
        }
    }

    fun deleteTodo(todo: TodoEntity) {
        viewModelScope.launch {
            todoRepository.deleteTodoById(todo.id)
        }
    }

    fun deleteTodos(todos: List<TodoEntity>) {
        if (todos.isEmpty()) return
        viewModelScope.launch {
            todoRepository.deleteTodosByIds(todos.map { it.id })
        }
    }

    fun restoreDeletedTodos(todos: List<TodoEntity>) {
        if (todos.isEmpty()) return
        viewModelScope.launch {
            val now = Clock.System.now().toString()
            todoRepository.insertTodos(todos.map { it.copy(updatedAt = now) })
        }
    }

    val templateNotesCount = noteRepository.getTemplatesCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    // 获取最近访问的文件列表
    val recentFiles = dataStoreRepository.stringSetFlow(Constants.Preferences.RECENT_FILES)
        .map { it.toList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val debouncedSearchKeyword: StateFlow<String> = _searchKeyword
        .map { it.trim() }
        .distinctUntilChanged()
        .flatMapLatest { keyword ->
            if (keyword.isEmpty()) {
                flowOf("")
            } else {
                flow {
                    delay(90L)
                    emit(keyword)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ""
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val searchResultHits: StateFlow<List<NoteSearchHit>> = combine(
        debouncedSearchKeyword,
        _dateFilter,
        _noteSortTypeFlow
    ) { keyword, filter, sortType ->
        Triple(keyword, filter, sortType)
    }.flatMapLatest { (keyword, filter, sortType) ->
        when {
            keyword.isEmpty() && filter == null -> flowOf(emptyList())
            keyword.isEmpty() && filter != null -> {
                val tz = TimeZone.currentSystemDefault()
                allNoteSummaries.map { notes ->
                    notes.filter { filter.matches(it, tz) }.map { NoteSearchHit(it) }
                }
            }

            filter == null -> noteRepository.searchNoteHitsByKeyword(keyword, sortType)
            else -> {
                val tz = TimeZone.currentSystemDefault()
                noteRepository.searchNoteHitsByKeyword(keyword, sortType)
                    .map { hits -> hits.filter { filter.matches(it.summary, tz) } }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val searchResultSummaries: StateFlow<List<NoteSummary>> = searchResultHits
        .map { hits -> hits.map { it.summary } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val searchResultCards: StateFlow<List<NoteCardUiModel>> = combine(
        searchResultHits,
        debouncedSearchKeyword
    ) { hits, keyword ->
        if (hits.isEmpty()) return@combine emptyList()
        val baseCards = mapSummariesReusingCache(hits.map { it.summary })
        val terms = tokenizeSearchQuery(keyword)
        if (terms.isEmpty()) return@combine baseCards
        baseCards.mapIndexed { index, card ->
            val snippet = hits[index].matchedSnippet
            if (snippet != null && shouldUseSearchSnippet(card.resolvedTitle, card.resolvedPreview, terms)) {
                card.copy(searchSnippet = snippet)
            } else {
                card
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val templateNotes: StateFlow<List<NoteEntity>> = _noteSortTypeFlow
        .flatMapLatest { sortType ->
            noteRepository.getAllTemplates(sortType)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val trashNotes: StateFlow<Pair<List<NoteCardUiModel>, String>> = _noteSortTypeFlow
        .flatMapLatest { sortType ->
            combine(
                noteRepository.getTrashNoteSummaries(sortType),
                noteRepository.getTrashNotesTotalBytes()
            ) { summaries, totalBytes ->
                val sizeString = when {
                    totalBytes <= 0L -> ""
                    totalBytes < 1024L -> "$totalBytes B"
                    totalBytes < 1024L * 1024L -> {
                        val kb = totalBytes / 1024.0
                        "${(round(kb * 100) / 100)} KB"
                    }

                    else -> {
                        val mb = totalBytes / 1024.0 / 1024.0
                        "${(round(mb * 100) / 100)} MB"
                    }
                }
                val tz = TimeZone.currentSystemDefault()
                val today = Clock.System.now().toLocalDateTime(tz).date
                val cards = summaries.map { it.toCardUiModel(tz = tz, today = today) }
                Pair(cards, sizeString)
            }.flowOn(Dispatchers.Default)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = Pair(emptyList(), "")
        )

    var folderSortType by mutableStateOf(FolderSortType.CREATE_TIME_DESC)
        private set

    private val _folderSortTypeFlow = dataStoreRepository
        .intFlow(Constants.Preferences.FOLDER_SORT_TYPE)
        .map {
            FolderSortType.fromValue(it).also { sortType -> folderSortType = sortType }
        }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val foldersWithNoteCounts: StateFlow<List<FolderDao.FolderWithNoteCount>> = _folderSortTypeFlow
        .flatMapLatest { sortType ->
            folderRepository.getFoldersWithNoteCounts(sortType)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val folderHierarchy: StateFlow<List<FolderTreeNode>> = foldersWithNoteCounts
        .map { buildFolderHierarchy(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val excludedFromAllFolderIds: StateFlow<Set<String>> = foldersWithNoteCounts
        .map { entries -> computeExcludedFolderIds(entries.map { it.folder }) }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptySet()
        )

    /** 「全部」标签页实际展示的笔记列表（过滤掉开启了「不在全部中显示」的文件夹及其继承子文件夹） */
    val visibleAllNoteCards: StateFlow<List<NoteCardUiModel>> = combine(
        allNoteCards,
        excludedFromAllFolderIds
    ) { cards, excludedIds ->
        if (excludedIds.isEmpty()) cards else cards.filter { it.folderId !in excludedIds }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    /** 抽屉「全部内容」计数（与「全部」标签页可见笔记数保持一致） */
    val activeNotesCount: StateFlow<Int> = combine(
        allNoteSummaries,
        excludedFromAllFolderIds
    ) { notes, excludedIds ->
        if (excludedIds.isEmpty()) notes.size else notes.count { it.folderId !in excludedIds }
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            noteRepository.backfillMissingSummaries()
            noteRepository.backfillMissingSearchIndex()
        }
        viewModelScope.launch(Dispatchers.IO) {
            delay(650L)
            visibleAllNoteCards
                .map { cards -> cards.take(8).map { it.id } }
                .distinctUntilChanged()
                .collect { topIds ->
                    for (id in topIds) {
                        noteRepository.prefetchNote(id)
                    }
                }
        }
        viewModelScope.launch {
            foldersWithNoteCounts.collect { folders ->
                val byId = folders.associateBy { it.folder.id }
                val current = _currentDrawerItem.value
                if (current is DrawerItem.Folder) {
                    val matched = byId[current.folder.id]?.folder
                    if (matched != null) {
                        val pid = matched.parentId?.takeIf { it.isNotBlank() }
                        val parentFolder = pid?.let { byId[it]?.folder }
                        if (parentFolder != null && parentFolder.parentId.isNullOrBlank()) {
                            // Current top-level folder became a subfolder -> keep user on its parent + subfolder filter
                            _currentDrawerItem.value = DrawerItem.Folder(parentFolder)
                            selectSubFolder(parentFolder.id, SubFolderSelection.SubFolder(matched.id))
                        } else if (matched != current.folder) {
                            _currentDrawerItem.value = DrawerItem.Folder(matched)
                        }
                    } else {
                        _currentDrawerItem.value = DrawerItem.AllNotes
                    }
                }

                // Prune stale subfolder selections if a child folder was deleted or promoted
                val childrenByParent = folders
                    .filter { !it.folder.parentId.isNullOrBlank() }
                    .groupBy({ it.folder.parentId!! }, { it.folder.id })
                _selectedSubFolderByParent.update { existing ->
                    if (existing.isEmpty()) existing
                    else buildMap {
                        existing.forEach { (parentId, sel) ->
                            val validChildren = childrenByParent[parentId].orEmpty()
                            if (validChildren.isEmpty()) {
                                // No longer has children -> reset
                            } else if (sel is SubFolderSelection.SubFolder && sel.folderId !in validChildren) {
                                put(parentId, SubFolderSelection.All)
                            } else {
                                put(parentId, sel)
                            }
                        }
                    }
                }
            }
        }
    }

    fun createFolder(
        name: String,
        colorValue: Long = defaultFolderColor,
        isStarred: Boolean = false,
        parentId: String? = null,
        excludeFromAll: Boolean = false
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val allFolders = foldersWithNoteCounts.value.map { it.folder }
            val safeParentId = parentId?.takeIf { it.isNotBlank() }
                ?.takeIf { canAssignParentFolder("", it, allFolders) }
            val nextOrder = (foldersWithNoteCounts.value.maxOfOrNull { it.folder.sortOrder } ?: -1) + 1
            folderRepository.insertFolder(
                FolderEntity(
                    id = Uuid.random().toString(),
                    name = trimmed,
                    colorValue = colorValue,
                    isStarred = isStarred,
                    sortOrder = nextOrder,
                    parentId = safeParentId,
                    excludeFromAll = excludeFromAll
                )
            )
        }
    }

    fun updateFolder(folder: FolderEntity) {
        viewModelScope.launch {
            folderRepository.updateFolder(folder)
        }
    }

    fun moveFolderToTopLevel(folder: FolderEntity) {
        if (!folder.isSubFolder) return
        viewModelScope.launch {
            folderRepository.updateFolder(folder.copy(parentId = null))
        }
    }

    fun toggleFolderPin(folder: FolderEntity) {
        viewModelScope.launch {
            folderRepository.updateFolder(folder.copy(isStarred = !folder.isStarred))
        }
    }

    fun toggleFolderExcludeFromAll(folder: FolderEntity) {
        viewModelScope.launch {
            folderRepository.updateFolder(folder.copy(excludeFromAll = !folder.excludeFromAll))
        }
    }

    fun deleteFolder(folder: FolderEntity) {
        viewModelScope.launch {
            folderRepository.deleteFolder(folder)
        }
    }

    fun deleteParentFolder(folderId: String, mode: FolderDeleteMode) {
        viewModelScope.launch {
            folderRepository.deleteParentFolder(folderId, mode)
        }
    }

    fun setFolderSorting(sortType: FolderSortType) {
        viewModelScope.launch {
            dataStoreRepository.putInt(Constants.Preferences.FOLDER_SORT_TYPE, sortType.value)
        }
    }

    fun searchNotes(keyword: String) {
        _searchKeyword.value = keyword
        searchHistoryJob?.cancel()
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return
        searchHistoryJob = viewModelScope.launch {
            val currentSet = searchHistorySet.value
            // 创建一个新集合，首先添加新关键词，然后添加旧的关键词，但总数不超过30
            val newSet = buildSet {
                add(trimmed)  // 确保新关键词在最前面
                addAll(currentSet.filter { it != trimmed }.take(29))  // 过滤掉相同的关键词，并限制只取29个
            }
            dataStoreRepository.putStringSet(Constants.Preferences.SEARCH_HISTORY, newSet)
        }
    }

    fun setDateFilter(filter: NoteDateFilter?) {
        _dateFilter.value = filter
    }

    fun clearDateFilter() {
        _dateFilter.value = null
    }

    fun clearSearchAndDateFilter() {
        _searchKeyword.value = ""
        _dateFilter.value = null
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            dataStoreRepository.putStringSet(Constants.Preferences.SEARCH_HISTORY, emptySet())
        }
    }

    fun deleteNotes(noteIds: Set<String>) {
        viewModelScope.launch {
            noteRepository.deleteNoteByIds(noteIds.toList())
        }
    }

    fun setNotesPinned(noteIds: Set<String>, pinned: Boolean) {
        if (noteIds.isEmpty()) return
        viewModelScope.launch {
            noteRepository.setNotesPinned(noteIds.toList(), pinned)
        }
    }

    fun duplicateNotes(noteIds: Set<String>) {
        if (noteIds.isEmpty()) return
        viewModelScope.launch {
            noteRepository.duplicateNotes(noteIds.toList())
        }
    }

    fun moveNotesToFolder(noteIds: Set<String>, folderId: String?) {
        if (noteIds.isEmpty()) return
        viewModelScope.launch {
            noteRepository.moveNotesToFolder(noteIds.toList(), folderId)
        }
    }

    fun moveNotesToTrash(noteIds: Set<String>) {
        if (noteIds.isEmpty()) return
        viewModelScope.launch {
            noteRepository.moveNotesToTrash(noteIds.toList())
        }
    }

    fun restoreNotesFromTrash(noteIds: Set<String>) {
        if (noteIds.isEmpty()) return
        viewModelScope.launch {
            noteRepository.restoreNotesFromTrash(noteIds.toList())
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            noteRepository.emptyTrash()
        }
    }

    fun restoreAllNotesFromTrash() {
        viewModelScope.launch {
            noteRepository.restoreAllFromTrash()
        }
    }

    // 笔记排序设置
    fun setNoteSorting(sortType: NoteSortType) {
        viewModelScope.launch {
            dataStoreRepository.putInt(Constants.Preferences.NOTE_SORT_TYPE, sortType.value)
            noteSortType = sortType
        }
    }

    suspend fun addSampleNote(noteType: NoteType): String {
        val noteId = Uuid.random().toString()
        noteRepository.insertNote(
            NoteEntity(
                id = noteId,
                title = "Sample Note" + when (noteType) {
                    NoteType.MARKDOWN -> " - Markdown"
                    NoteType.TODO -> " - Todo.txt"
                    else -> ""
                },
                content = when (noteType) {
                    NoteType.MARKDOWN -> SampleMarkdownNote
                    NoteType.TODO -> SampleTodoNote
                    else -> ""
                },
                folderId = null,
                isPinned = true,
                isDeleted = false,
                noteType = noteType
            )
        )
        return noteId
    }

    fun prefetchNote(noteId: String) {
        if (noteId.isNotEmpty()) {
            noteRepository.prefetchNote(noteId)
        }
    }

    /**
     * Primes [NoteLaunchCache] before navigating to [org.yangdai.kori.presentation.navigation.Screen.Note].
     * Returns the note's [NoteType.ordinal] when known so the route opens with exact editor type on Frame 0.
     */
    fun primeNoteLaunch(noteId: String): Int? {
        noteRepository.getCachedNote(noteId)?.let { full ->
            NoteLaunchCache.primeFull(full)
            return full.noteType.ordinal
        }
        val summary = allNoteSummaries.value.firstOrNull { it.id == noteId }
            ?: searchResultSummaries.value.firstOrNull { it.id == noteId }
        if (summary != null) {
            val pending = noteRepository.prefetchNote(noteId)
            NoteLaunchCache.primeSummary(summary = summary, pendingLoad = pending)
            return summary.noteType.ordinal
        }
        return null
    }

    /*----*/

    private val defaultMotionStyleInt = AppMotionStyle.MINIMAL_ORIGINAL.toInt()

    private val initialStylePaneState: StylePaneState = StylePaneState(
        theme = AppTheme.fromInt(dataStoreRepository.getInt(Constants.Preferences.APP_THEME, 0)),
        color = AppColor.fromInt(dataStoreRepository.getInt(Constants.Preferences.APP_COLOR, 0)),
        paletteStyle = AppPaletteStyle.fromInt(
            dataStoreRepository.getInt(Constants.Preferences.APP_PALETTE_STYLE, 0)
        ),
        customSeedColor = dataStoreRepository.getInt(
            Constants.Preferences.CUSTOM_SEED_COLOR,
            DEFAULT_CUSTOM_SEED_COLOR
        ),
        pinColorMode = PinColorMode.fromInt(
            dataStoreRepository.getInt(Constants.Preferences.PIN_COLOR_MODE, 0)
        ),
        subFolderPillColorMode = SubFolderPillColorMode.fromInt(
            dataStoreRepository.getInt(Constants.Preferences.SUB_FOLDER_PILL_COLOR_MODE, 0)
        ),
        subFolderPillFixedColor = dataStoreRepository.getInt(
            Constants.Preferences.SUB_FOLDER_PILL_FIXED_COLOR,
            DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR
        ),
        isAppInAmoledMode = dataStoreRepository.getBoolean(Constants.Preferences.IS_APP_IN_AMOLED_MODE, false),
        fontSize = dataStoreRepository.getFloat(Constants.Preferences.FONT_SIZE, 1f).coerceIn(0.85f, 1.50f),
        fontFamily = AppFontFamily.fromInt(dataStoreRepository.getInt(Constants.Preferences.FONT_FAMILY, 0)),
        customFontPath = dataStoreRepository.getString(Constants.Preferences.CUSTOM_FONT_PATH, ""),
        customFontName = dataStoreRepository.getString(Constants.Preferences.CUSTOM_FONT_NAME, ""),
        scrollbarHapticEnabled = dataStoreRepository.getBoolean(Constants.Preferences.SCROLLBAR_HAPTIC_ENABLED, true),
        subFolderBarAnimationMode = SubFolderBarAnimationMode.fromInt(
            dataStoreRepository.getInt(Constants.Preferences.SUB_FOLDER_BAR_ANIMATION_MODE, 0)
        ),
        motionStyle = AppMotionStyle.fromInt(
            dataStoreRepository.getInt(Constants.Preferences.APP_MOTION_STYLE, defaultMotionStyleInt)
        ),
        motionSpeed = sanitizeMotionSpeed(
            dataStoreRepository.getFloat(Constants.Preferences.APP_MOTION_SPEED, DEFAULT_MOTION_SPEED)
        ),
        predictiveBackEnabled = dataStoreRepository.getBoolean(
            Constants.Preferences.PREDICTIVE_BACK_ENABLED,
            false
        )
    )

    val stylePaneState = combine(
        combine(
            dataStoreRepository.intFlow(Constants.Preferences.APP_THEME),
            dataStoreRepository.intFlow(Constants.Preferences.APP_COLOR),
            dataStoreRepository.intFlow(Constants.Preferences.APP_PALETTE_STYLE, 0),
            dataStoreRepository.intFlow(
                Constants.Preferences.CUSTOM_SEED_COLOR,
                DEFAULT_CUSTOM_SEED_COLOR
            ),
            dataStoreRepository.booleanFlow(Constants.Preferences.IS_APP_IN_AMOLED_MODE)
        ) { theme, color, paletteStyle, customSeedColor, isAppInAmoledMode ->
            StylePaneState(
                theme = AppTheme.fromInt(theme),
                color = AppColor.fromInt(color),
                paletteStyle = AppPaletteStyle.fromInt(paletteStyle),
                customSeedColor = customSeedColor,
                isAppInAmoledMode = isAppInAmoledMode
            )
        },
        combine(
            dataStoreRepository.intFlow(Constants.Preferences.PIN_COLOR_MODE, 0),
            dataStoreRepository.intFlow(Constants.Preferences.SUB_FOLDER_PILL_COLOR_MODE, 0),
            dataStoreRepository.intFlow(
                Constants.Preferences.SUB_FOLDER_PILL_FIXED_COLOR,
                DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR
            )
        ) { pinColorMode, subFolderPillColorMode, subFolderPillFixedColor ->
            AccentStylePrefs(
                pinColorMode = PinColorMode.fromInt(pinColorMode),
                subFolderPillColorMode = SubFolderPillColorMode.fromInt(subFolderPillColorMode),
                subFolderPillFixedColor = subFolderPillFixedColor
            )
        },
        combine(
            dataStoreRepository.floatFlow(Constants.Preferences.FONT_SIZE, 1f),
            dataStoreRepository.intFlow(Constants.Preferences.FONT_FAMILY, 0),
            dataStoreRepository.stringFlow(Constants.Preferences.CUSTOM_FONT_PATH),
            dataStoreRepository.stringFlow(Constants.Preferences.CUSTOM_FONT_NAME)
        ) { fontSize, fontFamily, customFontPath, customFontName ->
            FontStylePrefs(
                fontSize = fontSize.coerceIn(0.85f, 1.50f),
                fontFamily = AppFontFamily.fromInt(fontFamily),
                customFontPath = customFontPath,
                customFontName = customFontName
            )
        },
        combine(
            dataStoreRepository.booleanFlow(Constants.Preferences.SCROLLBAR_HAPTIC_ENABLED, true),
            dataStoreRepository.intFlow(Constants.Preferences.SUB_FOLDER_BAR_ANIMATION_MODE, 0),
            dataStoreRepository.intFlow(Constants.Preferences.APP_MOTION_STYLE, defaultMotionStyleInt),
            dataStoreRepository.floatFlow(Constants.Preferences.APP_MOTION_SPEED, DEFAULT_MOTION_SPEED),
            dataStoreRepository.booleanFlow(Constants.Preferences.PREDICTIVE_BACK_ENABLED, false)
        ) { scrollbarHapticEnabled, subFolderBarAnimationMode, motionStyle, motionSpeed, predictiveBackEnabled ->
            InteractionMotionPrefs(
                scrollbarHapticEnabled = scrollbarHapticEnabled,
                subFolderBarAnimationMode = SubFolderBarAnimationMode.fromInt(subFolderBarAnimationMode),
                motionStyle = AppMotionStyle.fromInt(motionStyle),
                motionSpeed = sanitizeMotionSpeed(motionSpeed),
                predictiveBackEnabled = predictiveBackEnabled
            )
        }
    ) { base, accentPrefs, fontPrefs, interaction ->
        base.copy(
            pinColorMode = accentPrefs.pinColorMode,
            subFolderPillColorMode = accentPrefs.subFolderPillColorMode,
            subFolderPillFixedColor = accentPrefs.subFolderPillFixedColor,
            fontSize = fontPrefs.fontSize,
            fontFamily = fontPrefs.fontFamily,
            customFontPath = fontPrefs.customFontPath,
            customFontName = fontPrefs.customFontName,
            scrollbarHapticEnabled = interaction.scrollbarHapticEnabled,
            subFolderBarAnimationMode = interaction.subFolderBarAnimationMode,
            motionStyle = interaction.motionStyle,
            motionSpeed = interaction.motionSpeed,
            predictiveBackEnabled = interaction.predictiveBackEnabled
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, initialStylePaneState)

    val securityPaneState = combine(
        dataStoreRepository.booleanFlow(Constants.Preferences.IS_SCREEN_PROTECTED),
        dataStoreRepository.stringFlow(Constants.Preferences.PASSWORD),
        dataStoreRepository.booleanFlow(Constants.Preferences.IS_CREATING_PASSWORD),
        dataStoreRepository.booleanFlow(Constants.Preferences.IS_BIOMETRIC_ENABLED),
        dataStoreRepository.booleanFlow(Constants.Preferences.KEEP_SCREEN_ON)
    ) { isScreenProtected, password, isCreatingPass, isBiometricEnabled, keepScreenOn ->
        SecurityPaneState(
            isScreenProtected = isScreenProtected,
            password = password,
            isCreatingPass = isCreatingPass,
            isBiometricEnabled = isBiometricEnabled,
            keepScreenOn = keepScreenOn
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), SecurityPaneState())

    val editorPaneState = combine(
        dataStoreRepository.booleanFlow(Constants.Preferences.SHOW_LINE_NUMBER),
        dataStoreRepository.booleanFlow(Constants.Preferences.IS_LINTING_ENABLED),
        dataStoreRepository.booleanFlow(Constants.Preferences.IS_DEFAULT_READING_VIEW),
        dataStoreRepository.booleanFlow(Constants.Preferences.SYNTAX_HIGHLIGHTING, true),
        dataStoreRepository.intFlow(Constants.Preferences.DEFAULT_NOTE_TYPE, NoteType.RICH_TEXT.ordinal)
    ) { showLineNumber, isLintingEnabled, isDefaultReadingView, syntaxHighlighting, defaultNoteTypeOrdinal ->
        val rawDefaultType = NoteType.entries.getOrElse(defaultNoteTypeOrdinal) { NoteType.RICH_TEXT }
        val effectiveDefaultType = if (rawDefaultType == NoteType.TODO) NoteType.RICH_TEXT else rawDefaultType
        EditorPaneState(
            isLineNumberVisible = showLineNumber,
            isLintingEnabled = isLintingEnabled,
            isDefaultReadingView = isDefaultReadingView,
            isSyntaxHighlightingEnabled = syntaxHighlighting,
            defaultNoteType = effectiveDefaultType
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, EditorPaneState())

    val templatePaneState = combine(
        dataStoreRepository.stringFlow(Constants.Preferences.DATE_FORMATTER),
        dataStoreRepository.stringFlow(Constants.Preferences.TIME_FORMATTER)
    ) { dateFormatter, timeFormatter ->
        TemplatePaneState(
            dateFormatter = dateFormatter,
            timeFormatter = timeFormatter
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), TemplatePaneState())

    val cardPaneState = combine(
        dataStoreRepository.intFlow(Constants.Preferences.CARD_SIZE),
        dataStoreRepository.booleanFlow(Constants.Preferences.CLIP_OVERFLOW_TEXT)
    ) { cardSize, clipOverflow ->
        CardPaneState(
            cardSize = CardSize.fromInt(cardSize),
            clipOverflow = clipOverflow
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), CardPaneState())

    fun getStringValue(key: String): String = dataStoreRepository.getString(key)

    fun getFloatValue(key: String): Float = dataStoreRepository.getFloat(key, 1f)

    fun <T> putPreferenceValue(key: String, value: T) {
        viewModelScope.launch {
            when (value) {
                is Int -> dataStoreRepository.putInt(key, value)
                is Float -> dataStoreRepository.putFloat(key, value)
                is Boolean -> dataStoreRepository.putBoolean(key, value)
                is String -> dataStoreRepository.putString(key, value)
                is Set<*> -> dataStoreRepository.putStringSet(
                    key, value.filterIsInstance<String>().toSet()
                )

                else -> throw IllegalArgumentException("Unsupported value type")
            }
        }
    }

    /*----*/

    private val _dataActionState = MutableStateFlow(DataActionState())
    val dataActionState = _dataActionState.asStateFlow()
    private var dataActionJob: Job? = null

    fun cancelDataAction() {
        dataActionJob?.cancel()
        _dataActionState.value = DataActionState()
    }

    fun resetDatabase() {
        dataActionJob?.cancel()
        dataActionJob = viewModelScope.launch(Dispatchers.IO) {
            _dataActionState.value = DataActionState(infinite = true, progress = 0f)
            delay(300L.milliseconds) // 等待进度弹窗出现
            runCatching {
                snapshotRepository.deleteAllSnapshots()
                noteRepository.deleteAllNotes()
                todoRepository.deleteAllTodos()
                folderRepository.deleteAllFolders()
            }.onSuccess {
                _dataActionState.update { it.copy(progress = 1f) }
                delay(1500L.milliseconds)
                _dataActionState.value = DataActionState()
            }.onFailure { throwable ->
                _dataActionState.update { it.copy(message = throwable.message ?: "Error :(") }
            }
        }
    }

    fun importFiles(files: List<PlatformFile>, folderId: String?) {
        dataActionJob?.cancel()
        dataActionJob = viewModelScope.launch(Dispatchers.IO) {
            _dataActionState.value = DataActionState(progress = 0f)
            delay(300L.milliseconds)
            runCatching {
                files.forEachIndexed { index, it ->
                    val modified = it.lastModified().toString()
                    val noteEntity = NoteEntity(
                        id = Uuid.random().toString(),
                        title = it.fileName.substringBeforeLast("."),
                        content = it.readText(),
                        createdAt = modified,
                        updatedAt = modified,
                        folderId = folderId,
                        noteType = it.suitableNoteType
                    )
                    noteRepository.insertNote(noteEntity)
                    _dataActionState.update { it.copy(progress = (index + 1) / files.size.toFloat()) }
                }
                _dataActionState.update { it.copy(progress = 1f) }
            }.onSuccess {
                delay(3000L.milliseconds)
                _dataActionState.value = DataActionState()
            }.onFailure { throwable ->
                _dataActionState.update { it.copy(message = throwable.message ?: "Error :(") }
            }
        }
    }

    private val backupJsonCodec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun setBackupIoBusy(busy: Boolean) {
        if (busy) {
            _dataActionState.value = DataActionState(infinite = true, progress = 0f)
        } else if (_dataActionState.value.progress < 1f && _dataActionState.value.message.isEmpty()) {
            _dataActionState.value = DataActionState()
        }
    }

    fun showBackupError(message: String) {
        dataActionJob?.cancel()
        _dataActionState.value = DataActionState(
            infinite = false,
            progress = 0f,
            message = message.ifBlank { "Error :(" }
        )
    }

    fun finishBackupExport(result: BackupExportResult) {
        dataActionJob?.cancel()
        dataActionJob = viewModelScope.launch {
            when {
                result.cancelled -> {
                    _dataActionState.value = DataActionState()
                }
                result.success -> {
                    _dataActionState.value = DataActionState(infinite = false, progress = 1f)
                    delay(1200L.milliseconds)
                    _dataActionState.value = DataActionState()
                }
                else -> {
                    _dataActionState.value = DataActionState(
                        infinite = false,
                        progress = 0f,
                        message = result.errorMessage?.takeIf { it.isNotBlank() } ?: "Backup failed"
                    )
                }
            }
        }
    }

    suspend fun buildBackupPackagePayload(): BackupPackagePayload = withContext(Dispatchers.IO) {
        val rawNotes = noteRepository.getAllActiveNotesRaw()
        val mediaPaths = extractBackupMediaRelativePaths(rawNotes)
        val encodedNotes = rawNotes.map {
            it.copy(
                title = Base64.encode(it.title.encodeToByteArray()),
                content = Base64.encode(it.content.encodeToByteArray())
            )
        }
        val encodedFolders = (folderRepository.getFoldersWithNoteCounts().firstOrNull() ?: emptyList())
            .map {
                it.folder.copy(name = Base64.encode(it.folder.name.encodeToByteArray()))
            }
        val encodedTodos = todoRepository.getAllTodosRaw().map {
            it.copy(
                title = Base64.encode(it.title.encodeToByteArray()),
                note = Base64.encode(it.note.encodeToByteArray()),
                subtasksJson = Base64.encode(it.subtasksJson.encodeToByteArray())
            )
        }
        val backupData = BackupData(encodedNotes, encodedFolders, encodedTodos)
        val jsonString = backupJsonCodec.encodeToString(backupData)
        BackupPackagePayload(
            json = jsonString,
            mediaRelativePaths = mediaPaths
        )
    }

    fun createBackupJson(onCreated: (String) -> Unit) {
        dataActionJob?.cancel()
        dataActionJob = viewModelScope.launch(Dispatchers.IO) {
            _dataActionState.value = DataActionState(infinite = true, progress = 0f)
            delay(300L.milliseconds)
            runCatching {
                val notes = async {
                    noteRepository.getAllActiveNotesRaw()
                        .map {
                            it.copy(
                                title = Base64.encode(it.title.encodeToByteArray()),
                                content = Base64.encode(it.content.encodeToByteArray())
                            )
                        }
                }
                val folders = async {
                    (folderRepository.getFoldersWithNoteCounts().firstOrNull() ?: emptyList())
                        .map {
                            it.folder.copy(name = Base64.encode(it.folder.name.encodeToByteArray()))
                        }
                }
                val todos = async {
                    todoRepository.getAllTodosRaw().map {
                        it.copy(
                            title = Base64.encode(it.title.encodeToByteArray()),
                            note = Base64.encode(it.note.encodeToByteArray()),
                            subtasksJson = Base64.encode(it.subtasksJson.encodeToByteArray())
                        )
                    }
                }
                val backupData = BackupData(notes.await(), folders.await(), todos.await())
                val jsonString = Json.encodeToString(backupData)
                _dataActionState.update { it.copy(progress = 1f) }
                delay(300L.milliseconds)
                withContext(Dispatchers.Main) {
                    onCreated(jsonString)
                }
            }.onSuccess {
                delay(1500L.milliseconds)
                _dataActionState.value = DataActionState()
            }.onFailure { throwable ->
                _dataActionState.update { it.copy(message = throwable.message ?: "Error :(") }
            }
        }
    }

    fun restoreFromJson(json: String) {
        dataActionJob?.cancel()
        dataActionJob = viewModelScope.launch(Dispatchers.IO) {
            _dataActionState.value = DataActionState(infinite = true, progress = 0f)
            delay(300L.milliseconds)
            runCatching {
                val backupData = backupJsonCodec.decodeFromString<BackupData>(json)
                val decodedFolders = sanitizeTwoLevelFolders(
                    backupData.folders.map {
                        it.copy(
                            name =
                                try {
                                    Base64.decode(it.name).decodeToString()
                                } catch (_: Exception) {
                                    it.name
                                }
                        )
                    }
                )
                val decodedNotes = backupData.notes.map {
                    it.copy(
                        title = Base64.decode(it.title).decodeToString(),
                        content = Base64.decode(it.content).decodeToString()
                    )
                }
                val decodedTodos = backupData.todos.map { todo ->
                    todo.copy(
                        title = runCatching { Base64.decode(todo.title).decodeToString() }.getOrElse { todo.title },
                        note = runCatching { Base64.decode(todo.note).decodeToString() }.getOrElse { todo.note },
                        subtasksJson = runCatching { Base64.decode(todo.subtasksJson).decodeToString() }.getOrElse { todo.subtasksJson }
                    )
                }
                // Invalidate sync hash baselines for restored entities so CloudSync fast-path
                // never skips a note whose restored content differs at the same updatedAt.
                val restoredKeys = buildList(decodedFolders.size + decodedNotes.size + decodedTodos.size) {
                    decodedFolders.forEach { add(SyncRecordEntity.folderKey(it.id)) }
                    decodedNotes.forEach { add(SyncRecordEntity.noteKey(it.id)) }
                    decodedTodos.forEach { add(SyncRecordEntity.todoKey(it.id)) }
                }
                cloudSyncManager.invalidateSyncBaselinesForKeys(restoredKeys)
                folderRepository.insertFolders(decodedFolders)
                noteRepository.insertNotes(decodedNotes)
                if (decodedTodos.isNotEmpty()) {
                    todoRepository.insertTodos(decodedTodos)
                }
                _dataActionState.update { it.copy(progress = 1f) }
            }.onSuccess {
                delay(1500L.milliseconds)
                _dataActionState.value = DataActionState()
            }.onFailure { throwable ->
                _dataActionState.update { it.copy(message = throwable.message ?: "Error :(") }
            }
        }
    }

    fun restoreFromOpenNoteJson(json: String) {
        dataActionJob?.cancel()
        dataActionJob = viewModelScope.launch(Dispatchers.IO) {
            _dataActionState.value = DataActionState(infinite = true, progress = 0f)
            delay(300L.milliseconds)
            runCatching {
                val decryptedJson = decryptBackupDataWithCompatibility(json)
                val backupData = Json.decodeFromString<OpenNoteBackupData>(decryptedJson)
                val longToUuidMap: Map<Long?, String> = backupData.folders.associate {
                    it.id to Uuid.random().toString()
                }
                val folders = backupData.folders.map {
                    FolderEntity(
                        id = longToUuidMap[it.id] ?: Uuid.random().toString(),
                        name = it.name,
                        colorValue = it.color?.toLong() ?: defaultFolderColor
                    )
                }
                val notes = backupData.notes.map {
                    val folderId = it.folderId?.let { id -> longToUuidMap[id] }
                    NoteEntity(
                        id = Uuid.random().toString(),
                        title = it.title,
                        content = it.content,
                        createdAt = Instant.fromEpochMilliseconds(it.timestamp).toString(),
                        isDeleted = it.isDeleted,
                        folderId = folderId,
                        noteType = NoteType.MARKDOWN
                    )
                }
                folderRepository.insertFolders(folders)
                noteRepository.insertNotes(notes)
                _dataActionState.update { it.copy(progress = 1f) }
            }.onSuccess {
                delay(1500L.milliseconds)
                _dataActionState.value = DataActionState()
            }.onFailure { throwable ->
                _dataActionState.update { it.copy(message = throwable.message ?: "Error :(") }
            }
        }
    }
}

private data class AccentStylePrefs(
    val pinColorMode: PinColorMode,
    val subFolderPillColorMode: SubFolderPillColorMode,
    val subFolderPillFixedColor: Int
)

private data class FontStylePrefs(
    val fontSize: Float,
    val fontFamily: AppFontFamily,
    val customFontPath: String,
    val customFontName: String
)

private data class InteractionMotionPrefs(
    val scrollbarHapticEnabled: Boolean,
    val subFolderBarAnimationMode: SubFolderBarAnimationMode,
    val motionStyle: AppMotionStyle,
    val motionSpeed: Float,
    val predictiveBackEnabled: Boolean
)