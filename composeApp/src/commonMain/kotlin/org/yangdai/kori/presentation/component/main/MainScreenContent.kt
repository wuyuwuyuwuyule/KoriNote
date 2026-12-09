package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt
import kotlin.math.abs
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.delete
import kori.composeapp.generated.resources.delete_all
import kori.composeapp.generated.resources.duplicate
import kori.composeapp.generated.resources.duplicate_24px
import kori.composeapp.generated.resources.move
import kori.composeapp.generated.resources.pin
import kori.composeapp.generated.resources.pinboard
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
import kori.composeapp.generated.resources.sort_by
import kori.composeapp.generated.resources.total
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.domain.sort.NoteSortType
import org.yangdai.kori.presentation.component.LocalTopAppBarPadding
import org.yangdai.kori.presentation.component.PlatformStyleTopAppBarTitle
import org.yangdai.kori.presentation.component.SingleRowTopAppBar
import org.yangdai.kori.presentation.component.TooltipIconButton
import org.yangdai.kori.presentation.component.dialog.FoldersDialog
import org.yangdai.kori.presentation.component.dialog.NoteSortOptionBottomSheet
import org.yangdai.kori.presentation.component.main.card.NoteItemProperties
import org.yangdai.kori.presentation.navigation.Screen
import org.yangdai.kori.presentation.screen.main.MainViewModel
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.util.rememberIsScreenWidthExpanded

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

