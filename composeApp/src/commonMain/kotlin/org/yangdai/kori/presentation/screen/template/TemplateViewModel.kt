package org.yangdai.kori.presentation.screen.template

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.domain.repository.DataStoreRepository
import org.yangdai.kori.domain.repository.NoteRepository
import org.yangdai.kori.presentation.component.note.richtext.isRichTextEmpty
import org.yangdai.kori.presentation.navigation.Screen
import org.yangdai.kori.presentation.navigation.UiEvent
import org.yangdai.kori.presentation.screen.settings.EditorPaneState
import org.yangdai.kori.presentation.util.Constants
import kotlin.time.Clock
import kotlin.uuid.Uuid

@OptIn(ExperimentalFoundationApi::class)
class TemplateViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val dataStoreRepository: DataStoreRepository,
    private val noteRepository: NoteRepository
) : ViewModel() {
    private val route = savedStateHandle.toRoute<Screen.Template>()

    private val _templateEditingState = MutableStateFlow(TemplateEditingState())
    val editingState = _templateEditingState.asStateFlow()

    private val _uiEventChannel = Channel<UiEvent>()
    val uiEventFlow = _uiEventChannel.receiveAsFlow()

    // 笔记状态
    val titleState = TextFieldState()
    val contentState = TextFieldState()

    private var oNote = NoteEntity(isTemplate = true)

    init {
        viewModelScope.launch {
            val savedId = savedStateHandle.get<String>("newId") ?: ""
            if (route.id.isEmpty() && savedId.isEmpty()) {
                val currentTime = Clock.System.now().toString()
                val newId = Uuid.random().toString()
                savedStateHandle["newId"] = newId
                _templateEditingState.update {
                    it.copy(
                        id = newId,
                        createdAt = currentTime,
                        updatedAt = currentTime,
                        noteType = NoteType.entries.getOrElse(route.noteType) { NoteType.RICH_TEXT }
                    )
                }
                oNote = NoteEntity(isTemplate = true)
            } else {
                val id = route.id.ifEmpty { savedId }
                noteRepository.getNoteById(id)?.let { note ->
                    titleState.setTextAndPlaceCursorAtEnd(note.title)
                    contentState.setTextAndPlaceCursorAtEnd(note.content)
                    _templateEditingState.update {
                        it.copy(
                            id = note.id,
                            createdAt = note.createdAt,
                            updatedAt = note.updatedAt,
                            noteType = note.noteType
                        )
                    }
                    oNote = note
                }
            }
            titleState.undoState.clearHistory()
            contentState.undoState.clearHistory()
        }
    }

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

    val richEditorToolbarConfig = dataStoreRepository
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

    fun changeDefaultEditorWeight(weight: Float) {
        viewModelScope.launch {
            dataStoreRepository.putFloat(Constants.Preferences.EDITOR_WEIGHT, weight)
        }
    }

    fun updateNoteType(noteType: NoteType) {
        _templateEditingState.update {
            it.copy(noteType = noteType)
        }
    }

    fun deleteTemplate() {
        viewModelScope.launch {
            _templateEditingState.update { it.copy(isDeleted = true) }
            if (oNote.id.isNotEmpty()) {
                noteRepository.deleteNoteById(_templateEditingState.value.id)
            }
            _uiEventChannel.send(UiEvent.NavigateUp)
        }
    }

    private val saveScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    fun saveOrUpdateNote() {
        if (_templateEditingState.value.isDeleted) return
        val newNote = NoteEntity(
            id = _templateEditingState.value.id,
            title = titleState.text.toString(),
            content = contentState.text.toString(),
            createdAt = _templateEditingState.value.createdAt,
            updatedAt = Clock.System.now().toString(),
            isTemplate = true,
            noteType = _templateEditingState.value.noteType
        )
        saveScope.launch {
            if (oNote.id.isEmpty()) {
                val hasContent = if (newNote.noteType == NoteType.RICH_TEXT) {
                    !isRichTextEmpty(newNote.content)
                } else {
                    newNote.content.isNotBlank()
                }
                if (newNote.title.isNotBlank() || hasContent) {
                    val title = newNote.title
                        .ifBlank {
                            val defaultTitle =
                                "Template_${Clock.System.now().toEpochMilliseconds()}"
                            titleState.setTextAndPlaceCursorAtEnd(defaultTitle)
                            defaultTitle
                        }
                    noteRepository.insertNote(newNote.copy(title = title))
                    oNote = newNote.copy(title = title)
                }
            } else {
                if (oNote.title != newNote.title || oNote.content != newNote.content ||
                    oNote.noteType != newNote.noteType
                ) {
                    noteRepository.updateNote(newNote)
                    oNote = newNote
                }
            }
        }
    }
}