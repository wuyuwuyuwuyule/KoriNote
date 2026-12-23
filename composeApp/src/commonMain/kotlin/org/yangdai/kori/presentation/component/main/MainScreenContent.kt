package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.delete
import kori.composeapp.generated.resources.delete_all
import kori.composeapp.generated.resources.duplicate
import kori.composeapp.generated.resources.duplicate_24px
import kori.composeapp.generated.resources.filter_by_date
import kori.composeapp.generated.resources.move
import kori.composeapp.generated.resources.pin
import kori.composeapp.generated.resources.recently_deleted
import kori.composeapp.generated.resources.restore
import kori.composeapp.generated.resources.restore_all
import kori.composeapp.generated.resources.search
import kori.composeapp.generated.resources.search_history
import kori.composeapp.generated.resources.snackbar_deleted_all
import kori.composeapp.generated.resources.snackbar_deleted_forever
import kori.composeapp.generated.resources.snackbar_moved_to_trash
import kori.composeapp.generated.resources.snackbar_pinned
import kori.composeapp.generated.resources.snackbar_restored
import kori.composeapp.generated.resources.snackbar_restored_all
import kori.composeapp.generated.resources.snackbar_unpinned
import kori.composeapp.generated.resources.sort_by
import kori.composeapp.generated.resources.todo_added_snackbar
import kori.composeapp.generated.resources.todo_all_done
import kori.composeapp.generated.resources.todo_clear_completed
import kori.composeapp.generated.resources.todo_cleared_completed_snackbar
import kori.composeapp.generated.resources.todo_deleted_snackbar
import kori.composeapp.generated.resources.todo_list_title
import kori.composeapp.generated.resources.todo_remaining_count
import kori.composeapp.generated.resources.todo_undo_action
import kori.composeapp.generated.resources.todo_view_action
import kori.composeapp.generated.resources.total
import kori.composeapp.generated.resources.unpin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.TodoEntity
import org.yangdai.kori.domain.model.FolderTreeNode
import org.yangdai.kori.domain.model.SubFolderSelection
import org.yangdai.kori.domain.sort.NoteSortType
import org.yangdai.kori.presentation.screen.settings.SubFolderBarAnimationMode
import org.yangdai.kori.presentation.component.LocalTopAppBarPadding
import org.yangdai.kori.presentation.component.PlatformStyleTopAppBarTitle
import org.yangdai.kori.presentation.component.SingleRowTopAppBar
import org.yangdai.kori.presentation.component.TooltipIconButton
import org.yangdai.kori.presentation.component.dialog.ActiveDateFilterBar
import org.yangdai.kori.presentation.component.dialog.DateFilterBottomSheet
import org.yangdai.kori.presentation.component.dialog.FoldersDialog
import org.yangdai.kori.presentation.component.dialog.NoteSortOptionBottomSheet
import org.yangdai.kori.presentation.component.main.card.NoteCardUiModel
import org.yangdai.kori.presentation.component.main.card.NoteItemProperties
import org.yangdai.kori.presentation.component.main.todo.TodoDetailSheet
import org.yangdai.kori.presentation.component.main.todo.TodoPage
import org.yangdai.kori.presentation.component.main.todo.TodoQuickAddSheet
import org.yangdai.kori.presentation.navigation.Screen
import org.yangdai.kori.presentation.screen.main.MainViewModel
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.rememberPinAccentColor
import org.yangdai.kori.presentation.theme.scaledMotionDuration
import org.yangdai.kori.presentation.theme.scaledSpringStiffness
import org.yangdai.kori.presentation.util.rememberIsScreenWidthExpanded

private enum class MainSection {
    NOTES,
    TODO,
    TRASH
}

private enum class SearchBarLeadingMode {
    MENU,
    SEARCH,
    BACK
}

private data class MainTopBarKey(
    val isSelectionMode: Boolean,
    val section: MainSection
)

private data class FolderTapTransition(
    val outgoingTab: DrawerItem,
    val direction: Int
)

private class LastNotesDrawerItemHolder(var item: DrawerItem = DrawerItem.AllNotes)

private val NoOpSelectSubFolder: (String, SubFolderSelection) -> Unit = { _, _ -> }
private val NoOpOpenNote: (String) -> Unit = {}

data class Digit(val digitChar: Char, val fullNumber: Int, val place: Int) {
    override fun equals(other: Any?): Boolean {
        return when (other) {
            is Digit -> digitChar == other.digitChar
            else -> super.equals(other)
        }
    }

    override fun hashCode(): Int {
        var result = digitChar.hashCode()
        result = 31 * result + fullNumber
        result = 31 * result + place
        return result
    }
}

operator fun Digit.compareTo(other: Digit): Int {
    return fullNumber.compareTo(other.fullNumber)
}

private class DrawerPullNestedScrollConnection(
    private val pagerState: PagerState,
    private val drawerState: InteractiveDrawerState,
    private val scope: CoroutineScope,
    private val velocityThresholdPx: Float,
    private val isRtl: Boolean,
    private val isWideScreenProvider: () -> Boolean,
    private val isSelectionModeProvider: () -> Boolean
) : NestedScrollConnection {
    private var gestureLockedToDrawer = false
    private var gestureLockedToPager = false

    fun resetLocks() {
        gestureLockedToDrawer = false
        gestureLockedToPager = false
    }

    private fun isAtStartOfAllPage(): Boolean =
        !isWideScreenProvider() &&
            !isSelectionModeProvider() &&
            pagerState.currentPage == 0 &&
            pagerState.currentPageOffsetFraction <= 0.001f

    override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource
    ): Offset {
        if (source != NestedScrollSource.UserInput) {
            return Offset.Zero
        }

        val directionalX = if (isRtl) -available.x else available.x
        if (directionalX == 0f) {
            return Offset.Zero
        }

        if (gestureLockedToDrawer && !drawerState.isNestedScrollDragging) {
            gestureLockedToDrawer = false
        }

        // Once this gesture engaged the drawer, lock ALL horizontal deltas (right & left)
        // to the drawer until pointer up so dragging back left never leaks to HorizontalPager.
        if (gestureLockedToDrawer) {
            drawerState.dispatchRawDelta(directionalX)
            return Offset(available.x, 0f)
        }

        // If drawer is not fully closed, prevent HorizontalPager from moving underneath
        if (!drawerState.isFullyClosed) {
            gestureLockedToDrawer = true
            drawerState.beginNestedDrag()
            drawerState.dispatchRawDelta(directionalX)
            return Offset(available.x, 0f)
        }

        // Keep gestures that started as folder swipes strictly on HorizontalPager
        if (gestureLockedToPager) {
            return Offset.Zero
        }

        if (isAtStartOfAllPage()) {
            if (directionalX > 0f && abs(available.x) >= abs(available.y)) {
                gestureLockedToDrawer = true
                drawerState.beginNestedDrag()
                drawerState.dispatchRawDelta(directionalX)
                return Offset(available.x, 0f)
            } else if (directionalX < 0f && abs(available.x) >= abs(available.y)) {
                gestureLockedToPager = true
                return Offset.Zero
            }
        } else if (abs(available.x) >= abs(available.y)) {
            gestureLockedToPager = true
        }

        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val wasLockedToDrawer = gestureLockedToDrawer
        resetLocks()
        if (wasLockedToDrawer || drawerState.isNestedScrollDragging) {
            val directionalVelocity = if (isRtl) -available.x else available.x
            drawerState.finishNestedDrag(
                scope = scope,
                velocityPx = directionalVelocity,
                velocityThresholdPx = velocityThresholdPx
            )
            return available
        }
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        resetLocks()
        return Velocity.Zero
    }
}

