package org.yangdai.kori.presentation.screen.folders

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.deleting_a_folder_will_also_delete_all_the_notes_it_contains_and_they_cannot_be_restored_do_you_want_to_continue
import kori.composeapp.generated.resources.drag_to_reorder_hint
import kori.composeapp.generated.resources.folders
import kori.composeapp.generated.resources.note_count
import kori.composeapp.generated.resources.pin_folder
import kori.composeapp.generated.resources.sort_by
import kori.composeapp.generated.resources.unpin_folder
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.yangdai.kori.data.local.dao.FolderDao
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.defaultFolderColor
import org.yangdai.kori.presentation.component.LazyListCapsuleScrollbar
import org.yangdai.kori.presentation.component.PlatformStyleTopAppBar
import org.yangdai.kori.presentation.component.PlatformStyleTopAppBarNavigationIcon
import org.yangdai.kori.presentation.component.PlatformStyleTopAppBarTitle
import org.yangdai.kori.presentation.component.TooltipIconButton
import org.yangdai.kori.presentation.component.dialog.FolderSortOptionBottomSheet
import org.yangdai.kori.presentation.component.dialog.ModifyFolderDialog
import org.yangdai.kori.presentation.component.dialog.WarningDialog
import org.yangdai.kori.presentation.component.rememberPlatformStyleTopAppBarState
import kotlin.uuid.Uuid

