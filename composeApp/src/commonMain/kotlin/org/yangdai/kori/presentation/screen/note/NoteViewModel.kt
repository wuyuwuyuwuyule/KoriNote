package org.yangdai.kori.presentation.screen.note

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.yangdai.kori.data.local.dao.FolderDao
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.data.local.entity.SnapshotEntity
import org.yangdai.kori.data.sync.CloudSyncManager
import org.yangdai.kori.domain.repository.DataStoreRepository
import org.yangdai.kori.domain.repository.FolderRepository
import org.yangdai.kori.domain.repository.NoteRepository
import org.yangdai.kori.domain.repository.SnapshotRepository
import org.yangdai.kori.domain.sort.FolderSortType
import org.yangdai.kori.presentation.component.note.markdown.MarkdownDefaults
import org.yangdai.kori.presentation.component.note.richtext.htmlToPlainText
import org.yangdai.kori.presentation.component.note.richtext.isRichTextEmpty
import org.yangdai.kori.presentation.component.note.richtext.looksLikeHtml
import org.yangdai.kori.presentation.component.note.richtext.plainTextToHtml
import org.yangdai.kori.presentation.navigation.Screen
import org.yangdai.kori.presentation.navigation.UiEvent
import org.yangdai.kori.presentation.screen.settings.EditorPaneState
import org.yangdai.kori.presentation.screen.settings.TemplatePaneState
import org.yangdai.kori.presentation.util.Constants
import kotlin.time.Clock
import kotlin.uuid.Uuid