@OptIn(
    ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun MainScreenContent(
    viewModel: MainViewModel,
    currentDrawerItem: DrawerItem,
    drawerState: InteractiveDrawerState,
    onSelectDrawerItem: (DrawerItem) -> Unit,
    navigateToScreen: (Screen) -> Unit,
    navigationIcon: @Composable () -> Unit
) {
    var showSortSheet by remember { mutableStateOf(false) }
    var showDateFilterSheet by remember { mutableStateOf(false) }
    var showFoldersDialog by remember { mutableStateOf(false) }
    val selectionState = remember { NoteSelectionState() }
    val isSelectionMode = selectionState.isSelectionMode
    val searchKeyword by viewModel.searchKeyword.collectAsStateWithLifecycle()
    val dateFilter by viewModel.dateFilter.collectAsStateWithLifecycle()
    BackHandler(enabled = isSelectionMode) { selectionState.clear() }

    val isWideScreen = rememberIsScreenWidthExpanded()
    val textFieldState = rememberTextFieldState(initialText = viewModel.searchKeyword.value)
    val searchBarState = rememberSearchBarState()
    val scope = rememberCoroutineScope()
    val hostState = remember { SnackbarHostState() }

    val isSearchBarExpandedOrExpanding = searchBarState.currentValue == SearchBarValue.Expanded ||
        searchBarState.targetValue == SearchBarValue.Expanded
    val isFilterActive = searchKeyword.isNotBlank() || dateFilter != null

    // Keep textFieldState aligned with committed searchKeyword whenever the bar is collapsed
    LaunchedEffect(searchKeyword, isSearchBarExpandedOrExpanding) {
        if (!isSearchBarExpandedOrExpanding && textFieldState.text.toString() != searchKeyword) {
            if (searchKeyword.isEmpty()) {
                textFieldState.clearText()
            } else {
                textFieldState.setTextAndPlaceCursorAtEnd(searchKeyword)
            }
        }
    }

    BackHandler(
        enabled = !isSelectionMode && isFilterActive && !isSearchBarExpandedOrExpanding
    ) {
        if (textFieldState.text.isNotEmpty()) {
            textFieldState.clearText()
        }
        viewModel.clearSearchAndDateFilter()
    }

    val cardPaneState by viewModel.cardPaneState.collectAsStateWithLifecycle()
    val editorPaneState by viewModel.editorPaneState.collectAsStateWithLifecycle()
    val stylePaneState by viewModel.stylePaneState.collectAsStateWithLifecycle()
    val selectedSubFolderByParent by viewModel.selectedSubFolderByParent.collectAsStateWithLifecycle()
    val allTodos by viewModel.allTodos.collectAsStateWithLifecycle()
    val topBarPadding = LocalTopAppBarPadding.current

    var showQuickAddTodo by remember { mutableStateOf(false) }
    var editingTodo by remember { mutableStateOf<TodoEntity?>(null) }
    var isDraggingTodo by remember { mutableStateOf(false) }

    val isNotesSection = currentDrawerItem !is DrawerItem.Trash && currentDrawerItem !is DrawerItem.Todo
    val currentMainSection = when (currentDrawerItem) {
        is DrawerItem.Todo -> MainSection.TODO
        is DrawerItem.Trash -> MainSection.TRASH
        else -> MainSection.NOTES
    }
    val lastNotesItemHolder = remember {
        LastNotesDrawerItemHolder(
            if (isNotesSection) currentDrawerItem else DrawerItem.AllNotes
        )
    }
    if (isNotesSection) {
        lastNotesItemHolder.item = currentDrawerItem
    }
    val notesDrawerItemForPager = if (isNotesSection) currentDrawerItem else lastNotesItemHolder.item
    val folderFilterListState = rememberLazyListState()
    val appConfig = LocalAppConfig.current
    val motionStyle = appConfig.motionStyle
    val motionSpeed = appConfig.motionSpeed

    val openNoteById: (String) -> Unit = remember(viewModel, navigateToScreen) {
        { noteId ->
            val noteTypeOrdinal = viewModel.primeNoteLaunch(noteId)
            if (noteTypeOrdinal != null) {
                navigateToScreen(Screen.Note(id = noteId, noteType = noteTypeOrdinal))
            } else {
                navigateToScreen(Screen.Note(id = noteId))
            }
        }
    }
    val prefetchNoteById: (String) -> Unit = remember(viewModel) {
        { noteId -> viewModel.prefetchNote(noteId) }
    }
    val onSelectSubFolder: (String, SubFolderSelection) -> Unit = remember(viewModel) {
        { parentId, selection ->
            viewModel.selectSubFolder(parentId, selection)
        }
    }

    BackHandler(
        enabled = !isSelectionMode &&
            ((currentDrawerItem is DrawerItem.Todo && !showQuickAddTodo && editingTodo == null) ||
                (currentDrawerItem is DrawerItem.Trash && !showSortSheet))
    ) {
        viewModel.returnToNotesSection()
    }

    val todoDeletedMsg = stringResource(Res.string.todo_deleted_snackbar)
    val todoUndoLabel = stringResource(Res.string.todo_undo_action)
    val todoAddedMsg = stringResource(Res.string.todo_added_snackbar)
    val todoViewLabel = stringResource(Res.string.todo_view_action)

    fun deleteSingleTodoWithUndo(todo: TodoEntity) {
        viewModel.deleteTodo(todo)
        scope.launch {
            hostState.currentSnackbarData?.dismiss()
            val result = hostState.showSnackbar(
                message = todoDeletedMsg,
                actionLabel = todoUndoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreDeletedTodos(listOf(todo))
            }
        }
    }

    fun clearCompletedTodosWithUndo(completedItems: List<TodoEntity>, clearedMessage: String) {
        if (completedItems.isEmpty()) return
        viewModel.deleteTodos(completedItems)
        scope.launch {
            hostState.currentSnackbarData?.dismiss()
            val result = hostState.showSnackbar(
                message = clearedMessage,
                actionLabel = todoUndoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreDeletedTodos(completedItems)
            }
        }
    }

    val inputField = @Composable {
        SearchBarInputField(
            searchBarState = searchBarState,
            textFieldState = textFieldState,
            onSearch = {
                scope.launch { searchBarState.animateToCollapsed() }
                viewModel.searchNotes(textFieldState.text.toString())
            },
            placeholder = { Text(stringResource(Res.string.search)) },
            leadingIcon = {
                val leadingMode = when {
                    isSearchBarExpandedOrExpanding -> SearchBarLeadingMode.SEARCH
                    isFilterActive -> SearchBarLeadingMode.BACK
                    isWideScreen -> SearchBarLeadingMode.SEARCH
                    else -> SearchBarLeadingMode.MENU
                }
                Crossfade(targetState = leadingMode, label = "searchBarLeadingIcon") { mode ->
                    when (mode) {
                        SearchBarLeadingMode.SEARCH -> {
                            IconButton(
                                colors = IconButtonDefaults.iconButtonVibrantColors(),
                                onClick = {
                                    scope.launch { searchBarState.animateToCollapsed() }
                                    viewModel.searchNotes(textFieldState.text.toString())
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null
                                )
                            }
                        }

                        SearchBarLeadingMode.BACK -> {
                            IconButton(
                                colors = IconButtonDefaults.iconButtonVibrantColors(),
                                onClick = {
                                    if (textFieldState.text.isNotEmpty()) {
                                        textFieldState.clearText()
                                    }
                                    viewModel.clearSearchAndDateFilter()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null
                                )
                            }
                        }

                        SearchBarLeadingMode.MENU -> navigationIcon()
                    }
                }
            },
            trailingIcon = {
                Crossfade(targetState = isSearchBarExpandedOrExpanding, label = "searchBarTrailingIcon") { showClearIcon ->
                    if (showClearIcon)
                        IconButton(
                            onClick = {
                                if (textFieldState.text.isNotEmpty()) {
                                    textFieldState.clearText()
                                    viewModel.searchNotes("")
                                } else {
                                    scope.launch { searchBarState.animateToCollapsed() }
                                    viewModel.searchNotes("")
                                }
                            }
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                        }
                    else
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val hasDateFilter = dateFilter != null
                            TooltipIconButton(
                                hint = stringResource(Res.string.filter_by_date),
                                icon = Icons.Outlined.DateRange,
                                colors = if (hasDateFilter) {
                                    IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                } else {
                                    IconButtonDefaults.iconButtonColors()
                                },
                                onClick = { showDateFilterSheet = true }
                            )
                            TooltipIconButton(
                                hint = stringResource(Res.string.sort_by),
                                icon = Icons.Default.SortByAlpha,
                                onClick = { showSortSheet = true }
                            )
                        }
                }
            }
        )
    }

    LaunchedEffect(currentDrawerItem) {
        selectionState.clear()
        isDraggingTodo = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            AnimatedContent(
                targetState = MainTopBarKey(
                    isSelectionMode = isSelectionMode,
                    section = currentMainSection
                ),
                transitionSpec = {
                    val easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                    if (initialState.isSelectionMode != targetState.isSelectionMode) {
                        (fadeIn(animationSpec = tween(durationMillis = scaledMotionDuration(180, motionSpeed))) togetherWith
                            fadeOut(animationSpec = tween(durationMillis = scaledMotionDuration(140, motionSpeed))))
                            .using(SizeTransform(clip = false))
                    } else {
                        val dur = scaledMotionDuration(motionStyle.transitionDurationMillis.coerceIn(220, 320), motionSpeed)
                        val returningToNotes =
                            initialState.section != MainSection.NOTES && targetState.section == MainSection.NOTES
                        val enteringSubSection =
                            initialState.section == MainSection.NOTES && targetState.section != MainSection.NOTES
                        val enterFadeDur = (dur * 0.85f).fastRoundToInt()
                        val exitSlideDur = (dur * 0.85f).fastRoundToInt()
                        val exitFadeDur = (dur * 0.65f).fastRoundToInt()
                        when {
                            returningToNotes -> {
                                (slideInHorizontally(
                                    animationSpec = tween(durationMillis = dur, easing = easing),
                                    initialOffsetX = { -(it * 0.08f).fastRoundToInt() }
                                ) + fadeIn(
                                    animationSpec = tween(durationMillis = enterFadeDur, easing = easing)
                                )) togetherWith (slideOutHorizontally(
                                    animationSpec = tween(durationMillis = exitSlideDur, easing = easing),
                                    targetOffsetX = { (it * 0.14f).fastRoundToInt() }
                                ) + fadeOut(
                                    animationSpec = tween(durationMillis = exitFadeDur)
                                ))
                            }

                            enteringSubSection -> {
                                (slideInHorizontally(
                                    animationSpec = tween(durationMillis = dur, easing = easing),
                                    initialOffsetX = { (it * 0.14f).fastRoundToInt() }
                                ) + fadeIn(
                                    animationSpec = tween(durationMillis = enterFadeDur, easing = easing)
                                )) togetherWith (slideOutHorizontally(
                                    animationSpec = tween(durationMillis = exitSlideDur, easing = easing),
                                    targetOffsetX = { -(it * 0.08f).fastRoundToInt() }
                                ) + fadeOut(
                                    animationSpec = tween(durationMillis = exitFadeDur)
                                ))
                            }

                            else -> {
                                val dir = if (targetState.section.ordinal >= initialState.section.ordinal) 1 else -1
                                (slideInHorizontally(
                                    animationSpec = tween(durationMillis = dur, easing = easing),
                                    initialOffsetX = { dir * (it * 0.10f).fastRoundToInt() }
                                ) + fadeIn(
                                    animationSpec = tween(durationMillis = enterFadeDur, easing = easing)
                                )) togetherWith (slideOutHorizontally(
                                    animationSpec = tween(durationMillis = exitSlideDur, easing = easing),
                                    targetOffsetX = { -dir * (it * 0.10f).fastRoundToInt() }
                                ) + fadeOut(
                                    animationSpec = tween(durationMillis = exitFadeDur)
                                ))
                            }
                        }.using(SizeTransform(clip = false))
                    }
                },
                label = "mainTopBarTransition"
            ) { topBarKey ->
                val isSelecting = topBarKey.isSelectionMode
                val barSection = topBarKey.section
                val barIsNotesSection = barSection == MainSection.NOTES
                val barIsTrashSection = barSection == MainSection.TRASH
                if (isSelecting) {
                    SingleRowTopAppBar(
                        modifier = if (barIsNotesSection) Modifier.padding(vertical = 8.dp) else Modifier,
                        title = {
                            Row(
                                modifier = Modifier.animateContentSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val selectedCount = selectionState.selectedCount
                                selectedCount.toString()
                                    .mapIndexed { index, c -> Digit(c, selectedCount, index) }
                                    .forEach { digit ->
                                        AnimatedContent(
                                            targetState = digit,
                                            transitionSpec = {
                                                if (targetState > initialState) {
                                                    slideInVertically { -it } + fadeIn() togetherWith slideOutVertically { it } + fadeOut()
                                                } else {
                                                    slideInVertically { it } + fadeIn() togetherWith slideOutVertically { -it } + fadeOut()
                                                }
                                            }
                                        ) { d ->
                                            Text(
                                                "${d.digitChar}",
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                            }
                        },
                        navigationIcon = {
                            IconButton(
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ),
                                onClick = { selectionState.clear() }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close")
                            }
                        },
                        actions = {
                            val selectedCount = selectionState.selectedCount
                            if (barIsNotesSection) {
                                val pinnedNoteIds by viewModel.pinnedNoteIds.collectAsStateWithLifecycle()
                                val allSelectedPinned by remember(pinnedNoteIds, selectionState) {
                                    derivedStateOf {
                                        selectionState.allIn(pinnedNoteIds)
                                    }
                                }
                                val pinnedStr =
                                    pluralStringResource(
                                        Res.plurals.snackbar_pinned,
                                        selectedCount,
                                        selectedCount
                                    )
                                val unpinnedStr =
                                    pluralStringResource(
                                        Res.plurals.snackbar_unpinned,
                                        selectedCount,
                                        selectedCount
                                    )
                                val pinAccentColor = rememberPinAccentColor()
                                TooltipIconButton(
                                    hint = stringResource(if (allSelectedPinned) Res.string.unpin else Res.string.pin),
                                    icon = if (allSelectedPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                    colors = IconButtonDefaults.iconButtonColors(
                                        contentColor = if (allSelectedPinned) pinAccentColor else LocalContentColor.current
                                    ),
                                    onClick = {
                                        val targetPinned = !allSelectedPinned
                                        val idsToUpdate = selectionState.snapshot()
                                        selectionState.clear()
                                        scope.launch {
                                            delay(70L)
                                            viewModel.setNotesPinned(idsToUpdate, targetPinned)
                                        }
                                        scope.launch {
                                            hostState.currentSnackbarData?.dismiss()
                                            hostState.showSnackbar(if (targetPinned) pinnedStr else unpinnedStr)
                                        }
                                    }
                                )
                                TooltipIconButton(
                                    hint = stringResource(Res.string.move),
                                    icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                                    onClick = { showFoldersDialog = true }
                                )
                                TooltipIconButton(
                                    hint = stringResource(Res.string.duplicate),
                                    icon = painterResource(Res.drawable.duplicate_24px),
                                    onClick = {
                                        viewModel.duplicateNotes(selectionState.snapshot())
                                        selectionState.clear()
                                    }
                                )
                            }

                            if (barIsTrashSection) {
                                val restoredStr =
                                    pluralStringResource(
                                        Res.plurals.snackbar_restored,
                                        selectedCount,
                                        selectedCount
                                    )
                                TooltipIconButton(
                                    hint = stringResource(Res.string.restore),
                                    icon = Icons.Default.RestoreFromTrash,
                                    onClick = {
                                        viewModel.restoreNotesFromTrash(selectionState.snapshot())
                                        scope.launch { hostState.showSnackbar(restoredStr) }
                                        selectionState.clear()
                                    }
                                )
                            }

                            val deleteForever = barIsTrashSection
                            val deletedForeverStr = pluralStringResource(
                                Res.plurals.snackbar_deleted_forever,
                                selectedCount,
                                selectedCount
                            )
                            val movedToTrashStr = pluralStringResource(
                                Res.plurals.snackbar_moved_to_trash,
                                selectedCount,
                                selectedCount
                            )
                            TooltipIconButton(
                                hint = stringResource(Res.string.delete),
                                icon = if (deleteForever) Icons.Default.DeleteForever
                                else Icons.Outlined.Delete,
                                colors = IconButtonDefaults.iconButtonColors()
                                    .copy(contentColor = if (deleteForever) MaterialTheme.colorScheme.error else LocalContentColor.current),
                                onClick = {
                                    if (deleteForever) {
                                        viewModel.deleteNotes(selectionState.snapshot())
                                        scope.launch {
                                            hostState.showSnackbar(deletedForeverStr)
                                        }
                                    } else {
                                        viewModel.moveNotesToTrash(selectionState.snapshot())
                                        scope.launch {
                                            hostState.showSnackbar(movedToTrashStr)
                                        }
                                    }
                                    selectionState.clear()
                                }
                            )
                        },
                        contentPadding = if (!isWideScreen) topBarPadding else TopAppBarDefaults.ContentPadding,
                        windowInsets = if (isWideScreen)
                            TopAppBarDefaults.windowInsets.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                        else TopAppBarDefaults.windowInsets,
                        colors = TopAppBarDefaults.topAppBarColors()
                            .copy(containerColor = Color.Transparent)
                    )
                } else {
                    if (barIsNotesSection) {
                        val searchHistorySet by viewModel.searchHistorySet.collectAsStateWithLifecycle()
                        TopSearchBar(searchBarState = searchBarState, inputField = inputField) {
                            if (searchHistorySet.isEmpty()) return@TopSearchBar
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Outlined.History,
                                        contentDescription = null
                                    )
                                },
                                headlineContent = {
                                    Text(
                                        stringResource(Res.string.search_history),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                trailingContent = {
                                    Icon(
                                        modifier = Modifier.clickable {
                                            viewModel.clearSearchHistory()
                                        },
                                        imageVector = Icons.Outlined.DeleteForever,
                                        contentDescription = null
                                    )
                                }
                            )
                            FlowRow(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                maxLines = 3
                            ) {
                                searchHistorySet.forEach {
                                    SuggestionChip(
                                        modifier = Modifier.defaultMinSize(48.dp),
                                        onClick = {
                                            textFieldState.setTextAndPlaceCursorAtEnd(it)
                                            scope.launch { searchBarState.animateToCollapsed() }
                                            viewModel.searchNotes(it)
                                        },
                                        label = {
                                            Text(
                                                text = it,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        })
                                }
                            }
                        }
                    } else if (barSection == MainSection.TODO) {
                        val activeCount = remember(allTodos) { allTodos.count { !it.isCompleted } }
                        val completedItems = remember(allTodos) { allTodos.filter { it.isCompleted } }
                        SingleRowTopAppBar(
                            title = {
                                PlatformStyleTopAppBarTitle(stringResource(Res.string.todo_list_title))
                            },
                            subtitle = {
                                when {
                                    activeCount > 0 -> Text(
                                        text = stringResource(Res.string.todo_remaining_count, activeCount)
                                    )
                                    completedItems.isNotEmpty() -> Text(
                                        text = stringResource(Res.string.todo_all_done)
                                    )
                                }
                            },
                            actions = {
                                if (completedItems.isNotEmpty()) {
                                    val clearedMsg = stringResource(
                                        Res.string.todo_cleared_completed_snackbar,
                                        completedItems.size
                                    )
                                    Box {
                                        var showMenu by remember { mutableStateOf(false) }
                                        IconButton(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(
                                                    IconButtonDefaults.smallContainerSize(
                                                        IconButtonDefaults.IconButtonWidthOption.Narrow
                                                    )
                                                ),
                                            shape = IconButtonDefaults.smallRoundShape,
                                            onClick = { showMenu = !showMenu }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.MoreVert,
                                                contentDescription = null
                                            )
                                        }

                                        DropdownMenu(
                                            expanded = showMenu,
                                            onDismissRequest = { showMenu = false },
                                            shape = MenuDefaults.standaloneGroupShape,
                                            containerColor = MenuDefaults.groupStandardContainerColor
                                        ) {
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.DeleteForever,
                                                        tint = MaterialTheme.colorScheme.error,
                                                        contentDescription = null
                                                    )
                                                },
                                                text = {
                                                    Text(
                                                        text = stringResource(Res.string.todo_clear_completed),
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                onClick = {
                                                    showMenu = false
                                                    clearCompletedTodosWithUndo(completedItems, clearedMsg)
                                                }
                                            )
                                        }
                                    }
                                }
                            },
                            navigationIcon = navigationIcon,
                            contentPadding = if (!isWideScreen) topBarPadding else TopAppBarDefaults.ContentPadding,
                            windowInsets = if (isWideScreen)
                                TopAppBarDefaults.windowInsets.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                            else TopAppBarDefaults.windowInsets,
                            colors = TopAppBarDefaults.topAppBarColors()
                                .copy(containerColor = Color.Transparent)
                        )
                    } else {
                        SingleRowTopAppBar(
                            title = {
                                PlatformStyleTopAppBarTitle(stringResource(Res.string.recently_deleted))
                            },
                            subtitle = {
                                val trashNotes by viewModel.trashNotes.collectAsStateWithLifecycle()
                                if (trashNotes.second.isNotEmpty()) {
                                    Text(text = "${stringResource(Res.string.total)}: ${trashNotes.second}")
                                }
                            },
                            actions = {
                                TooltipIconButton(
                                    hint = stringResource(Res.string.sort_by),
                                    icon = Icons.Default.SortByAlpha,
                                    onClick = { showSortSheet = true }
                                )

                                Box {
                                    var showMenu by remember { mutableStateOf(false) }
                                    IconButton(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(
                                                IconButtonDefaults.smallContainerSize(
                                                    IconButtonDefaults.IconButtonWidthOption.Narrow
                                                )
                                            ),
                                        shape = IconButtonDefaults.smallRoundShape,
                                        onClick = { showMenu = !showMenu }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.MoreVert,
                                            contentDescription = null
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false },
                                        shape = MenuDefaults.standaloneGroupShape,
                                        containerColor = MenuDefaults.groupStandardContainerColor
                                    ) {
                                        val deletedAllStr =
                                            stringResource(Res.string.snackbar_deleted_all)
                                        val restoredAllStr =
                                            stringResource(Res.string.snackbar_restored_all)
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.RestoreFromTrash,
                                                    contentDescription = null
                                                )
                                            },
                                            shape = MenuDefaults.leadingItemShape,
                                            text = { Text(text = stringResource(Res.string.restore_all)) },
                                            onClick = {
                                                showMenu = false
                                                viewModel.restoreAllNotesFromTrash()
                                                scope.launch {
                                                    hostState.showSnackbar(restoredAllStr)
                                                }
                                            }
                                        )

                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteForever,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    contentDescription = null
                                                )
                                            },
                                            shape = MenuDefaults.trailingItemShape,
                                            text = {
                                                Text(
                                                    text = stringResource(Res.string.delete_all),
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            },
                                            onClick = {
                                                showMenu = false
                                                viewModel.emptyTrash()
                                                scope.launch {
                                                    hostState.showSnackbar(deletedAllStr)
                                                }
                                            }
                                        )
                                    }
                                }
                            },
                            navigationIcon = navigationIcon,
                            contentPadding = if (!isWideScreen) topBarPadding else TopAppBarDefaults.ContentPadding,
                            windowInsets = if (isWideScreen)
                                TopAppBarDefaults.windowInsets.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                            else TopAppBarDefaults.windowInsets,
                            colors = TopAppBarDefaults.topAppBarColors()
                                .copy(containerColor = Color.Transparent)
                        )
                    }
                }
            }
        },
        snackbarHost = {
            SnackbarHost(
                hostState = hostState,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 86.dp)
            ) { snackbarData ->
                val snackAppConfig = LocalAppConfig.current
                val snackMotionStyle = snackAppConfig.motionStyle
                val snackMotionSpeed = snackAppConfig.motionSpeed
                val offsetY = remember(snackbarData) { Animatable(0f) }
                Snackbar(
                    snackbarData,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .offset { IntOffset(0, offsetY.value.fastRoundToInt()) }
                        .pointerInput(snackMotionStyle, snackMotionSpeed) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (offsetY.value > 24.dp.toPx()) {
                                        snackbarData.dismiss()
                                    } else {
                                        scope.launch {
                                            if (snackMotionStyle.snackbarSpringReturn) {
                                                offsetY.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(
                                                        dampingRatio = (snackMotionStyle.springDampingRatio - 0.06f).coerceAtLeast(0.62f),
                                                        stiffness = scaledSpringStiffness(650f, snackMotionSpeed)
                                                    )
                                                )
                                            } else {
                                                offsetY.snapTo(0f)
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        if (snackMotionStyle.snackbarSpringReturn) {
                                            offsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = (snackMotionStyle.springDampingRatio - 0.06f).coerceAtLeast(0.62f),
                                                    stiffness = scaledSpringStiffness(650f, snackMotionSpeed)
                                                )
                                            )
                                        } else {
                                            offsetY.snapTo(0f)
                                        }
                                    }
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                scope.launch {
                                    offsetY.snapTo((offsetY.value + dragAmount).coerceAtLeast(0f))
                                }
                            }
                        }
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Top)
    ) { innerPadding ->
        val noteItemProperties = remember(cardPaneState, viewModel.noteSortType) {
            NoteItemProperties(
                showCreatedTime = when (viewModel.noteSortType) {
                    NoteSortType.CREATE_TIME_DESC, NoteSortType.CREATE_TIME_ASC -> true
                    else -> false
                },
                cardSize = cardPaneState.cardSize,
                clipOverflow = cardPaneState.clipOverflow
            )
        }
        val isDark = LocalAppConfig.current.darkMode
        val canvasColor = if (isDark) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }

        val canvasShape = if (isWideScreen) RoundedCornerShape(topStart = 12.dp)
        else RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)

        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(canvasShape)
                    .background(
                        color = canvasColor,
                        shape = canvasShape
                    )
            ) {
                val density = LocalDensity.current
                val layoutDirection = LocalLayoutDirection.current
                val velocityThresholdPx = with(density) { 400.dp.toPx() }

                AnimatedContent(
                    targetState = currentMainSection,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        val easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                        val dur = scaledMotionDuration(motionStyle.transitionDurationMillis.coerceIn(220, 320), motionSpeed)
                        val returningToNotes =
                            initialState != MainSection.NOTES && targetState == MainSection.NOTES
                        val enteringSubSection =
                            initialState == MainSection.NOTES && targetState != MainSection.NOTES
                        when {
                            returningToNotes -> {
                                // Native pop-back feel: outgoing Todo/Trash slides right & fades away
                                // on top of the emerging Notes page.
                                ContentTransform(
                                    targetContentEnter = slideInHorizontally(
                                        animationSpec = tween(durationMillis = dur, easing = easing),
                                        initialOffsetX = { -(it * 0.08f).fastRoundToInt() }
                                    ) + scaleIn(
                                        animationSpec = tween(durationMillis = dur, easing = easing),
                                        initialScale = 0.97f
                                    ) + fadeIn(
                                        animationSpec = tween(
                                            durationMillis = (dur * 0.85f).fastRoundToInt(),
                                            easing = easing
                                        ),
                                        initialAlpha = 0.72f
                                    ),
                                    initialContentExit = slideOutHorizontally(
                                        animationSpec = tween(durationMillis = dur, easing = easing),
                                        targetOffsetX = { (it * 0.28f).fastRoundToInt() }
                                    ) + scaleOut(
                                        animationSpec = tween(durationMillis = dur, easing = easing),
                                        targetScale = 0.985f
                                    ) + fadeOut(
                                        animationSpec = tween(durationMillis = (dur * 0.72f).fastRoundToInt())
                                    ),
                                    targetContentZIndex = -1f,
                                    sizeTransform = SizeTransform(clip = false)
                                )
                            }

                            enteringSubSection -> {
                                // Forward entry: Todo/Trash slides smoothly in from right over receding Notes.
                                ContentTransform(
                                    targetContentEnter = slideInHorizontally(
                                        animationSpec = tween(durationMillis = dur, easing = easing),
                                        initialOffsetX = { (it * 0.24f).fastRoundToInt() }
                                    ) + scaleIn(
                                        animationSpec = tween(durationMillis = dur, easing = easing),
                                        initialScale = 0.985f
                                    ) + fadeIn(
                                        animationSpec = tween(
                                            durationMillis = (dur * 0.75f).fastRoundToInt(),
                                            easing = easing
                                        )
                                    ),
                                    initialContentExit = slideOutHorizontally(
                                        animationSpec = tween(durationMillis = dur, easing = easing),
                                        targetOffsetX = { -(it * 0.07f).fastRoundToInt() }
                                    ) + scaleOut(
                                        animationSpec = tween(durationMillis = dur, easing = easing),
                                        targetScale = 0.97f
                                    ) + fadeOut(
                                        animationSpec = tween(durationMillis = (dur * 0.75f).fastRoundToInt()),
                                        targetAlpha = 0.78f
                                    ),
                                    targetContentZIndex = 1f,
                                    sizeTransform = SizeTransform(clip = false)
                                )
                            }

                            else -> {
                                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                ContentTransform(
                                    targetContentEnter = slideInHorizontally(
                                        animationSpec = tween(durationMillis = dur, easing = easing),
                                        initialOffsetX = { dir * (it * 0.16f).fastRoundToInt() }
                                    ) + fadeIn(
                                        animationSpec = tween(
                                            durationMillis = (dur * 0.8f).fastRoundToInt(),
                                            easing = easing
                                        )
                                    ),
                                    initialContentExit = slideOutHorizontally(
                                        animationSpec = tween(
                                            durationMillis = (dur * 0.85f).fastRoundToInt(),
                                            easing = easing
                                        ),
                                        targetOffsetX = { -dir * (it * 0.16f).fastRoundToInt() }
                                    ) + fadeOut(
                                        animationSpec = tween(durationMillis = (dur * 0.65f).fastRoundToInt())
                                    ),
                                    targetContentZIndex = 1f,
                                    sizeTransform = SizeTransform(clip = false)
                                )
                            }
                        }
                    },
                    label = "mainSectionTransition"
                ) { section ->
                when (section) {
                MainSection.TODO -> {
                    val completedItems = remember(allTodos) { allTodos.filter { it.isCompleted } }
                    val clearedCompletedMsg = stringResource(
                        Res.string.todo_cleared_completed_snackbar,
                        completedItems.size
                    )
                    var todoPullingDrawer by remember { mutableStateOf(false) }
                    val todoDragState = rememberDraggableState { delta ->
                        if (todoPullingDrawer) {
                            drawerState.dispatchRawDelta(delta)
                        } else if (delta > 0f && !isWideScreen && !isDraggingTodo) {
                            todoPullingDrawer = true
                            drawerState.beginNestedDrag()
                            drawerState.dispatchRawDelta(delta)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(canvasColor)
                            .draggable(
                                orientation = Orientation.Horizontal,
                                state = todoDragState,
                                enabled = !isWideScreen &&
                                    !isDraggingTodo &&
                                    (drawerState.isFullyClosed || drawerState.isNestedScrollDragging),
                                reverseDirection = layoutDirection == LayoutDirection.Rtl,
                                onDragStopped = { velocity ->
                                    if (todoPullingDrawer) {
                                        todoPullingDrawer = false
                                        drawerState.finishNestedDrag(
                                            scope = scope,
                                            velocityPx = velocity,
                                            velocityThresholdPx = velocityThresholdPx
                                        )
                                    }
                                }
                            )
                    ) {
                        TodoPage(
                            todos = allTodos,
                            onToggleCompleted = { viewModel.toggleTodoCompleted(it) },
                            onToggleSubTask = { todo, subId -> viewModel.toggleTodoSubTask(todo, subId) },
                            onClickTodo = { editingTodo = it },
                            onReorderTodos = { viewModel.reorderTodos(it) },
                            onClearCompleted = { items ->
                                clearCompletedTodosWithUndo(items, clearedCompletedMsg)
                            },
                            onDraggingChange = { dragging -> isDraggingTodo = dragging }
                        )
                    }
                }
                MainSection.TRASH -> {
                    val trashNotes by viewModel.trashNotes.collectAsStateWithLifecycle()
                    var trashPullingDrawer by remember { mutableStateOf(false) }
                    val trashDragState = rememberDraggableState { delta ->
                        if (trashPullingDrawer) {
                            drawerState.dispatchRawDelta(delta)
                        } else if (delta > 0f && !isWideScreen && !isSelectionMode) {
                            trashPullingDrawer = true
                            drawerState.beginNestedDrag()
                            drawerState.dispatchRawDelta(delta)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(canvasColor)
                            .draggable(
                                orientation = Orientation.Horizontal,
                                state = trashDragState,
                                enabled = !isWideScreen &&
                                    !isSelectionMode &&
                                    (drawerState.isFullyClosed || drawerState.isNestedScrollDragging),
                                reverseDirection = layoutDirection == LayoutDirection.Rtl,
                                onDragStopped = { velocity ->
                                    if (trashPullingDrawer) {
                                        trashPullingDrawer = false
                                        drawerState.finishNestedDrag(
                                            scope = scope,
                                            velocityPx = velocity,
                                            velocityThresholdPx = velocityThresholdPx
                                        )
                                    }
                                }
                            )
                    ) {
                        val trashCardList = remember(trashNotes.first) { ImmutableList(trashNotes.first) }
                        Page(
                            notes = trashCardList,
                            selectionState = selectionState,
                            noteItemProperties = noteItemProperties,
                            isSelectionMode = isSelectionMode
                        )
                    }
                }
                MainSection.NOTES -> {
                    val allNoteCards by viewModel.allNoteCards.collectAsStateWithLifecycle()
                    val visibleAllNoteCards by viewModel.visibleAllNoteCards.collectAsStateWithLifecycle()
                    val uncategorizedNoteCards by viewModel.uncategorizedNoteCards.collectAsStateWithLifecycle()
                    val notesByFolderId by viewModel.noteCardsByFolderId.collectAsStateWithLifecycle()
                    val searchResultCards by viewModel.searchResultCards.collectAsStateWithLifecycle()
                    val folderHierarchy by viewModel.folderHierarchy.collectAsStateWithLifecycle()
                    val folderNodeById = remember(folderHierarchy) {
                        folderHierarchy.associateBy { it.folder.id }
                    }

                    val showSearchRes = isFilterActive

                    // Ordered folder tabs: 0 = 全部, 1..N = 顶层自定义文件夹..., N+1 = 未分类
                    val pagerTabs = remember(folderHierarchy) {
                        buildList<DrawerItem> {
                            add(DrawerItem.AllNotes)
                            folderHierarchy.forEach { add(DrawerItem.Folder(it.folder)) }
                            add(DrawerItem.Uncategorized)
                        }
                    }

                    val targetPageIndex = remember(notesDrawerItemForPager, pagerTabs) {
                        val idx = pagerTabs.indexOfFirst { it.id == notesDrawerItemForPager.id }
                        if (idx >= 0) idx else 0
                    }

                    val folderPagerState = rememberPagerState(
                        initialPage = targetPageIndex,
                        pageCount = { pagerTabs.size }
                    )

                    val latestIsNotesSection by rememberUpdatedState(isNotesSection)
                    val latestCurrentDrawerItem by rememberUpdatedState(currentDrawerItem)
                    val latestPagerTabs by rememberUpdatedState(pagerTabs)
                    val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)
                    val latestIsWideScreen by rememberUpdatedState(isWideScreen)
                    val isRtl = layoutDirection == LayoutDirection.Rtl

                    // 1:1 interactive drawer pull on Page 0 ("全部") with strict gesture lock
                    val drawerPullConnection = remember(
                        folderPagerState,
                        drawerState,
                        scope,
                        velocityThresholdPx,
                        isRtl
                    ) {
                        DrawerPullNestedScrollConnection(
                            pagerState = folderPagerState,
                            drawerState = drawerState,
                            scope = scope,
                            velocityThresholdPx = velocityThresholdPx,
                            isRtl = isRtl,
                            isWideScreenProvider = { latestIsWideScreen },
                            isSelectionModeProvider = { latestIsSelectionMode }
                        )
                    }

                    // Safety net: if a HorizontalPager drag is cancelled without onPreFling, settle drawer cleanly
                    LaunchedEffect(folderPagerState, drawerPullConnection) {
                        snapshotFlow { folderPagerState.isScrollInProgress }
                            .distinctUntilChanged()
                            .collect { inProgress ->
                                if (!inProgress) {
                                    drawerPullConnection.resetLocks()
                                    if (drawerState.isNestedScrollDragging) {
                                        drawerState.finishNestedDrag(
                                            scope = scope,
                                            velocityPx = 0f,
                                            velocityThresholdPx = velocityThresholdPx
                                        )
                                    }
                                }
                            }
                    }

                    // Direct subfolder-style slide+fade transition for folder pill taps & drawer picks
                    // so jumping across subfolder-bearing tabs never scrolls through or flashes intermediate pages.
                    var folderTapTransition by remember { mutableStateOf<FolderTapTransition?>(null) }
                    val folderTapProgress = remember { Animatable(1f) }
                    val latestMotionSpeed by rememberUpdatedState(motionSpeed)

                    LaunchedEffect(folderPagerState) {
                        snapshotFlow { folderPagerState.isScrollInProgress }
                            .distinctUntilChanged()
                            .collect { scrolling ->
                                if (scrolling && folderTapTransition != null) {
                                    folderTapTransition = null
                                    folderTapProgress.snapTo(1f)
                                }
                            }
                    }

                    // Sync external selection (FolderFilterBar pill tap or left drawer) -> HorizontalPager
                    LaunchedEffect(targetPageIndex, pagerTabs.size) {
                        if (targetPageIndex in 0 until pagerTabs.size && folderPagerState.currentPage != targetPageIndex) {
                            val previousIndex = folderPagerState.currentPage
                            val outgoingTab = pagerTabs.getOrNull(previousIndex)
                            val direction = if (targetPageIndex >= previousIndex) 1 else -1
                            val activeTransition = outgoingTab?.let {
                                FolderTapTransition(
                                    outgoingTab = it,
                                    direction = direction
                                )
                            }
                            if (activeTransition != null) {
                                folderTapProgress.snapTo(0f)
                                folderTapTransition = activeTransition
                            }
                            folderPagerState.scrollToPage(targetPageIndex)
                            if (activeTransition != null) {
                                try {
                                    folderTapProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(
                                            durationMillis = scaledMotionDuration(220, latestMotionSpeed),
                                            easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                                        )
                                    )
                                } finally {
                                    if (folderTapTransition === activeTransition) {
                                        folderTapTransition = null
                                    }
                                }
                            }
                        }
                    }

                    // Sync user horizontal swipe -> persistent DrawerItem in MainViewModel
                    LaunchedEffect(folderPagerState) {
                        snapshotFlow { folderPagerState.settledPage }
                            .distinctUntilChanged()
                            .drop(1)
                            .collect { settled ->
                                if (!latestIsNotesSection) return@collect
                                val item = latestPagerTabs.getOrNull(settled) ?: return@collect
                                if (item.id != latestCurrentDrawerItem.id) {
                                    onSelectDrawerItem(item)
                                }
                            }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        AnimatedVisibility(
                            visible = !showSearchRes,
                            enter = expandVertically(
                                animationSpec = tween(
                                    durationMillis = scaledMotionDuration(220, motionSpeed),
                                    easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                                )
                            ) + fadeIn(
                                animationSpec = tween(durationMillis = scaledMotionDuration(180, motionSpeed))
                            ),
                            exit = shrinkVertically(
                                animationSpec = tween(
                                    durationMillis = scaledMotionDuration(180, motionSpeed),
                                    easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                                )
                            ) + fadeOut(
                                animationSpec = tween(durationMillis = scaledMotionDuration(140, motionSpeed))
                            )
                        ) {
                            Column {
                                FolderFilterBar(
                                    folderHierarchy = folderHierarchy,
                                    selectedDrawerItem = notesDrawerItemForPager,
                                    pagerState = folderPagerState,
                                    listState = folderFilterListState,
                                    onSelectAll = {
                                        if (textFieldState.text.isNotEmpty()) {
                                            textFieldState.clearText()
                                            viewModel.searchNotes("")
                                        }
                                        onSelectDrawerItem(DrawerItem.AllNotes)
                                    },
                                    onSelectUncategorized = {
                                        if (textFieldState.text.isNotEmpty()) {
                                            textFieldState.clearText()
                                            viewModel.searchNotes("")
                                        }
                                        onSelectDrawerItem(DrawerItem.Uncategorized)
                                    },
                                    onSelectFolder = { folder ->
                                        if (textFieldState.text.isNotEmpty()) {
                                            textFieldState.clearText()
                                            viewModel.searchNotes("")
                                        }
                                        onSelectDrawerItem(DrawerItem.Folder(folder))
                                    },
                                    onManageFoldersClick = { navigateToScreen(Screen.Folders) }
                                )

                                if (stylePaneState.subFolderBarAnimationMode == SubFolderBarAnimationMode.EXPAND_UNDER_BAR) {
                                    InteractiveSubFolderDock(
                                        pagerTabs = pagerTabs,
                                        folderNodeById = folderNodeById,
                                        pagerState = folderPagerState,
                                        selectedSubFolderByParent = selectedSubFolderByParent,
                                        onSelectSubFolder = onSelectSubFolder
                                    )
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = showSearchRes,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            transitionSpec = {
                                val easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                                val dur = scaledMotionDuration(
                                    motionStyle.transitionDurationMillis.coerceIn(200, 280),
                                    motionSpeed
                                )
                                val enterFadeDur = (dur * 0.85f).fastRoundToInt()
                                val exitFadeDur = (dur * 0.65f).fastRoundToInt()
                                if (targetState) {
                                    // Entering search results: smooth rise + fade + gentle scale
                                    ContentTransform(
                                        targetContentEnter = slideInVertically(
                                            animationSpec = tween(durationMillis = dur, easing = easing),
                                            initialOffsetY = { (it * 0.04f).fastRoundToInt() }
                                        ) + scaleIn(
                                            animationSpec = tween(durationMillis = dur, easing = easing),
                                            initialScale = 0.985f
                                        ) + fadeIn(
                                            animationSpec = tween(durationMillis = enterFadeDur, easing = easing)
                                        ),
                                        initialContentExit = scaleOut(
                                            animationSpec = tween(durationMillis = dur, easing = easing),
                                            targetScale = 0.985f
                                        ) + fadeOut(
                                            animationSpec = tween(durationMillis = exitFadeDur)
                                        ),
                                        targetContentZIndex = 1f,
                                        sizeTransform = SizeTransform(clip = false)
                                    )
                                } else {
                                    // Exiting search results back to notes list
                                    ContentTransform(
                                        targetContentEnter = scaleIn(
                                            animationSpec = tween(durationMillis = dur, easing = easing),
                                            initialScale = 0.985f
                                        ) + fadeIn(
                                            animationSpec = tween(durationMillis = enterFadeDur, easing = easing)
                                        ),
                                        initialContentExit = slideOutVertically(
                                            animationSpec = tween(durationMillis = dur, easing = easing),
                                            targetOffsetY = { (it * 0.04f).fastRoundToInt() }
                                        ) + fadeOut(
                                            animationSpec = tween(durationMillis = exitFadeDur)
                                        ),
                                        targetContentZIndex = -1f,
                                        sizeTransform = SizeTransform(clip = false)
                                    )
                                }
                            },
                            label = "searchResultsTransition"
                        ) { inSearchResults ->
                            if (inSearchResults) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    val searchResultCardList = remember(searchResultCards) {
                                        ImmutableList(searchResultCards)
                                    }
                                    AnimatedVisibility(
                                        visible = dateFilter != null,
                                        enter = expandVertically(
                                            animationSpec = tween(
                                                durationMillis = scaledMotionDuration(200, motionSpeed),
                                                easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                                            )
                                        ) + fadeIn(
                                            animationSpec = tween(durationMillis = scaledMotionDuration(160, motionSpeed))
                                        ),
                                        exit = shrinkVertically(
                                            animationSpec = tween(
                                                durationMillis = scaledMotionDuration(160, motionSpeed),
                                                easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                                            )
                                        ) + fadeOut(
                                            animationSpec = tween(durationMillis = scaledMotionDuration(120, motionSpeed))
                                        )
                                    ) {
                                        dateFilter?.let { activeFilter ->
                                            ActiveDateFilterBar(
                                                dateFilter = activeFilter,
                                                resultCount = searchResultCards.size,
                                                onEditClick = { showDateFilterSheet = true },
                                                onClearClick = { viewModel.clearDateFilter() }
                                            )
                                        }
                                    }
                                    Page(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        topPadding = if (dateFilter != null) 6.dp else 12.dp,
                                        keyword = searchKeyword,
                                        isFiltered = true,
                                        notes = searchResultCardList,
                                        navigateToNote = openNoteById,
                                        onPrefetchNote = prefetchNoteById,
                                        selectionState = selectionState,
                                        noteItemProperties = noteItemProperties,
                                        isSelectionMode = isSelectionMode
                                    )
                                }
                            } else {
                                val activeTapTransition = folderTapTransition
                                Box(modifier = Modifier.fillMaxSize()) {
                                    if (activeTapTransition != null) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    val p = folderTapProgress.value.coerceIn(0f, 1f)
                                                    alpha = if (p < 0.999f) (1f - (p / 0.72f)).coerceIn(0f, 1f) else 0f
                                                    translationX = -activeTapTransition.direction * (size.width / 6f) * p
                                                }
                                        ) {
                                            FolderTabPageContent(
                                                tab = activeTapTransition.outgoingTab,
                                                folderNodeById = folderNodeById,
                                                selectedSubFolderByParent = selectedSubFolderByParent,
                                                subFolderBarAnimationMode = stylePaneState.subFolderBarAnimationMode,
                                                visibleAllNoteCards = visibleAllNoteCards,
                                                allNoteCards = allNoteCards,
                                                uncategorizedNoteCards = uncategorizedNoteCards,
                                                notesByFolderId = notesByFolderId,
                                                motionSpeed = motionSpeed,
                                                selectionState = selectionState,
                                                noteItemProperties = noteItemProperties,
                                                isSelectionMode = isSelectionMode,
                                                onSelectSubFolder = NoOpSelectSubFolder,
                                                onOpenNote = NoOpOpenNote,
                                                onPrefetchNote = NoOpOpenNote
                                            )
                                        }
                                    }

                                    HorizontalPager(
                                        state = folderPagerState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                if (activeTapTransition != null) {
                                                    val p = folderTapProgress.value.coerceIn(0f, 1f)
                                                    if (p < 0.999f) {
                                                        alpha = (p / 0.86f).coerceIn(0f, 1f)
                                                        translationX = activeTapTransition.direction * (size.width / 6f) * (1f - p)
                                                    } else {
                                                        alpha = 1f
                                                        translationX = 0f
                                                    }
                                                } else {
                                                    alpha = 1f
                                                    translationX = 0f
                                                }
                                            }
                                            .nestedScroll(drawerPullConnection),
                                        userScrollEnabled = !isSelectionMode &&
                                            (drawerState.isFullyClosed || drawerState.isNestedScrollDragging),
                                        beyondViewportPageCount = 0,
                                        key = { index -> pagerTabs.getOrNull(index)?.id ?: index.toString() }
                                    ) { pageIndex ->
                                        val tab = pagerTabs.getOrNull(pageIndex)
                                        FolderTabPageContent(
                                            tab = tab,
                                            folderNodeById = folderNodeById,
                                            selectedSubFolderByParent = selectedSubFolderByParent,
                                            subFolderBarAnimationMode = stylePaneState.subFolderBarAnimationMode,
                                            visibleAllNoteCards = visibleAllNoteCards,
                                            allNoteCards = allNoteCards,
                                            uncategorizedNoteCards = uncategorizedNoteCards,
                                            notesByFolderId = notesByFolderId,
                                            motionSpeed = motionSpeed,
                                            selectionState = selectionState,
                                            noteItemProperties = noteItemProperties,
                                            isSelectionMode = isSelectionMode,
                                            onSelectSubFolder = onSelectSubFolder,
                                            onOpenNote = openNoteById,
                                            onPrefetchNote = prefetchNoteById
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }
                }
            }

            // Smart `+` FAB for notes: tap = default format, long-press ~0.38s + slide = choose format or quick-add To-Do
            SmartCreateFab(
                visible = isNotesSection && !isSelectionMode,
                defaultNoteType = editorPaneState.defaultNoteType,
                onCreateNote = { noteType ->
                    val parentFolderId = (currentDrawerItem as? DrawerItem.Folder)?.folder?.id
                    val activeSubSel = parentFolderId?.let { selectedSubFolderByParent[it] }
                    val targetFolderId = when (activeSubSel) {
                        is SubFolderSelection.SubFolder -> activeSubSel.folderId
                        else -> parentFolderId
                    }
                    navigateToScreen(
                        Screen.Note(
                            folderId = targetFolderId,
                            noteType = noteType.ordinal
                        )
                    )
                },
                onCreateTodo = { showQuickAddTodo = true }
            )

            // Quick-add `+` FAB for To-Do page
            AnimatedVisibility(
                visible = currentDrawerItem is DrawerItem.Todo,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = 20.dp, bottom = 20.dp)
            ) {
                Surface(
                    onClick = { showQuickAddTodo = true },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(Res.string.todo_list_title),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }

    TodoQuickAddSheet(
        visible = showQuickAddTodo,
        onDismissRequest = { showQuickAddTodo = false },
        onAddTodo = { title, note, isPinned, dueDate, subTasks ->
            viewModel.addTodo(
                title = title,
                note = note,
                isPinned = isPinned,
                dueDate = dueDate,
                subTasks = subTasks
            )
            if (currentDrawerItem !is DrawerItem.Todo) {
                scope.launch {
                    hostState.currentSnackbarData?.dismiss()
                    val result = hostState.showSnackbar(
                        message = todoAddedMsg,
                        actionLabel = todoViewLabel,
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        onSelectDrawerItem(DrawerItem.Todo)
                    }
                }
            }
        }
    )
    }

    editingTodo?.let { targetTodo ->
        val latestTodo = allTodos.firstOrNull { it.id == targetTodo.id } ?: targetTodo
        TodoDetailSheet(
            todo = latestTodo,
            onDismissRequest = { editingTodo = null },
            onSave = { title, note, isPinned, dueDate, subTasks, isCompleted ->
                viewModel.updateTodoDetails(
                    todo = latestTodo,
                    title = title,
                    note = note,
                    isPinned = isPinned,
                    dueDate = dueDate,
                    subTasks = subTasks,
                    isCompleted = isCompleted
                )
            },
            onDelete = { toDelete ->
                deleteSingleTodoWithUndo(toDelete)
            }
        )
    }

    if (showSortSheet) {
        NoteSortOptionBottomSheet(
            oNoteSortType = viewModel.noteSortType,
            onDismissRequest = { showSortSheet = false },
            onSortTypeSelected = { viewModel.setNoteSorting(it) }
        )
    }

    if (showDateFilterSheet) {
        val allNotes by viewModel.allNoteSummaries.collectAsStateWithLifecycle()
        DateFilterBottomSheet(
            currentFilter = dateFilter,
            allNotes = allNotes,
            onDismissRequest = { showDateFilterSheet = false },
            onApplyFilter = { filter -> viewModel.setDateFilter(filter) }
        )
    }

    if (showFoldersDialog) {
        val foldersWithNoteCounts by viewModel.foldersWithNoteCounts.collectAsStateWithLifecycle()
        val allNotes by viewModel.allNoteSummaries.collectAsStateWithLifecycle()
        val activeParentId = (currentDrawerItem as? DrawerItem.Folder)?.folder?.id
        val fallbackTabFolderId = when (val sub = activeParentId?.let { selectedSubFolderByParent[it] }) {
            is SubFolderSelection.SubFolder -> sub.folderId
            else -> activeParentId
        }
        val initialFolderId = remember(showFoldersDialog) {
            val selectedIds = selectionState.snapshot()
            val selectedFolders = allNotes
                .asSequence()
                .filter { it.id in selectedIds }
                .map { it.folderId }
                .distinct()
                .take(2)
                .toList()
            if (selectedFolders.size == 1) selectedFolders.first() else fallbackTabFolderId
        }
        FoldersDialog(
            oFolderId = initialFolderId,
            foldersWithNoteCounts = foldersWithNoteCounts,
            onDismissRequest = { showFoldersDialog = false },
            onSelect = { folderId ->
                showFoldersDialog = false
                viewModel.moveNotesToFolder(selectionState.snapshot(), folderId)
                selectionState.clear()
            }
        )
    }
}

