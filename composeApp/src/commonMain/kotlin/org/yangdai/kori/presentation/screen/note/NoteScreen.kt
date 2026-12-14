package org.yangdai.kori.presentation.screen.note

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.customize_toolbar
import kori.composeapp.generated.resources.delete
import kori.composeapp.generated.resources.done
import kori.composeapp.generated.resources.edit_mode
import kori.composeapp.generated.resources.export
import kori.composeapp.generated.resources.find
import kori.composeapp.generated.resources.more_options
import kori.composeapp.generated.resources.move_to_folder
import kori.composeapp.generated.resources.pin
import kori.composeapp.generated.resources.print_pdf
import kori.composeapp.generated.resources.read_mode
import kori.composeapp.generated.resources.share
import kori.composeapp.generated.resources.snapshots
import kori.composeapp.generated.resources.uncategorized
import kori.composeapp.generated.resources.unpin
import kori.composeapp.generated.resources.word_count_suffix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.yangdai.kori.OS
import org.yangdai.kori.currentPlatformInfo
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.domain.model.formatFolderPath
import org.yangdai.kori.isDesktop
import org.yangdai.kori.presentation.component.PlatformStyleTopAppBarNavigationIcon
import org.yangdai.kori.presentation.component.SingleRowTopAppBar
import org.yangdai.kori.presentation.component.TooltipIconButton
import org.yangdai.kori.presentation.component.dialog.ExportDialog
import org.yangdai.kori.presentation.component.dialog.FoldersDialog
import org.yangdai.kori.presentation.component.dialog.ShareDialog
import org.yangdai.kori.presentation.component.dialog.SnapshotsDialog
import org.yangdai.kori.presentation.component.main.card.formatNoteMetadataDateTime
import org.yangdai.kori.presentation.component.main.card.parseInstantOrNull
import org.yangdai.kori.presentation.component.note.AdaptiveActionRow
import org.yangdai.kori.presentation.component.note.AdaptiveEditor
import org.yangdai.kori.presentation.component.note.AdaptiveEditorViewer
import org.yangdai.kori.presentation.component.note.AdaptiveViewer
import org.yangdai.kori.presentation.component.note.EditorScaffold
import org.yangdai.kori.presentation.component.note.FindAndReplaceField
import org.yangdai.kori.presentation.component.note.TitleTextField
import org.yangdai.kori.presentation.component.note.drawing.DrawState
import org.yangdai.kori.presentation.component.note.drawing.DrawingViewer
import org.yangdai.kori.presentation.component.note.drawing.InkScreen
import org.yangdai.kori.presentation.component.note.drawing.rememberDrawState
import org.yangdai.kori.presentation.component.note.rememberFindAndReplaceState
import org.yangdai.kori.presentation.component.note.richtext.NoteOutlineDrawerOverlay
import org.yangdai.kori.presentation.component.note.richtext.OutlineFloatingButton
import org.yangdai.kori.presentation.component.note.richtext.RichEditorCommand
import org.yangdai.kori.presentation.component.note.markdown.MarkdownToolbarConfig
import org.yangdai.kori.presentation.component.note.richtext.RichTextEditor
import org.yangdai.kori.presentation.component.note.richtext.RichTextToolbarDock
import org.yangdai.kori.presentation.component.note.richtext.RichToolbarConfig
import org.yangdai.kori.presentation.component.note.richtext.RichToolbarCustomizerSheet
import org.yangdai.kori.presentation.component.note.richtext.htmlToPlainText
import org.yangdai.kori.presentation.component.note.richtext.rememberRichTextEditorController
import org.yangdai.kori.presentation.navigation.Screen
import org.yangdai.kori.presentation.navigation.UiEvent
import org.yangdai.kori.presentation.theme.rememberPinAccentColor
import org.yangdai.kori.presentation.util.rememberIsScreenWidthExpanded

private val NotePinYellow: Color
    @Composable get() = rememberPinAccentColor()

private const val SYNC_INITIAL_CHAR_COUNT_HTML_LIMIT = 4_000
private const val CHAR_COUNT_EDIT_DEBOUNCE_MS = 200L