@OptIn(
    ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun MainScreenContent(
    viewModel: MainViewModel,
    currentDrawerItem: DrawerItem,
    onSelectDrawerItem: (DrawerItem) -> Unit,
    onOpenDrawer: () -> Unit,
    navigateToScreen: (Screen) -> Unit,
    navigationIcon: @Composable () -> Unit
) {
    var showSortSheet by remember { mutableStateOf(false) }
    var showFoldersDialog by remember { mutableStateOf(false) }
    val selectedNotes = remember { mutableStateSetOf<String>() }
    val isSelectionMode by remember { derivedStateOf { selectedNotes.isNotEmpty() } }
    BackHandler(enabled = isSelectionMode) { selectedNotes.clear() }

    val isWideScreen = rememberIsScreenWidthExpanded()
    val textFieldState = rememberTextFieldState()
    val searchBarState = rememberSearchBarState()
    val scope = rememberCoroutineScope()
    val hostState = remember { SnackbarHostState() }

    val cardPaneState by viewModel.cardPaneState.collectAsStateWithLifecycle()
    val editorPaneState by viewModel.editorPaneState.collectAsStateWithLifecycle()
    val topBarPadding = LocalTopAppBarPadding.current

    val isNotesSection = currentDrawerItem !is DrawerItem.Trash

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
                Crossfade(isWideScreen || searchBarState.currentValue == SearchBarValue.Expanded) { showSearchIcon ->
                    if (showSearchIcon)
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
                    else navigationIcon()
                }
            },
            trailingIcon = {
                Crossfade(searchBarState.currentValue == SearchBarValue.Expanded) { showClearIcon ->
                    if (showClearIcon)
                        IconButton(
                            onClick = {
                                if (textFieldState.text.isNotEmpty())
                                    textFieldState.clearText()
                                else {
                                    scope.launch { searchBarState.animateToCollapsed() }
                                    viewModel.searchNotes("")
                                }
                            }
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                        }
                    else
                        TooltipIconButton(
                            hint = stringResource(Res.string.sort_by),
                            icon = Icons.Default.SortByAlpha,
                            onClick = { showSortSheet = true }
                        )
                }
            }
        )
    }

    LaunchedEffect(currentDrawerItem) {
        selectedNotes.clear()
        if (textFieldState.text.isNotEmpty()) {
            textFieldState.clearText()
            viewModel.searchNotes("")
        }
    }

    Scaffold(
        topBar = {
            AnimatedContent(targetState = isSelectionMode) { isSelecting ->
                if (isSelecting) {
                    SingleRowTopAppBar(
                        title = {
                            Row(
                                modifier = Modifier.animateContentSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                selectedNotes.size.toString()
                                    .mapIndexed { index, c -> Digit(c, selectedNotes.size, index) }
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
                                onClick = { selectedNotes.clear() }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close")
                            }
                        },
                        actions = {
                            if (isNotesSection) {
                                val pinnedStr =
                                    pluralStringResource(
                                        Res.plurals.snackbar_pinned,
                                        selectedNotes.size,
                                        selectedNotes.size
                                    )
                                TooltipIconButton(
                                    hint = stringResource(Res.string.pin),
                                    icon = painterResource(Res.drawable.pinboard),
                                    onClick = {
                                        viewModel.pinNotes(selectedNotes.toSet())
                                        scope.launch { hostState.showSnackbar(pinnedStr) }
                                        selectedNotes.clear()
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
                                        viewModel.duplicateNotes(selectedNotes.toSet())
                                        selectedNotes.clear()
                                    }
                                )
                            }

                            if (currentDrawerItem is DrawerItem.Trash) {
                                val restoredStr =
                                    pluralStringResource(
                                        Res.plurals.snackbar_restored,
                                        selectedNotes.size,
                                        selectedNotes.size
                                    )
                                TooltipIconButton(
                                    hint = stringResource(Res.string.restore),
                                    icon = Icons.Default.RestoreFromTrash,
                                    onClick = {
                                        viewModel.restoreNotesFromTrash(selectedNotes.toSet())
                                        scope.launch { hostState.showSnackbar(restoredStr) }
                                        selectedNotes.clear()
                                    }
                                )
                            }

                            val deleteForever = currentDrawerItem is DrawerItem.Trash
                            val deletedForeverStr = pluralStringResource(
                                Res.plurals.snackbar_deleted_forever,
                                selectedNotes.size,
                                selectedNotes.size
                            )
                            val movedToTrashStr = pluralStringResource(
                                Res.plurals.snackbar_moved_to_trash,
                                selectedNotes.size,
                                selectedNotes.size
                            )
                            TooltipIconButton(
                                hint = stringResource(Res.string.delete),
                                icon = if (deleteForever) Icons.Default.DeleteForever
                                else Icons.Outlined.Delete,
                                colors = IconButtonDefaults.iconButtonColors()
                                    .copy(contentColor = if (deleteForever) MaterialTheme.colorScheme.error else LocalContentColor.current),
                                onClick = {
                                    if (deleteForever) {
                                        viewModel.deleteNotes(selectedNotes.toSet())
                                        scope.launch {
                                            hostState.showSnackbar(deletedForeverStr)
                                        }
                                    } else {
                                        viewModel.moveNotesToTrash(selectedNotes.toSet())
                                        scope.launch {
                                            hostState.showSnackbar(movedToTrashStr)
                                        }
                                    }
                                    selectedNotes.clear()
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
                    if (isNotesSection) {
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
                                        onClick = { textFieldState.setTextAndPlaceCursorAtEnd(it) },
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
            SnackbarHost(hostState) { snackbarData ->
                var offsetY by remember { mutableFloatStateOf(0f) }
                Snackbar(
                    snackbarData,
                    modifier = Modifier
                        .offset { IntOffset(0, offsetY.fastRoundToInt()) }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (offsetY > 24.dp.toPx()) snackbarData.dismiss()
                                    else offsetY = 0f
                                },
                                onDragCancel = { offsetY = 0f }
                            ) { change, dragAmount ->
                                change.consume()
                                offsetY += dragAmount
                                if (offsetY < 0f) offsetY = 0f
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

        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        color = canvasColor,
                        shape = if (isWideScreen) RoundedCornerShape(topStart = 12.dp)
                        else RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                    )
            ) {
                if (currentDrawerItem is DrawerItem.Trash) {
                    val trashNotes by viewModel.trashNotes.collectAsStateWithLifecycle()
                    Page(
                        notes = trashNotes.first,
                        selectedNotes = selectedNotes,
                        noteItemProperties = noteItemProperties,
                        isSelectionMode = isSelectionMode
                    )
                } else {
                    val allNotes by viewModel.allNotes.collectAsStateWithLifecycle()
                    val uncategorizedNotes by viewModel.uncategorizedNotes.collectAsStateWithLifecycle()
                    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
                    val foldersWithNoteCounts by viewModel.foldersWithNoteCounts.collectAsStateWithLifecycle()

                    val showSearchRes = textFieldState.text.isNotBlank() &&
                        searchBarState.currentValue == SearchBarValue.Collapsed

                    // Ordered folder tabs: 0 = 全部, 1..N = 自定义文件夹..., N+1 = 未分类
                    val pagerTabs = remember(foldersWithNoteCounts) {
                        buildList<DrawerItem> {
                            add(DrawerItem.AllNotes)
                            foldersWithNoteCounts.forEach { add(DrawerItem.Folder(it.folder)) }
                            add(DrawerItem.Uncategorized)
                        }
                    }

                    val targetPageIndex = remember(currentDrawerItem, pagerTabs) {
                        val idx = pagerTabs.indexOfFirst { it.id == currentDrawerItem.id }
                        if (idx >= 0) idx else 0
                    }

                    val folderPagerState = rememberPagerState(
                        initialPage = targetPageIndex,
                        pageCount = { pagerTabs.size }
                    )

                    val latestCurrentDrawerItem by rememberUpdatedState(currentDrawerItem)
                    val latestPagerTabs by rememberUpdatedState(pagerTabs)
                    val latestOnOpenDrawer by rememberUpdatedState(onOpenDrawer)
                    val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)
                    val latestIsWideScreen by rememberUpdatedState(isWideScreen)
                    val density = LocalDensity.current

                    // Allow swiping left-to-right on the "全部" (page 0) tab to open the left drawer
                    val drawerPullConnection = remember(folderPagerState, density) {
                        val openThresholdPx = with(density) { 48.dp.toPx() }
                        val flingMinDragPx = with(density) { 8.dp.toPx() }
                        var overdragX = 0f
                        var triggeredInGesture = false

                        object : NestedScrollConnection {
                            private fun canPullDrawer(): Boolean =
                                !latestIsWideScreen &&
                                    !latestIsSelectionMode &&
                                    folderPagerState.currentPage == 0 &&
                                    folderPagerState.currentPageOffsetFraction <= 0.001f

                            override fun onPreScroll(
                                available: Offset,
                                source: NestedScrollSource
                            ): Offset {
                                if (source != NestedScrollSource.UserInput || !canPullDrawer()) {
                                    overdragX = 0f
                                    triggeredInGesture = false
                                    return Offset.Zero
                                }
                                if (available.x > 0f && abs(available.x) > abs(available.y)) {
                                    if (!triggeredInGesture) {
                                        overdragX += available.x
                                        if (overdragX >= openThresholdPx) {
                                            overdragX = 0f
                                            triggeredInGesture = true
                                            latestOnOpenDrawer()
                                        }
                                    }
                                    return Offset(available.x, 0f)
                                }
                                if (available.x < 0f && overdragX > 0f) {
                                    val reclaimed = (-available.x).coerceAtMost(overdragX)
                                    overdragX -= reclaimed
                                    return Offset(-reclaimed, 0f)
                                }
                                return Offset.Zero
                            }

                            override suspend fun onPreFling(available: Velocity): Velocity {
                                val dragged = overdragX
                                val alreadyTriggered = triggeredInGesture
                                overdragX = 0f
                                triggeredInGesture = false
                                if (!alreadyTriggered && canPullDrawer() && dragged >= flingMinDragPx && available.x > 350f) {
                                    latestOnOpenDrawer()
                                    return available
                                }
                                return Velocity.Zero
                            }
                        }
                    }

                    // Sync external selection (FolderFilterBar pill tap or left drawer) -> HorizontalPager
                    LaunchedEffect(targetPageIndex, pagerTabs.size) {
                        if (targetPageIndex in 0 until pagerTabs.size && folderPagerState.currentPage != targetPageIndex) {
                            folderPagerState.animateScrollToPage(targetPageIndex)
                        }
                    }

                    // Sync user horizontal swipe -> persistent DrawerItem in MainViewModel
                    LaunchedEffect(folderPagerState) {
                        snapshotFlow { folderPagerState.settledPage }
                            .distinctUntilChanged()
                            .drop(1)
                            .collect { settled ->
                                val item = latestPagerTabs.getOrNull(settled) ?: return@collect
                                if (item.id != latestCurrentDrawerItem.id) {
                                    onSelectDrawerItem(item)
                                }
                            }
                    }

                    val notesByFolderId = remember(allNotes) {
                        allNotes.groupBy { it.folderId }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!showSearchRes) {
                            FolderFilterBar(
                                foldersWithNoteCounts = foldersWithNoteCounts,
                                selectedDrawerItem = currentDrawerItem,
                                pagerState = folderPagerState,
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
                        }

                        if (showSearchRes) {
                            Page(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                topPadding = 12.dp,
                                keyword = textFieldState.text.toString(),
                                notes = searchResults,
                                navigateToNote = { navigateToScreen(Screen.Note(it)) },
                                selectedNotes = selectedNotes,
                                noteItemProperties = noteItemProperties,
                                isSelectionMode = isSelectionMode
                            )
                        } else {
                            HorizontalPager(
                                state = folderPagerState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .nestedScroll(drawerPullConnection),
                                userScrollEnabled = !isSelectionMode,
                                beyondViewportPageCount = 1,
                                key = { index -> pagerTabs.getOrNull(index)?.id ?: index.toString() }
                            ) { pageIndex ->
                                val pageNotes = when (val tab = pagerTabs.getOrNull(pageIndex)) {
                                    DrawerItem.AllNotes, null -> allNotes
                                    DrawerItem.Uncategorized -> uncategorizedNotes
                                    is DrawerItem.Folder -> notesByFolderId[tab.folder.id].orEmpty()
                                    else -> emptyList()
                                }
                                Page(
                                    topPadding = 6.dp,
                                    notes = pageNotes,
                                    navigateToNote = { navigateToScreen(Screen.Note(it)) },
                                    selectedNotes = selectedNotes,
                                    noteItemProperties = noteItemProperties,
                                    isSelectionMode = isSelectionMode
                                )
                            }
                        }
                    }
                }
            }

            // Smart `+` FAB: tap = default format, long-press ~0.55s + slide = choose format
            SmartCreateFab(
                visible = isNotesSection && !isSelectionMode,
                defaultNoteType = editorPaneState.defaultNoteType,
                onCreateNote = { noteType ->
                    val folderId = (currentDrawerItem as? DrawerItem.Folder)?.folder?.id
                    navigateToScreen(
                        Screen.Note(
                            folderId = folderId,
                            noteType = noteType.ordinal
                        )
                    )
                }
            )
        }
    }

    if (showSortSheet) {
        NoteSortOptionBottomSheet(
            oNoteSortType = viewModel.noteSortType,
            onDismissRequest = { showSortSheet = false },
            onSortTypeSelected = { viewModel.setNoteSorting(it) }
        )
    }

    if (showFoldersDialog) {
        val foldersWithNoteCounts by viewModel.foldersWithNoteCounts.collectAsStateWithLifecycle()
        FoldersDialog(
            oFolderId = (currentDrawerItem as? DrawerItem.Folder)?.folder?.id,
            foldersWithNoteCounts = foldersWithNoteCounts,
            onDismissRequest = { showFoldersDialog = false },
            onSelect = { folderId ->
                showFoldersDialog = false
                viewModel.moveNotesToFolder(selectedNotes.toSet(), folderId)
                selectedNotes.clear()
            }
        )
    }
}