@Composable
private fun FolderTabPageContent(
    tab: DrawerItem?,
    folderNodeById: Map<String, FolderTreeNode>,
    selectedSubFolderByParent: Map<String, SubFolderSelection>,
    subFolderBarAnimationMode: SubFolderBarAnimationMode,
    visibleAllNoteCards: List<NoteCardUiModel>,
    allNoteCards: List<NoteCardUiModel>,
    uncategorizedNoteCards: List<NoteCardUiModel>,
    notesByFolderId: Map<String?, List<NoteCardUiModel>>,
    motionSpeed: Float,
    selectionState: NoteSelectionState,
    noteItemProperties: NoteItemProperties,
    isSelectionMode: Boolean,
    onSelectSubFolder: (parentId: String, selection: SubFolderSelection) -> Unit,
    onOpenNote: (String) -> Unit,
    onPrefetchNote: (String) -> Unit
) {
    val folderNode = (tab as? DrawerItem.Folder)?.let { folderNodeById[it.folder.id] }
    val subSelection = if (folderNode != null && folderNode.hasChildren) {
        selectedSubFolderByParent[folderNode.folder.id] ?: SubFolderSelection.All
    } else {
        SubFolderSelection.All
    }

    if (folderNode != null && folderNode.hasChildren) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (subFolderBarAnimationMode == SubFolderBarAnimationMode.FOLLOW_PAGE) {
                SubFolderFilterBar(
                    node = folderNode,
                    selection = subSelection,
                    onSelect = { sel -> onSelectSubFolder(folderNode.folder.id, sel) }
                )
            }
            val subTabIndexOf: (SubFolderSelection) -> Int = { sel ->
                when (sel) {
                    SubFolderSelection.All -> 0
                    is SubFolderSelection.SubFolder -> {
                        val idx = folderNode.children.indexOfFirst { it.folder.id == sel.folderId }
                        if (idx >= 0) idx + 1 else 0
                    }

                    SubFolderSelection.DirectOnly -> folderNode.children.size + 1
                }
            }
            AnimatedContent(
                targetState = subSelection,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val fromIdx = subTabIndexOf(initialState)
                    val toIdx = subTabIndexOf(targetState)
                    val direction = if (toIdx >= fromIdx) 1 else -1
                    val easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                    ((slideInHorizontally(
                        animationSpec = tween(
                            durationMillis = scaledMotionDuration(220, motionSpeed),
                            easing = easing
                        ),
                        initialOffsetX = { fullWidth -> direction * (fullWidth / 6) }
                    ) + fadeIn(
                        animationSpec = tween(
                            durationMillis = scaledMotionDuration(190, motionSpeed),
                            easing = easing
                        )
                    )) togetherWith (slideOutHorizontally(
                        animationSpec = tween(
                            durationMillis = scaledMotionDuration(180, motionSpeed),
                            easing = easing
                        ),
                        targetOffsetX = { fullWidth -> -direction * (fullWidth / 6) }
                    ) + fadeOut(
                        animationSpec = tween(durationMillis = scaledMotionDuration(140, motionSpeed))
                    ))).using(SizeTransform(clip = false))
                },
                label = "subFolderPageTransition"
            ) { animatedSub ->
                val animatedNotes = remember(
                    folderNode,
                    animatedSub,
                    allNoteCards,
                    notesByFolderId
                ) {
                    ImmutableList(
                        when (animatedSub) {
                            SubFolderSelection.All -> {
                                val groupIds = buildSet(folderNode.children.size + 1) {
                                    add(folderNode.folder.id)
                                    folderNode.children.forEach { add(it.folder.id) }
                                }
                                allNoteCards.filter { it.folderId in groupIds }
                            }

                            SubFolderSelection.DirectOnly -> {
                                notesByFolderId[folderNode.folder.id].orEmpty()
                            }

                            is SubFolderSelection.SubFolder -> {
                                notesByFolderId[animatedSub.folderId].orEmpty()
                            }
                        }
                    )
                }
                Page(
                    topPadding = 4.dp,
                    notes = animatedNotes,
                    navigateToNote = onOpenNote,
                    onPrefetchNote = onPrefetchNote,
                    selectionState = selectionState,
                    noteItemProperties = noteItemProperties,
                    isSelectionMode = isSelectionMode
                )
            }
        }
    } else {
        val pageNotes = remember(
            tab,
            visibleAllNoteCards,
            uncategorizedNoteCards,
            notesByFolderId
        ) {
            ImmutableList(
                when (tab) {
                    DrawerItem.AllNotes, null -> visibleAllNoteCards
                    DrawerItem.Uncategorized -> uncategorizedNoteCards
                    is DrawerItem.Folder -> notesByFolderId[tab.folder.id].orEmpty()
                    else -> emptyList()
                }
            )
        }
        Page(
            topPadding = 6.dp,
            notes = pageNotes,
            navigateToNote = onOpenNote,
            onPrefetchNote = onPrefetchNote,
            selectionState = selectionState,
            noteItemProperties = noteItemProperties,
            isSelectionMode = isSelectionMode
        )
    }
}