private val FolderPinYellow = Color(0xFFF5A623)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FoldersScreen(
    viewModel: FoldersViewModel = koinViewModel(),
    navigateUp: () -> Unit
) {
    val persistedFolders by viewModel.folders.collectAsStateWithLifecycle()
    var localFolders by remember { mutableStateOf(persistedFolders) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(persistedFolders, draggingId) {
        if (draggingId == null) {
            localFolders = persistedFolders
        }
    }

    var showSortDialog by rememberSaveable { mutableStateOf(false) }
    val topAppBarState = rememberPlatformStyleTopAppBarState()

    var selectedFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var deletingFolder by remember { mutableStateOf<FolderEntity?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swapThresholdPx = with(density) { 64.dp.toPx() }

    SharedTransitionLayout(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.nestedScroll(topAppBarState.scrollBehavior.nestedScrollConnection),
            topBar = {
                PlatformStyleTopAppBar(
                    state = topAppBarState,
                    modifier = Modifier.pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            scope.launch {
                                listState.animateScrollToItem(0)
                            }
                        })
                    },
                    title = { PlatformStyleTopAppBarTitle(stringResource(Res.string.folders)) },
                    navigationIcon = { PlatformStyleTopAppBarNavigationIcon(navigateUp) },
                    actions = {
                        TooltipIconButton(
                            hint = stringResource(Res.string.sort_by),
                            icon = Icons.Default.SortByAlpha,
                            onClick = { showSortDialog = true },
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors()
                        .copy(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                )
            },
            floatingActionButton = {
                AnimatedVisibility(
                    selectedFolder == null,
                    enter = EnterTransition.None,
                    exit = ExitTransition.None
                ) {
                    FloatingActionButton(
                        modifier = Modifier.sharedBounds(
                            sharedContentState = rememberSharedContentState(key = "-bounds"),
                            animatedVisibilityScope = this,
                            clipInOverlayDuringTransition = OverlayClip(FloatingActionButtonDefaults.shape)
                        ),
                        onClick = { selectedFolder = FolderEntity() }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CreateNewFolder,
                            contentDescription = null
                        )
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) { innerPadding ->

            val layoutDirection = LocalLayoutDirection.current

            Box(
                Modifier
                    .padding(top = innerPadding.calculateTopPadding())
                    .fillMaxSize()
                    .background(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                    )
                    .padding(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        end = innerPadding.calculateEndPadding(layoutDirection)
                    )
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        top = 12.dp,
                        start = 16.dp,
                        end = 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (localFolders.size > 1) {
                        item(key = "reorder_hint") {
                            Text(
                                text = stringResource(Res.string.drag_to_reorder_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }

                    itemsIndexed(
                        items = localFolders,
                        key = { _, item -> item.folder.id }
                    ) { _, item ->
                        val isDragging = draggingId == item.folder.id
                        FolderItem(
                            modifier = Modifier
                                .then(if (!isDragging) Modifier.animateItem() else Modifier)
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationY = dragOffsetY
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                    }
                                },
                            folderWithNoteCount = item,
                            visible = selectedFolder != item.folder,
                            isDragging = isDragging,
                            onClick = { selectedFolder = item.folder },
                            onTogglePin = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                viewModel.toggleFolderPin(item.folder)
                            },
                            dragHandleModifier = Modifier.pointerInput(item.folder.id) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggingId = item.folder.id
                                        dragOffsetY = 0f
                                    },
                                    onDragEnd = {
                                        val orderedIds = localFolders.map { it.folder.id }
                                        draggingId = null
                                        dragOffsetY = 0f
                                        viewModel.reorderFolders(orderedIds)
                                    },
                                    onDragCancel = {
                                        draggingId = null
                                        dragOffsetY = 0f
                                        localFolders = persistedFolders
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetY += dragAmount
                                        val currentIdx = localFolders.indexOfFirst { it.folder.id == item.folder.id }
                                        if (currentIdx == -1) return@detectVerticalDragGestures
                                        val currentPinned = localFolders[currentIdx].folder.isStarred

                                        if (dragOffsetY > swapThresholdPx && currentIdx < localFolders.lastIndex) {
                                            val nextPinned = localFolders[currentIdx + 1].folder.isStarred
                                            if (currentPinned == nextPinned) {
                                                val mutable = localFolders.toMutableList()
                                                val moved = mutable.removeAt(currentIdx)
                                                mutable.add(currentIdx + 1, moved)
                                                localFolders = mutable
                                                dragOffsetY -= swapThresholdPx
                                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            }
                                        } else if (dragOffsetY < -swapThresholdPx && currentIdx > 0) {
                                            val prevPinned = localFolders[currentIdx - 1].folder.isStarred
                                            if (currentPinned == prevPinned) {
                                                val mutable = localFolders.toMutableList()
                                                val moved = mutable.removeAt(currentIdx)
                                                mutable.add(currentIdx - 1, moved)
                                                localFolders = mutable
                                                dragOffsetY += swapThresholdPx
                                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            }
                                        }
                                    }
                                )
                            }
                        )
                    }
                }

                LazyListCapsuleScrollbar(
                    state = listState,
                    totalItemCount = displayedFolders.size,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = 12.dp, bottom = innerPadding.calculateBottomPadding() + 16.dp),
                    bubbleLabelForIndex = { idx ->
                        displayedFolders.getOrNull(idx)?.folder?.name?.take(10)
                    }
                )
            }
        }

        BackHandler(selectedFolder != null) {
            selectedFolder = null
        }

        ModifyFolderDialog(
            folder = selectedFolder,
            onDismissRequest = { selectedFolder = null },
            onDeleteRequest = {
                deletingFolder = selectedFolder
                selectedFolder = null
            },
            onConfirm = {
                if (it.id.isEmpty()) viewModel.createFolder(it.copy(id = Uuid.random().toString()))
                else viewModel.updateFolder(it)
                selectedFolder = null
            }
        )

        if (deletingFolder != null) {
            WarningDialog(
                message = stringResource(Res.string.deleting_a_folder_will_also_delete_all_the_notes_it_contains_and_they_cannot_be_restored_do_you_want_to_continue),
                onDismissRequest = { deletingFolder = null },
                onConfirm = { viewModel.deleteFolder(deletingFolder!!) }
            )
        }

        if (showSortDialog) {
            FolderSortOptionBottomSheet(
                oFolderSortType = viewModel.folderSortType,
                onDismissRequest = { showSortDialog = false },
                onSortTypeSelected = { viewModel.setFolderSorting(it) }
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.FolderItem(
    modifier: Modifier = Modifier,
    folderWithNoteCount: FolderDao.FolderWithNoteCount,
    visible: Boolean,
    isDragging: Boolean = false,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    dragHandleModifier: Modifier = Modifier
) = AnimatedVisibility(
    modifier = modifier,
    visible = visible,
    enter = fadeIn() + scaleIn(),
    exit = fadeOut() + scaleOut()
) {
    val folder = folderWithNoteCount.folder
    val folderColor = if (folder.colorValue != defaultFolderColor)
        Color(folder.colorValue)
    else MaterialTheme.colorScheme.primary

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .sharedBounds(
                sharedContentState = rememberSharedContentState(key = "${folder.id}-bounds"),
                animatedVisibilityScope = this,
                clipInOverlayDuringTransition = OverlayClip(CardDefaults.elevatedShape)
            ),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = if (isDragging) 8.dp else 1.dp
        ),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(folderColor.copy(alpha = if (isDragging) 0.16f else 0.08f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = folderColor,
                modifier = Modifier.size(34.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = pluralStringResource(
                        Res.plurals.note_count,
                        folderWithNoteCount.noteCount,
                        folderWithNoteCount.noteCount
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (folder.isStarred) Icons.Default.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(
                        if (folder.isStarred) Res.string.unpin_folder else Res.string.pin_folder
                    ),
                    tint = if (folder.isStarred) FolderPinYellow else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(if (folder.isStarred) 42f else 0f)
                )
            }

            Box(
                modifier = dragHandleModifier
                    .padding(4.dp)
                    .size(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DragHandle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