private fun computeNoteCharCount(
    noteType: NoteType,
    titleText: String,
    rawContent: String
): Int {
    val plain = when (noteType) {
        NoteType.RICH_TEXT -> htmlToPlainText(rawContent)
        NoteType.Drawing -> ""
        else -> rawContent
    }
    val titleLen = titleText.count { !it.isWhitespace() }
    val bodyLen = plain.count { !it.isWhitespace() }
    return titleLen + bodyLen
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun NoteScreen(
    viewModel: NoteViewModel = koinViewModel(),
    navigateToScreen: (Screen) -> Unit,
    navigateUp: () -> Unit
) {
    val foldersWithNoteCounts by viewModel.foldersWithNoteCounts.collectAsStateWithLifecycle()
    val editingState by viewModel.editingState.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()
    val richEditorToolbarConfig by viewModel.richEditorToolbarConfig.collectAsStateWithLifecycle()
    val markdownEditorToolbarConfig by viewModel.markdownEditorToolbarConfig.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.saveOrUpdateNote()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiEventFlow.collect { event ->
            if (event is UiEvent.NavigateUp) navigateUp()
        }
    }

    var isReadView by rememberSaveable {
        mutableStateOf(editorState.isDefaultReadingView && !editingState.isNewNote)
    }
    LaunchedEffect(editorState.isDefaultReadingView, editingState.isLoaded, editingState.id, editingState.isNewNote) {
        if (editingState.isLoaded && editorState.isDefaultReadingView && editingState.id.isNotEmpty() && !editingState.isNewNote) {
            isReadView = true
        }
    }

    val uncategorizedLabel = stringResource(Res.string.uncategorized)
    val folderName = remember(editingState.folderId, foldersWithNoteCounts, uncategorizedLabel) {
        formatFolderPath(
            folderId = editingState.folderId,
            allFolders = foldersWithNoteCounts.map { it.folder },
            uncategorizedLabel = uncategorizedLabel
        )
    }

    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val isWideScreen = rememberIsScreenWidthExpanded()

    var showMoreMenu by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var isTitleFocused by remember { mutableStateOf(false) }
    var isRichEditorEditing by remember { mutableStateOf(false) }
    val findAndReplaceState = rememberFindAndReplaceState()
    var showShareDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showSnapshots by remember { mutableStateOf(false) }
    var showOutlineDrawer by remember { mutableStateOf(false) }

    val printTrigger = remember { mutableStateOf(false) }
    val focusRichEditorTrigger = remember { mutableStateOf(false) }
    val blurRichEditorTrigger = remember { mutableStateOf(false) }
    val scrollRichEditorToTopTrigger = remember { mutableStateOf(false) }
    val openRichToolbarCustomizerTrigger = remember { mutableStateOf(false) }
    val richEditorController = rememberRichTextEditorController()
    var showRichToolbarCustomizer by remember { mutableStateOf(false) }
    var localRichToolbarConfig by remember {
        mutableStateOf(RichToolbarConfig.parse(richEditorToolbarConfig))
    }
    LaunchedEffect(richEditorToolbarConfig) {
        val parsed = RichToolbarConfig.parse(richEditorToolbarConfig)
        if (parsed != localRichToolbarConfig) {
            localRichToolbarConfig = parsed
        }
    }
    var localMarkdownToolbarConfig by remember {
        mutableStateOf(MarkdownToolbarConfig.parse(markdownEditorToolbarConfig))
    }
    LaunchedEffect(markdownEditorToolbarConfig) {
        val parsed = MarkdownToolbarConfig.parse(markdownEditorToolbarConfig)
        if (parsed != localMarkdownToolbarConfig) {
            localMarkdownToolbarConfig = parsed
        }
    }
    val cachedImageBitmap = remember { mutableStateOf<ImageBitmap?>(null) }

    // Auto-focus rich editor only when opening a brand-new empty note
    var hasAutoFocusedNewNote by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(editingState.isLoaded, editingState.isNewNote, editingState.noteType) {
        if (editingState.isLoaded && editingState.isNewNote && !hasAutoFocusedNewNote && editingState.noteType == NoteType.RICH_TEXT) {
            hasAutoFocusedNewNote = true
            focusRichEditorTrigger.value = true
        }
    }

    LaunchedEffect(isReadView) {
        if (isReadView) {
            focusManager.clearFocus()
            richEditorController.closePanel()
            blurRichEditorTrigger.value = true
            isSearching = false
        } else {
            showOutlineDrawer = false
        }
    }

    LaunchedEffect(isTitleFocused) {
        if (isTitleFocused) {
            richEditorController.closePanel()
        }
    }

    var charCount by remember(editingState.id) {
        val initial = if (editingState.isLoaded) {
            Snapshot.withoutReadObservation {
                val raw = viewModel.contentState.text.toString()
                if (editingState.noteType != NoteType.RICH_TEXT || raw.length <= SYNC_INITIAL_CHAR_COUNT_HTML_LIMIT) {
                    computeNoteCharCount(
                        noteType = editingState.noteType,
                        titleText = viewModel.titleState.text.toString(),
                        rawContent = raw
                    )
                } else {
                    0
                }
            }
        } else {
            0
        }
        mutableIntStateOf(initial)
    }

    LaunchedEffect(editingState.id, editingState.noteType, editingState.isLoaded) {
        if (!editingState.isLoaded) return@LaunchedEffect
        var isFirstEmission = true
        snapshotFlow {
            viewModel.titleState.text.toString() to viewModel.contentState.text.toString()
        }
            .distinctUntilChanged()
            .collectLatest { (titleText, rawContent) ->
                if (isFirstEmission) {
                    isFirstEmission = false
                } else {
                    delay(CHAR_COUNT_EDIT_DEBOUNCE_MS)
                }
                charCount = withContext(Dispatchers.Default) {
                    computeNoteCharCount(
                        noteType = editingState.noteType,
                        titleText = titleText,
                        rawContent = rawContent
                    )
                }
            }
    }

    val formattedMetaDate = remember(editingState.updatedAt, editingState.createdAt) {
        val ts = editingState.updatedAt.ifBlank { editingState.createdAt }
        parseInstantOrNull(ts)?.let { formatNoteMetadataDateTime(it) }.orEmpty()
    }

    val isActivelyEditing = isTitleFocused || isRichEditorEditing
    val isAndroidRichText =
        currentPlatformInfo.operatingSystem == OS.ANDROID && editingState.noteType == NoteType.RICH_TEXT
    val isMarkdownNote = editingState.noteType == NoteType.MARKDOWN

    BackHandler(enabled = showOutlineDrawer) {
        showOutlineDrawer = false
    }

    BackHandler(enabled = !showOutlineDrawer && isAndroidRichText && richEditorController.activePanel != null) {
        richEditorController.closePanel()
    }

    val shouldShowRichToolbar by remember(
        isAndroidRichText,
        editingState.isLoaded,
        isReadView,
        isTitleFocused,
        richEditorController
    ) {
        derivedStateOf {
            isAndroidRichText &&
                editingState.isLoaded &&
                !isReadView &&
                !isTitleFocused &&
                (richEditorController.isEditing ||
                    richEditorController.activePanel != null ||
                    richEditorController.toolbarState.hasContextSelection)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    EditorScaffold(
        modifier = Modifier.onPreviewKeyEvent { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown && keyEvent.isCtrlPressed) {
                when (keyEvent.key) {
                    Key.F -> {
                        if (editingState.noteType != NoteType.RICH_TEXT && editingState.noteType != NoteType.Drawing) {
                            isSearching = !isSearching
                            true
                        } else false
                    }

                    else -> false
                }
            } else false
        },
        applyImePadding = !isAndroidRichText,
        overlayBottomBar = isMarkdownNote,
        topBar = {
            SingleRowTopAppBar(
                modifier = Modifier.pointerInput(editingState.noteType) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (editingState.noteType == NoteType.RICH_TEXT) {
                                scrollRichEditorToTopTrigger.value = true
                            } else {
                                coroutineScope.launch {
                                    scrollState.animateScrollTo(0)
                                }
                            }
                        }
                    )
                },
                title = {},
                navigationIcon = {
                    PlatformStyleTopAppBarNavigationIcon {
                        viewModel.saveOrUpdateNote()
                        navigateUp()
                    }
                },
                actions = {
                    // Show ✓ Done when actively editing title or rich-text body
                    if (isActivelyEditing) {
                        TooltipIconButton(
                            hint = stringResource(Res.string.done),
                            icon = Icons.Default.Check,
                            onClick = {
                                focusManager.clearFocus()
                                richEditorController.closePanel()
                                blurRichEditorTrigger.value = true
                                viewModel.saveOrUpdateNote()
                            }
                        )
                    }

                    if (editingState.noteType != NoteType.Drawing) {
                        if (!currentPlatformInfo.isDesktop()) {
                            TooltipIconButton(
                                hint = stringResource(Res.string.share),
                                icon = Icons.Outlined.Share,
                                onClick = { showShareDialog = true }
                            )
                        } else {
                            TooltipIconButton(
                                hint = stringResource(Res.string.export),
                                icon = Icons.Outlined.FileUpload,
                                onClick = { showExportDialog = true }
                            )
                        }
                    }

                    // Read / Edit mode toggle placed between Share and More (⋮)
                    TooltipIconButton(
                        hint = stringResource(
                            if (isReadView) Res.string.edit_mode else Res.string.read_mode
                        ),
                        icon = if (isReadView) Icons.Outlined.EditNote else Icons.AutoMirrored.Outlined.MenuBook,
                        onClick = { isReadView = !isReadView }
                    )

                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = stringResource(Res.string.more_options)
                            )
                        }

                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (editingState.isPinned) Res.string.unpin else Res.string.pin
                                        )
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (editingState.isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = null,
                                        tint = if (editingState.isPinned) NotePinYellow else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    haptic.performHapticFeedback(
                                        if (editingState.isPinned) HapticFeedbackType.ToggleOff
                                        else HapticFeedbackType.ToggleOn
                                    )
                                    viewModel.toggleNotePin()
                                }
                            )

                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.move_to_folder)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.FolderOpen,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showFolderDialog = true
                                }
                            )

                            if (!isReadView && editingState.noteType != NoteType.Drawing && editingState.noteType != NoteType.RICH_TEXT) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.find)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Search,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        isSearching = !isSearching
                                    }
                                )
                            }

                            if (editingState.noteType == NoteType.RICH_TEXT && !isReadView) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.customize_toolbar)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Tune,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        if (isAndroidRichText) {
                                            richEditorController.closePanel()
                                            showRichToolbarCustomizer = true
                                        } else {
                                            openRichToolbarCustomizerTrigger.value = true
                                        }
                                    }
                                )
                            }

                            if (editingState.noteType != NoteType.Drawing) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.export)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.FileUpload,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        showExportDialog = true
                                    }
                                )
                            }

                            if (editingState.noteType == NoteType.RICH_TEXT || editingState.noteType == NoteType.MARKDOWN) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.print_pdf)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Print,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        if (editingState.noteType == NoteType.MARKDOWN && !isReadView) {
                                            isReadView = true
                                        }
                                        printTrigger.value = true
                                    }
                                )
                            }

                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.snapshots)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.History,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showSnapshots = true
                                }
                            )

                            HorizontalDivider()

                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(Res.string.delete),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.moveNoteToTrash()
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (isAndroidRichText) {
                RichTextToolbarDock(
                    visible = shouldShowRichToolbar,
                    readOnly = isReadView,
                    config = localRichToolbarConfig,
                    controller = richEditorController,
                    onOpenCustomizer = { showRichToolbarCustomizer = true }
                )
            } else if (editingState.isLoaded && editingState.noteType != NoteType.RICH_TEXT) {
                AdaptiveActionRow(
                    visible = !isReadView && !isSearching && !isTitleFocused,
                    noteType = editingState.noteType,
                    noteId = editingState.id,
                    scrollState = scrollState,
                    contentState = viewModel.contentState,
                    isTemplate = false,
                    markdownToolbarConfig = localMarkdownToolbarConfig,
                    onMarkdownToolbarConfigChanged = { next ->
                        localMarkdownToolbarConfig = next
                        viewModel.saveMarkdownEditorToolbarConfig(next.toJson())
                    }
                )
            }
        }
    ) {
        if (!editingState.isLoaded && !editingState.hasHeaderMetadata) {
            Box(Modifier.fillMaxSize())
        } else {
            if (isSearching) {
                FindAndReplaceField(findAndReplaceState)
            } else {
                // Xiaomi-style minimalist header: Borderless bold large title + light-gray metadata row with folder tag
                val titleEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                AnimatedVisibility(
                    visible = !isReadView || viewModel.titleState.text.isNotEmpty(),
                    enter = expandVertically(
                        animationSpec = tween(durationMillis = 220, easing = titleEasing)
                    ) + fadeIn(animationSpec = tween(durationMillis = 180, easing = titleEasing)),
                    exit = shrinkVertically(
                        animationSpec = tween(durationMillis = 200, easing = titleEasing)
                    ) + fadeOut(animationSpec = tween(durationMillis = 140))
                ) {
                    TitleTextField(
                        state = viewModel.titleState,
                        readOnly = isReadView,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .padding(top = 2.dp, bottom = 4.dp),
                        onFocusStateChanged = { isTitleFocused = it },
                        onDone = {
                            focusManager.clearFocus()
                            if (editingState.noteType == NoteType.RICH_TEXT && !isReadView) {
                                focusRichEditorTrigger.value = true
                            }
                        }
                    )
                }

                // Metadata row: `2026年12月4日 13:53 | 604字` + compact clickable folder tag
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
                    if (editingState.isPinned) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = NotePinYellow,
                            modifier = Modifier
                                .padding(end = 5.dp)
                                .size(12.dp)
                                .rotate(42f)
                        )
                    }

                    val wordCountText = stringResource(Res.string.word_count_suffix, charCount)
                    val metaText = when {
                        !editingState.isLoaded -> formattedMetaDate
                        formattedMetaDate.isNotEmpty() -> "$formattedMetaDate  |  $wordCountText"
                        else -> wordCountText
                    }
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = metaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.width(10.dp))

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .widthIn(max = 140.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showFolderDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = folderName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            when (editingState.noteType) {
                NoteType.Drawing -> {
                    DrawingViewer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .verticalScroll(scrollState)
                            .clickable { isReadView = !isReadView },
                        imageBitmap = cachedImageBitmap.value,
                        uuid = editingState.id
                    )
                }

                NoteType.RICH_TEXT -> {
                    RichTextEditor(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .then(if (isAndroidRichText) Modifier else Modifier.navigationBarsPadding()),
                        noteId = editingState.id,
                        textFieldState = viewModel.contentState,
                        readOnly = isReadView,
                        isLoaded = editingState.isLoaded,
                        toolbarConfigJson = richEditorToolbarConfig,
                        onToolbarConfigChanged = { viewModel.saveRichEditorToolbarConfig(it) },
                        controller = richEditorController,
                        printTrigger = printTrigger,
                        focusTrigger = focusRichEditorTrigger,
                        blurTrigger = blurRichEditorTrigger,
                        scrollToTopTrigger = scrollRichEditorToTopTrigger,
                        openCustomizerTrigger = openRichToolbarCustomizerTrigger,
                        onEditingStateChanged = { isRichEditorEditing = it }
                    )
                }

                else -> {
                    if (!editingState.isLoaded) {
                        Box(Modifier.fillMaxWidth().weight(1f))
                    } else {
                    var firstVisibleCharPosition by remember { mutableIntStateOf(0) }
                    AdaptiveEditorViewer(
                        showDualPane = isWideScreen,
                        isReadView = isReadView,
                        defaultEditorWeight = editorState.editorWeight,
                        onEditorWeightChanged = { viewModel.changeDefaultEditorWeight(it) },
                        editor = { modifier ->
                            AdaptiveEditor(
                                modifier = if (isMarkdownNote) {
                                    modifier.navigationBarsPadding().padding(bottom = 52.dp)
                                } else {
                                    modifier
                                },
                                noteType = editingState.noteType,
                                textFieldState = viewModel.contentState,
                                scrollState = scrollState,
                                readOnly = isReadView,
                                isLineNumberVisible = editorState.isLineNumberVisible,
                                isLintingEnabled = editorState.isLintingEnabled,
                                isSyntaxHighlightingEnabled = editorState.isSyntaxHighlightingEnabled,
                                headerRange = null,
                                findAndReplaceState = findAndReplaceState,
                                onScroll = { firstVisibleCharPosition = it }
                            )
                        },
                        viewer = if (editingState.noteType == NoteType.MARKDOWN || editingState.noteType == NoteType.TODO) { modifier ->
                            AdaptiveViewer(
                                modifier = modifier,
                                noteType = editingState.noteType,
                                textFieldState = viewModel.contentState,
                                isSheetVisible = showFolderDialog || showMoreMenu,
                                printTrigger = printTrigger,
                                firstVisibleCharPosition = firstVisibleCharPosition,
                                isActive = isWideScreen || isReadView
                            )
                        } else null
                    )
                    }
                }
            }
        }
    }

    OutlineFloatingButton(
        visible = isAndroidRichText &&
            editingState.isLoaded &&
            isReadView &&
            richEditorController.outlineHeadings.isNotEmpty() &&
            !showOutlineDrawer,
        onClick = { showOutlineDrawer = true },
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(end = 18.dp, bottom = 22.dp)
    )

    NoteOutlineDrawerOverlay(
        visible = showOutlineDrawer &&
            isAndroidRichText &&
            isReadView &&
            richEditorController.outlineHeadings.isNotEmpty(),
        headings = richEditorController.outlineHeadings,
        activeHeadingIndex = richEditorController.scrollMetrics.activeHeadingIndex,
        onSelectHeading = { item ->
            richEditorController.dispatch(RichEditorCommand.ScrollToHeading(item.index))
            showOutlineDrawer = false
        },
        onDismiss = { showOutlineDrawer = false }
    )
    }

    AnimatedVisibility(
        visible = editingState.isLoaded && editingState.noteType == NoteType.Drawing && !isReadView,
        enter = scaleIn(initialScale = 0.95f) + slideInVertically { it / 20 } + fadeIn(),
        exit = scaleOut(targetScale = 0.95f) + slideOutVertically { it / 20 } + fadeOut()
    ) {
        val drawState = rememberDrawState(viewModel.contentState.text.toString())
        InkScreen(drawState, editingState.id, cachedImageBitmap) {
            viewModel.contentState.setTextAndPlaceCursorAtEnd(DrawState.serializeDrawState(drawState))
            isReadView = true
        }
    }

    if (showFolderDialog) {
        FoldersDialog(
            oFolderId = editingState.folderId,
            foldersWithNoteCounts = foldersWithNoteCounts,
            onDismissRequest = { showFolderDialog = false },
            onSelect = { folderId ->
                showFolderDialog = false
                viewModel.moveNoteToFolder(folderId)
            }
        )
    }

    if (showShareDialog) {
        ShareDialog(
            noteEntity = NoteEntity(
                title = viewModel.titleState.text.toString(),
                content = viewModel.contentState.text.toString(),
                noteType = editingState.noteType,
                createdAt = editingState.createdAt,
                updatedAt = editingState.updatedAt
            ),
            onDismissRequest = { showShareDialog = false }
        )
    }

    if (showExportDialog) {
        ExportDialog(
            noteEntity = NoteEntity(
                title = viewModel.titleState.text.toString(),
                content = viewModel.contentState.text.toString(),
                noteType = editingState.noteType,
                createdAt = editingState.createdAt,
                updatedAt = editingState.updatedAt
            ),
            onDismissRequest = { showExportDialog = false }
        )
    }

    if (showRichToolbarCustomizer) {
        RichToolbarCustomizerSheet(
            config = localRichToolbarConfig,
            onConfigChanged = { next ->
                localRichToolbarConfig = next
                viewModel.saveRichEditorToolbarConfig(next.toJson())
            },
            onDismissRequest = { showRichToolbarCustomizer = false }
        )
    }

    if (showSnapshots) {
        SnapshotsDialog(
            snapshots = snapshots,
            currentContent = viewModel.contentState.text.toString(),
            onDismissRequest = { showSnapshots = false },
            onRestoreSnapshot = { snapshot ->
                viewModel.contentState.setTextAndPlaceCursorAtEnd(snapshot.content)
                showSnapshots = false
            },
            onDeleteSnapshot = { snapshot -> viewModel.deleteSnapshot(snapshot) },
            onClearSnapshots = { viewModel.clearSnapshots() }
        )
    }
}
