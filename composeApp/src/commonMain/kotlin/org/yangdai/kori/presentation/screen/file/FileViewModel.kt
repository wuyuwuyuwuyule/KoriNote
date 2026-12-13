package org.yangdai.kori.presentation.screen.file

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kfile.PlatformFile
import kfile.delete
import kfile.exists
import kfile.fileName
import kfile.lastModified
import kfile.path
import kfile.readText
import kfile.suitableNoteType
import kfile.writeText
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.domain.repository.DataStoreRepository
import org.yangdai.kori.domain.repository.NoteRepository
import org.yangdai.kori.presentation.navigation.UiEvent
import org.yangdai.kori.presentation.screen.settings.EditorPaneState
import org.yangdai.kori.presentation.screen.settings.TemplatePaneState
import org.yangdai.kori.presentation.util.Constants
import kotlin.time.Clock
import kotlin.uuid.Uuid

@OptIn(ExperimentalFoundationApi::class)
class FileViewModel(
    private val platformFile: PlatformFile,
    private val noteRepository: NoteRepository,
    private val dataStoreRepository: DataStoreRepository
) : ViewModel() {
    // 笔记状态
    val titleState = TextFieldState()
    val contentState = TextFieldState()
    private val _uiEventChannel = Channel<UiEvent>()
    val uiEventFlow = _uiEventChannel.receiveAsFlow()
    private val _fileEditingState = MutableStateFlow(FileEditingState())
    val editingState = _fileEditingState.asStateFlow()
    private val _initialContent = MutableStateFlow("")
    val needSave = combine(
        _initialContent,
        snapshotFlow { contentState.text }
    ) { initial, current -> initial != current.toString() }
        .stateIn(
            viewModelScope,
            SharingStarted.Lazily,
            false
        )

    init {
        viewModelScope.launch {
            if (!platformFile.exists()) {
                _uiEventChannel.send(UiEvent.NavigateUp)
                return@launch
            }
            val title = platformFile.fileName
            val content = platformFile.readText()
            val noteType = platformFile.suitableNoteType
            titleState.setTextAndPlaceCursorAtEnd(title)
            contentState.setTextAndPlaceCursorAtEnd(content)
            titleState.undoState.clearHistory()
            contentState.undoState.clearHistory()
            // 记录初始内容
            _initialContent.value = content
            val updatedAt = platformFile.lastModified().toString()
            _fileEditingState.update {
                it.copy(updatedAt = updatedAt, fileType = noteType)
            }
            // 保存最近访问的文件
            saveRecentFile(platformFile.path, platformFile.fileName)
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
            editorWeight = dataStoreRepository.getFloat(
                Constants.Preferences.EDITOR_WEIGHT,
                0.5f
            )
        )
    )

    fun changeDefaultEditorWeight(weight: Float) {
        viewModelScope.launch {
            dataStoreRepository.putFloat(Constants.Preferences.EDITOR_WEIGHT, weight)
        }
    }

    val markdownEditorToolbarConfig = dataStoreRepository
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

    private suspend fun saveRecentFile(path: String, fileName: String) {
        val recentFiles = dataStoreRepository.stringSetFlow(Constants.Preferences.RECENT_FILES)
            .first()
            .toMutableList()
        // 移除已存在的路径（如果有的话），确保它会被添加到最前面
        recentFiles.removeAll { it.startsWith("$path | ") }
        // 添加到列表开头，格式为 "路径 | 文件名"
        recentFiles.add(0, "$path | $fileName")
        // 只保留最近 5 条记录
        if (recentFiles.size > 5) {
            recentFiles.removeAt(recentFiles.lastIndex)
        }
        dataStoreRepository.putStringSet(Constants.Preferences.RECENT_FILES, recentFiles.toSet())
    }

    fun saveFile() {
        viewModelScope.launch {
            val content = contentState.text.toString()
            platformFile.writeText(content)
            _initialContent.value = content
        }
    }

    fun deleteFile() {
        viewModelScope.launch {
            if (platformFile.delete()) _uiEventChannel.send(UiEvent.NavigateUp)
        }
    }

    fun updateFileType(noteType: NoteType) {
        _fileEditingState.update {
            it.copy(fileType = noteType)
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
                noteType = _fileEditingState.value.fileType
            )
            noteRepository.insertNote(noteEntity)
        }
    }
}