package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.no_notes
import kori.composeapp.generated.resources.no_search_results
import kori.composeapp.generated.resources.pinned
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.presentation.component.StaggeredGridScrollbar
import org.yangdai.kori.presentation.component.main.card.NoteCardUiModel
import org.yangdai.kori.presentation.component.main.card.NoteItem
import org.yangdai.kori.presentation.component.main.card.NoteItemProperties
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.scaledMotionDuration

@Immutable
data class ImmutableList<out T>(
    val items: List<T> = emptyList()
) : List<T> by items

@Stable
class NoteSelectionState {
    private val _selectedIds = mutableStateSetOf<String>()

    val isSelectionMode: Boolean by derivedStateOf { _selectedIds.isNotEmpty() }
    val selectedCount: Int get() = _selectedIds.size

    fun isSelected(noteId: String): Boolean = noteId in _selectedIds

    fun toggle(noteId: String) {
        if (!_selectedIds.remove(noteId)) {
            _selectedIds.add(noteId)
        }
    }

    fun select(noteId: String) {
        _selectedIds.add(noteId)
    }

    fun clear() {
        if (_selectedIds.isNotEmpty()) {
            _selectedIds.clear()
        }
    }

    fun snapshot(): Set<String> = _selectedIds.toSet()

    fun allIn(ids: Set<String>): Boolean =
        _selectedIds.isNotEmpty() && _selectedIds.all { it in ids }
}

@Composable
fun Page(
    notes: ImmutableList<NoteCardUiModel>,
    noteItemProperties: NoteItemProperties,
    isSelectionMode: Boolean,
    selectionState: NoteSelectionState,
    modifier: Modifier = Modifier,
    topPadding: Dp = 12.dp,
    keyword: String = "",
    isFiltered: Boolean = keyword.isNotBlank(),
    navigateToNote: (String) -> Unit = { _ -> },
    onPrefetchNote: (String) -> Unit = { _ -> }
) = Box(modifier = modifier.fillMaxSize()) {

    val state = rememberLazyStaggeredGridState()
    val scope = rememberCoroutineScope()
    val showScrollToTopButton by remember {
        derivedStateOf {
            state.firstVisibleItemIndex > 0 && state.lastScrolledBackward
        }
    }
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val appConfig = LocalAppConfig.current
    val motionStyle = appConfig.motionStyle
    val motionSpeed = appConfig.motionSpeed

    AnimatedContent(
        targetState = notes.isEmpty(),
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (motionStyle.smoothEmptyTransition) {
                val easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                val enterDur = scaledMotionDuration(200, motionSpeed)
                val exitDur = scaledMotionDuration(140, motionSpeed)
                (fadeIn(tween(enterDur, easing = easing)) + scaleIn(
                    initialScale = 0.97f,
                    animationSpec = tween(enterDur, easing = easing)
                )) togetherWith fadeOut(tween(exitDur))
            } else {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            }
        },
        label = "notesEmptyTransition"
    ) { isEmpty ->
        if (isEmpty) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp, vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isFiltered) Icons.Default.Search else Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = stringResource(
                            if (isFiltered) Res.string.no_search_results else Res.string.no_notes
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(minSize = 360.dp),
                    modifier = Modifier.fillMaxSize(),
                    state = state,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = topPadding,
                        end = 16.dp,
                        bottom = 88.dp + bottomPadding
                    ),
                    verticalItemSpacing = 10.dp,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        notes.items,
                        key = { "${it.id}_${if (it.isPinned) 1 else 0}" },
                        contentType = { it.noteType }
                    ) { note ->
                        NoteItem(
                            keyword = keyword,
                            note = note,
                            noteItemProperties = noteItemProperties,
                            isSelected = selectionState.isSelected(note.id),
                            isSelectionMode = isSelectionMode,
                            onClick = {
                                if (selectionState.isSelectionMode) {
                                    // 在多选模式下，点击切换选中状态
                                    selectionState.toggle(note.id)
                                } else {
                                    // 正常导航到笔记详情
                                    navigateToNote(note.id)
                                }
                            },
                            onLongClick = {
                                // 长按进入多选模式
                                if (!selectionState.isSelectionMode) {
                                    selectionState.select(note.id)
                                }
                            },
                            onPressStart = {
                                if (!selectionState.isSelectionMode) {
                                    onPrefetchNote(note.id)
                                }
                            }
                        )
                    }
                }

                val pinnedLabel = stringResource(Res.string.pinned)
                StaggeredGridScrollbar(
                    state = state,
                    totalItemCount = notes.size,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = topPadding, bottom = 16.dp + bottomPadding),
                    bubbleLabelForIndex = { index ->
                        val item = notes.getOrNull(index) ?: return@StaggeredGridScrollbar null
                        if (item.isPinned) {
                            pinnedLabel
                        } else if (noteItemProperties.showCreatedTime) {
                            item.createdYearMonthLabel
                        } else {
                            item.updatedYearMonthLabel
                        }
                    }
                )
            }
        }
    }

    AnimatedVisibility(
        visible = showScrollToTopButton && notes.isNotEmpty(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = 16.dp)
    ) {
        OutlinedIconButton(
            modifier = Modifier.size(IconButtonDefaults.extraSmallContainerSize(widthOption = IconButtonDefaults.IconButtonWidthOption.Uniform)),
            colors = IconButtonDefaults.outlinedIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            onClick = {
                scope.launch {
                    state.animateScrollToItem(0)
                }
            }
        ) {
            Icon(
                Icons.Default.VerticalAlignTop,
                contentDescription = "Scroll to top",
                modifier = Modifier.size(IconButtonDefaults.extraSmallIconSize)
            )
        }
    }
}