@OptIn(ExperimentalFoundationApi::class)
class NoteViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val folderRepository: FolderRepository,
    private val noteRepository: NoteRepository,
    private val snapshotRepository: SnapshotRepository,
    private val dataStoreRepository: DataStoreRepository,
    private val cloudSyncManager: CloudSyncManager,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<Screen.Note>()

    // 笔记状态
    val titleState = TextFieldState()
    val contentState = TextFieldState()

    private val _uiEventChannel = Channel<UiEvent>()
    val uiEventFlow = _uiEventChannel.receiveAsFlow()

    private val _noteEditingState = MutableStateFlow(NoteEditingState())
    val editingState = _noteEditingState.asStateFlow()
    private var oNote = NoteEntity()

    init {
        val savedId = savedStateHandle.get<String>("newId") ?: ""
        val resolvedRouteNoteType = NoteType.entries.getOrElse(route.noteType) { NoteType.RICH_TEXT }
        if (route.id.isEmpty() && savedId.isEmpty()) {
            val initialContent = if (
                resolvedRouteNoteType == NoteType.RICH_TEXT &&
                route.sharedContentText.isNotEmpty() &&
                !looksLikeHtml(route.sharedContentText)
            ) {
                plainTextToHtml(route.sharedContentText)
            } else {
                route.sharedContentText
            }
            titleState.setTextAndPlaceCursorAtEnd(route.sharedContentTitle)
            contentState.setTextAndPlaceCursorAtEnd(initialContent)
            titleState.undoState.clearHistory()
            contentState.undoState.clearHistory()
            val currentTime = Clock.System.now().toString()
            val newId = Uuid.random().toString()
            savedStateHandle["newId"] = newId
            cloudSyncManager.setActiveEditingNoteId(newId)
            _noteEditingState.value = NoteEditingState(
                id = newId,
                folderId = route.folderId,
                createdAt = currentTime,
                updatedAt = currentTime,
                noteType = resolvedRouteNoteType,
                isNewNote = true,
                isLoaded = true,
                hasHeaderMetadata = true
            )
            oNote = NoteEntity()
        } else {
            val id = route.id.ifEmpty { savedId }
            cloudSyncManager.setActiveEditingNoteId(id)
            when (val primed = NoteLaunchCache.consume(id)) {
                is PrimedNoteLaunch.Full -> {
                    val cachedNote = primed.note
                    titleState.setTextAndPlaceCursorAtEnd(cachedNote.title)
                    contentState.setTextAndPlaceCursorAtEnd(cachedNote.content)
                    titleState.undoState.clearHistory()
                    contentState.undoState.clearHistory()
                    oNote = cachedNote
                    _noteEditingState.value = NoteEditingState(
                        id = cachedNote.id,
                        createdAt = cachedNote.createdAt,
                        updatedAt = cachedNote.updatedAt,
                        isPinned = cachedNote.isPinned,
                        isDeleted = cachedNote.isDeleted,
                        folderId = cachedNote.folderId,
                        noteType = cachedNote.noteType,
                        isTemplate = cachedNote.isTemplate,
                        isNewNote = false,
                        isLoaded = true,
                        hasHeaderMetadata = true
                    )
                }

                is PrimedNoteLaunch.Summary -> {
                    val summary = primed.summary
                    titleState.setTextAndPlaceCursorAtEnd(summary.title)
                    titleState.undoState.clearHistory()
                    _noteEditingState.value = NoteEditingState(
                        id = summary.id,
                        createdAt = summary.createdAt,
                        updatedAt = summary.updatedAt,
                        isPinned = summary.isPinned,
                        isDeleted = summary.isDeleted,
                        folderId = summary.folderId,
                        noteType = summary.noteType,
                        isTemplate = summary.isTemplate,
                        isNewNote = false,
                        isLoaded = false,
                        hasHeaderMetadata = true
                    )
                    viewModelScope.launch {
                        val note = runCatching { primed.pendingLoad?.await() }.getOrNull()
                            ?: noteRepository.getNoteById(id)
                        if (note != null) {
                            if (titleState.text.toString() == summary.title && note.title != summary.title) {
                                titleState.setTextAndPlaceCursorAtEnd(note.title)
                                titleState.undoState.clearHistory()
                            }
                            contentState.setTextAndPlaceCursorAtEnd(note.content)
                            contentState.undoState.clearHistory()
                            _noteEditingState.update {
                                it.copy(
                                    id = note.id,
                                    createdAt = note.createdAt,
                                    updatedAt = note.updatedAt,
                                    isPinned = if (it.isPinned != summary.isPinned) it.isPinned else note.isPinned,
                                    isDeleted = note.isDeleted,
                                    folderId = if (it.folderId != summary.folderId) it.folderId else note.folderId,
                                    noteType = note.noteType,
                                    isTemplate = note.isTemplate,
                                    isLoaded = true,
                                    hasHeaderMetadata = true
                                )
                            }
                            oNote = note
                        } else {
                            _noteEditingState.update { it.copy(isLoaded = true, hasHeaderMetadata = true) }
                        }
                    }
                }

                null -> {
                    val memoryHit = noteRepository.getCachedNote(id)
                    if (memoryHit != null) {
                        titleState.setTextAndPlaceCursorAtEnd(memoryHit.title)
                        contentState.setTextAndPlaceCursorAtEnd(memoryHit.content)
                        titleState.undoState.clearHistory()
                        contentState.undoState.clearHistory()
                        oNote = memoryHit
                        _noteEditingState.value = NoteEditingState(
                            id = memoryHit.id,
                            createdAt = memoryHit.createdAt,
                            updatedAt = memoryHit.updatedAt,
                            isPinned = memoryHit.isPinned,
                            isDeleted = memoryHit.isDeleted,
                            folderId = memoryHit.folderId,
                            noteType = memoryHit.noteType,
                            isTemplate = memoryHit.isTemplate,
                            isNewNote = false,
                            isLoaded = true,
                            hasHeaderMetadata = true
                        )
                    } else {
                        _noteEditingState.value = NoteEditingState(
                            id = id,
                            noteType = resolvedRouteNoteType,
                            isNewNote = false,
                            isLoaded = false,
                            hasHeaderMetadata = false
                        )
                        viewModelScope.launch {
                            val note = noteRepository.getNoteById(id)
                            if (note != null) {
                                titleState.setTextAndPlaceCursorAtEnd(note.title)
                                contentState.setTextAndPlaceCursorAtEnd(note.content)
                                _noteEditingState.update {
                                    it.copy(
                                        id = note.id,
                                        createdAt = note.createdAt,
                                        updatedAt = note.updatedAt,
                                        isPinned = note.isPinned,
                                        isDeleted = note.isDeleted,
                                        folderId = note.folderId,
                                        noteType = note.noteType,
                                        isTemplate = note.isTemplate,
                                        isLoaded = true,
                                        hasHeaderMetadata = true
                                    )
                                }
                                oNote = note
                            } else {
                                _noteEditingState.update { it.copy(isLoaded = true, hasHeaderMetadata = true) }
                            }
                            titleState.undoState.clearHistory()
                            contentState.undoState.clearHistory()
                        }
                    }
                }
            }
        }
    }

    val formatterState = combine(
        dataStoreRepository.stringFlow(Constants.Preferences.DATE_FORMATTER),
        dataStoreRepository.stringFlow(Constants.Preferences.TIME_FORMATTER)
    ) { dateFormatter, timeFormatter ->
        TemplatePaneState(
            dateFormatter = dateFormatter,
            timeFormatter = timeFormatter
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), TemplatePaneState())

    val templates = noteRepository.getAllTemplates().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val snapshots = _noteEditingState
        .map { it.id }
        .distinctUntilChanged()
        .flatMapLatest { noteId ->
            snapshotRepository.getSnapshotsByNoteIdFlow(noteId)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val editorState = combine(
        dataStoreRepository.booleanFlow(Constants.Preferences.SHOW_LINE_NUMBER),
        dataStoreRepository.booleanFlow(Constants.Preferences.IS_LINTING_ENABLED),
        dataStoreRepository.booleanFlow(Constants.Preferences.IS_DEFAULT_READING_VIEW),
        dataStoreRepository.floatFlow(Constants.Preferences.EDITOR_WEIGHT, 0.5f),
        dataStoreRepository.booleanFlow(Constants.Preferences.SYNTAX_HIGHLIGHTING, true)
    ) { showLineNumber, isLintingEnabled, isDefaultReadingView, editorWeight, isSyntaxHighlightingEnabled ->
        EditorPaneState(
            isLineNumberVisible = showLineNumber,
            isLintingEnabled = isLintingEnabled,
            isDefaultReadingView = isDefaultReadingView,
            editorWeight = editorWeight,
            isSyntaxHighlightingEnabled = isSyntaxHighlightingEnabled
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        EditorPaneState(
            isDefaultReadingView = dataStoreRepository.getBoolean(
                Constants.Preferences.IS_DEFAULT_READING_VIEW,
                false
            ),
            editorWeight = dataStoreRepository.getFloat(
                Constants.Preferences.EDITOR_WEIGHT,
                0.5f
            )
        )
    )

    val richEditorToolbarConfig: StateFlow<String> = dataStoreRepository
        .stringFlow(Constants.Preferences.RICH_EDITOR_TOOLBAR_CONFIG)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = dataStoreRepository.getString(Constants.Preferences.RICH_EDITOR_TOOLBAR_CONFIG)
        )

    fun saveRichEditorToolbarConfig(configJson: String) {
        viewModelScope.launch {
            dataStoreRepository.putString(Constants.Preferences.RICH_EDITOR_TOOLBAR_CONFIG, configJson)
        }
    }

    val markdownEditorToolbarConfig: StateFlow<String> = dataStoreRepository
        .stringFlow(Constants.Preferences.MARKDOWN_EDITOR_TOOLBAR_CONFIG)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = dataStoreRepository.getString(Constants.Preferences.MARKDOWN_EDITOR_TOOLBAR_CONFIG)
        )

    fun saveMarkdownEditorToolbarConfig(configJson: String) {
        viewModelScope.launch {
            dataStoreRepository.putString(Constants.Preferences.MARKDOWN_EDITOR_TOOLBAR_CONFIG, configJson)
        }
    }

    fun changeDefaultEditorWeight(weight: Float) {
        viewModelScope.launch {
            dataStoreRepository.putFloat(Constants.Preferences.EDITOR_WEIGHT, weight)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val foldersWithNoteCounts: StateFlow<List<FolderDao.FolderWithNoteCount>> = dataStoreRepository
        .intFlow(Constants.Preferences.FOLDER_SORT_TYPE)
        .map { FolderSortType.fromValue(it) }
        .distinctUntilChanged()
        .flatMapLatest { sortType ->
            folderRepository.getFoldersWithNoteCounts(sortType)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    fun moveNoteToTrash() {
        viewModelScope.launch {
            _noteEditingState.update { it.copy(isDeleted = true) }
            if (oNote.id.isNotEmpty()) {
                noteRepository.updateNote(
                    NoteEntity(
                        id = _noteEditingState.value.id,
                        title = titleState.text.toString(),
                        content = contentState.text.toString(),
                        folderId = _noteEditingState.value.folderId,
                        createdAt = _noteEditingState.value.createdAt,
                        updatedAt = Clock.System.now().toString(),
                        isDeleted = true,
                        isTemplate = false,
                        isPinned = false,
                        noteType = _noteEditingState.value.noteType
                    )
                )
            }
            _uiEventChannel.send(UiEvent.NavigateUp)
        }
    }

    fun moveNoteToFolder(folderId: String?) {
        _noteEditingState.update {
            it.copy(folderId = folderId)
        }
    }

    fun toggleNotePin() {
        _noteEditingState.update {
            it.copy(isPinned = !it.isPinned)
        }
    }

    fun updateNoteType(noteType: NoteType) {
        val previousType = _noteEditingState.value.noteType
        if (previousType == noteType) return
        val currentContent = contentState.text.toString()
        viewModelScope.launch {
            val convertedContent = when {
                noteType == NoteType.RICH_TEXT && previousType == NoteType.MARKDOWN -> {
                    if (currentContent.isBlank()) ""
                    else MarkdownDefaults.processMarkdown(currentContent)
                }

                noteType == NoteType.RICH_TEXT && previousType != NoteType.RICH_TEXT -> {
                    if (currentContent.isBlank() || looksLikeHtml(currentContent)) currentContent
                    else plainTextToHtml(currentContent)
                }

                previousType == NoteType.RICH_TEXT && noteType != NoteType.RICH_TEXT -> {
                    htmlToPlainText(currentContent)
                }

                else -> currentContent
            }
            if (convertedContent != currentContent) {
                contentState.setTextAndPlaceCursorAtEnd(convertedContent)
            }
            _noteEditingState.update {
                it.copy(noteType = noteType)
            }
        }
    }

    fun saveNoteAsTemplate() {
        viewModelScope.launch {
            val currentTime = Clock.System.now().toString()
            val noteEntity = NoteEntity(
                id = Uuid.random().toString(),
                title = titleState.text.toString()
                    .ifBlank { "Template_${Clock.System.now().toEpochMilliseconds()}" },
                content = contentState.text.toString(),
                folderId = null,
                createdAt = currentTime,
                updatedAt = currentTime,
                isDeleted = false,
                isTemplate = true,
                isPinned = false,
                noteType = _noteEditingState.value.noteType
            )
            noteRepository.insertNote(noteEntity)
        }
    }

    private val saveScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    fun saveOrUpdateNote() {
        val currentState = _noteEditingState.value
        if (!currentState.isLoaded || currentState.isDeleted) return
        val newNote = NoteEntity(
            id = _noteEditingState.value.id,
            title = titleState.text.toString(),
            content = contentState.text.toString(),
            folderId = _noteEditingState.value.folderId,
            createdAt = _noteEditingState.value.createdAt,
            updatedAt = Clock.System.now().toString(),
            isPinned = _noteEditingState.value.isPinned,
            noteType = _noteEditingState.value.noteType
        )
        saveScope.launch {
            if (oNote.id.isEmpty()) {
                val hasContent = if (newNote.noteType == NoteType.RICH_TEXT) {
                    !isRichTextEmpty(newNote.content)
                } else {
                    newNote.content.isNotBlank()
                }
                if (newNote.title.isNotBlank() || hasContent) {
                    noteRepository.insertNote(newNote)
                    oNote = newNote
                }
            } else {
                if (oNote.title != newNote.title || oNote.content != newNote.content ||
                    oNote.folderId != newNote.folderId || oNote.noteType != newNote.noteType ||
                    oNote.isPinned != newNote.isPinned
                ) {
                    noteRepository.updateNote(newNote)
                    if (oNote.content != newNote.content)
                        snapshotRepository.saveNewSnapshotForNote(
                            noteId = oNote.id,
                            content = oNote.content
                        )
                    oNote = newNote
                }
            }
        }
    }

    fun deleteSnapshot(snapshot: SnapshotEntity) {
        viewModelScope.launch {
            snapshotRepository.deleteSnapshot(snapshot)
        }
    }

    fun clearSnapshots() {
        viewModelScope.launch {
            snapshotRepository.deleteSnapshotsByNoteId(_noteEditingState.value.id)
        }
    }

    override fun onCleared() {
        super.onCleared()
        cloudSyncManager.setActiveEditingNoteId(null)
    }
}