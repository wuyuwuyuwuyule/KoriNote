package org.yangdai.kori.presentation.component.main.todo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt
import kotlinx.coroutines.launch
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.delete
import kori.composeapp.generated.resources.pin
import kori.composeapp.generated.resources.todo_add_action
import kori.composeapp.generated.resources.todo_add_due_date
import kori.composeapp.generated.resources.todo_add_subtask_placeholder
import kori.composeapp.generated.resources.todo_due_date
import kori.composeapp.generated.resources.todo_new_placeholder
import kori.composeapp.generated.resources.todo_note_label
import kori.composeapp.generated.resources.todo_note_placeholder
import kori.composeapp.generated.resources.todo_save_action
import kori.composeapp.generated.resources.todo_subtasks
import kori.composeapp.generated.resources.unpin
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.TodoEntity
import org.yangdai.kori.data.local.entity.TodoSubTask
import org.yangdai.kori.data.local.entity.decodeTodoSubTasks
import org.yangdai.kori.presentation.screen.main.formatFullIsoDate
import org.yangdai.kori.presentation.screen.main.todayLocalDate
import org.yangdai.kori.presentation.theme.rememberPinAccentColor
import kotlin.uuid.Uuid

internal val TodoPinYellow: Color
    @Composable get() = rememberPinAccentColor()

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TodoQuickAddSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    onAddTodo: (
        title: String,
        note: String,
        isPinned: Boolean,
        dueDate: String?,
        subTasks: List<TodoSubTask>
    ) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    fun dismiss() {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        onDismissRequest()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim backdrop (same window -> zero Dialog creation latency)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(durationMillis = 120)),
            exit = fadeOut(animationSpec = tween(durationMillis = 110))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.34f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { dismiss() }
                    )
            )
        }

        // Fast in-window bottom sheet synchronized with IME opening
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 165, easing = FastOutSlowInEasing),
                initialOffsetY = { it }
            ) + fadeIn(animationSpec = tween(durationMillis = 100)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 135, easing = FastOutSlowInEasing),
                targetOffsetY = { it }
            ) + fadeOut(animationSpec = tween(durationMillis = 100))
        ) {
            val titleFocusRequester = remember { FocusRequester() }
            val today = remember { todayLocalDate() }
            val dragOffsetY = remember { Animatable(0f) }
            val dismissThresholdPx = remember(density) { with(density) { 64.dp.toPx() } }

            var title by remember { mutableStateOf("") }
            var note by remember { mutableStateOf("") }
            var isPinned by remember { mutableStateOf(false) }
            var dueDate by remember { mutableStateOf<LocalDate?>(null) }
            var showNoteField by remember { mutableStateOf(false) }
            var showSubTasksSection by remember { mutableStateOf(false) }
            var showDatePicker by remember { mutableStateOf(false) }
            val subTasks = remember { mutableStateListOf<TodoSubTask>() }
            var draftSubTask by remember { mutableStateOf("") }

            BackHandler(enabled = visible && !showDatePicker) {
                dismiss()
            }

            LaunchedEffect(Unit) {
                runCatching { titleFocusRequester.requestFocus() }
                keyboardController?.show()
            }

            fun submit() {
                val trimmedTitle = title.trim()
                if (trimmedTitle.isEmpty()) return
                val finalSubTasks = buildList {
                    addAll(subTasks)
                    val pendingSub = draftSubTask.trim()
                    if (pendingSub.isNotEmpty()) {
                        add(TodoSubTask(id = Uuid.random().toString(), title = pendingSub, isCompleted = false))
                    }
                }
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onAddTodo(
                    trimmedTitle,
                    note.trim(),
                    isPinned,
                    dueDate?.let { formatFullIsoDate(it) },
                    finalSubTasks
                )
                dismiss()
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.ime)
                    .offset { IntOffset(0, dragOffsetY.value.fastRoundToInt().coerceAtLeast(0)) }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets.ime))
                ) {
                    // Drag handle area supporting swipe-down to dismiss
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .draggable(
                                orientation = Orientation.Vertical,
                                state = rememberDraggableState { delta ->
                                    scope.launch {
                                        dragOffsetY.snapTo((dragOffsetY.value + delta).coerceAtLeast(0f))
                                    }
                                },
                                onDragStopped = { velocity ->
                                    if (dragOffsetY.value > dismissThresholdPx || velocity > 900f) {
                                        dismiss()
                                    } else {
                                        scope.launch {
                                            dragOffsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = 0.8f, stiffness = 700f)
                                            )
                                        }
                                    }
                                }
                            )
                            .padding(top = 10.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = MaterialTheme.shapes.extraLarge
                        ) {
                            Box(Modifier.size(width = 32.dp, height = 4.dp))
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 16.dp)
                    ) {
            // Borderless fast title input
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                if (title.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.todo_new_placeholder),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(titleFocusRequester),
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() })
                )
            }

            // Optional due date pill preview
            if (dueDate != null) {
                val chosen = dueDate!!
                Spacer(Modifier.height(6.dp))
                DueDateChip(
                    dueDate = chosen,
                    isCompleted = false,
                    today = today,
                    onClick = { showDatePicker = true },
                    onClear = { dueDate = null }
                )
            }

            // Optional short note input
            AnimatedVisibility(visible = showNoteField) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                stringResource(Res.string.todo_note_placeholder),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                }
            }

            // Optional sub-tasks input section
            AnimatedVisibility(visible = showSubTasksSection) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(10.dp))
                    subTasks.forEachIndexed { index, sub ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = sub.title,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { subTasks.removeAt(index) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (draftSubTask.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.todo_add_subtask_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                )
                            }
                            BasicTextField(
                                value = draftSubTask,
                                onValueChange = { draftSubTask = it },
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val t = draftSubTask.trim()
                                        if (t.isNotEmpty()) {
                                            subTasks.add(
                                                TodoSubTask(
                                                    id = Uuid.random().toString(),
                                                    title = t,
                                                    isCompleted = false
                                                )
                                            )
                                            draftSubTask = ""
                                        }
                                    }
                                )
                            )
                        }
                        if (draftSubTask.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    val t = draftSubTask.trim()
                                    if (t.isNotEmpty()) {
                                        subTasks.add(
                                            TodoSubTask(
                                                id = Uuid.random().toString(),
                                                title = t,
                                                isCompleted = false
                                            )
                                        )
                                        draftSubTask = ""
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(
                thickness = 0.6.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(8.dp))

            // Quick toolbar row: Pin | Due Date | Note | Subtasks --- [Add]
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        isPinned = !isPinned
                    }
                ) {
                    Icon(
                        imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = stringResource(if (isPinned) Res.string.unpin else Res.string.pin),
                        tint = if (isPinned) TodoPinYellow else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(21.dp)
                            .then(if (isPinned) Modifier.rotate(35f) else Modifier)
                    )
                }

                IconButton(
                    onClick = { showDatePicker = true }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Event,
                        contentDescription = stringResource(Res.string.todo_due_date),
                        tint = if (dueDate != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = { showNoteField = !showNoteField }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.StickyNote2,
                        contentDescription = stringResource(Res.string.todo_note_label),
                        tint = if (showNoteField || note.isNotBlank()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = { showSubTasksSection = !showSubTasksSection }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Checklist,
                        contentDescription = stringResource(Res.string.todo_subtasks),
                        tint = if (showSubTasksSection || subTasks.isNotEmpty()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }

                Spacer(Modifier.weight(1f))

                Button(
                    onClick = { submit() },
                    enabled = title.isNotBlank(),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.todo_add_action),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
                    }
                }
            }

            if (showDatePicker) {
                TodoDueDatePickerDialog(
                    initialDate = dueDate,
                    onDismissRequest = { showDatePicker = false },
                    onDateSelected = { picked ->
                        dueDate = picked
                        showDatePicker = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoDetailSheet(
    todo: TodoEntity,
    onDismissRequest: () -> Unit,
    onSave: (
        title: String,
        note: String,
        isPinned: Boolean,
        dueDate: String?,
        subTasks: List<TodoSubTask>,
        isCompleted: Boolean
    ) -> Unit,
    onDelete: (TodoEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val today = remember { todayLocalDate() }

    val initialSubTasks = remember(todo.id, todo.subtasksJson) {
        decodeTodoSubTasks(todo.subtasksJson)
    }

    var title by remember(todo.id) { mutableStateOf(todo.title) }
    var note by remember(todo.id) { mutableStateOf(todo.note) }
    var isPinned by remember(todo.id) { mutableStateOf(todo.isPinned) }
    var isCompleted by remember(todo.id) { mutableStateOf(todo.isCompleted) }
    var dueDate by remember(todo.id) { mutableStateOf(parseTodoDueDate(todo.dueDate)) }
    val subTasks = remember(todo.id) {
        mutableStateListOf<TodoSubTask>().apply { addAll(initialSubTasks) }
    }
    var newSubTaskText by remember(todo.id) { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    fun collectFinalSubTasks(): List<TodoSubTask> = buildList {
        addAll(subTasks.map { it.copy(title = it.title.trim()) }.filter { it.title.isNotEmpty() })
        val pending = newSubTaskText.trim()
        if (pending.isNotEmpty()) {
            add(TodoSubTask(id = Uuid.random().toString(), title = pending, isCompleted = false))
        }
    }

    fun persistIfValid() {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return
        val finalSubs = collectFinalSubTasks()
        val dueIso = dueDate?.let { formatFullIsoDate(it) }
        val changed = trimmedTitle != todo.title ||
            note.trim() != todo.note ||
            isPinned != todo.isPinned ||
            isCompleted != todo.isCompleted ||
            dueIso != todo.dueDate ||
            finalSubs != initialSubTasks
        if (changed) {
            onSave(trimmedTitle, note.trim(), isPinned, dueIso, finalSubs, isCompleted)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            persistIfValid()
            onDismissRequest()
        },
        sheetState = sheetState,
        dragHandle = {
            Surface(
                modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Box(Modifier.size(width = 32.dp, height = 4.dp))
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            // Top bar: Checkbox + Title + Pin + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        isCompleted = !isCompleted
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isCompleted) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isCompleted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 6.dp)
                ) {
                    if (title.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.todo_new_placeholder),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                    }
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            color = if (isCompleted) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        maxLines = 5
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        isPinned = !isPinned
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = stringResource(if (isPinned) Res.string.unpin else Res.string.pin),
                        tint = if (isPinned) TodoPinYellow else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .then(if (isPinned) Modifier.rotate(35f) else Modifier)
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDelete(todo)
                        onDismissRequest()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(Res.string.delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Due date row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (dueDate != null) {
                    DueDateChip(
                        dueDate = dueDate!!,
                        isCompleted = isCompleted,
                        today = today,
                        onClick = { showDatePicker = true },
                        onClear = { dueDate = null }
                    )
                } else {
                    Surface(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Event,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(Res.string.todo_add_due_date),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Short note
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.todo_note_label)) },
                placeholder = { Text(stringResource(Res.string.todo_note_placeholder)) },
                textStyle = MaterialTheme.typography.bodyMedium,
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            Spacer(Modifier.height(16.dp))

            // Sub-tasks header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Checklist,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(Res.string.todo_subtasks),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (subTasks.isNotEmpty()) {
                    val doneCount = subTasks.count { it.isCompleted }
                    Text(
                        text = "$doneCount/${subTasks.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Editable sub-task rows
            subTasks.forEachIndexed { index, sub ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            subTasks[index] = sub.copy(isCompleted = !sub.isCompleted)
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (sub.isCompleted) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Outlined.RadioButtonUnchecked
                            },
                            contentDescription = null,
                            tint = if (sub.isCompleted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    BasicTextField(
                        value = sub.title,
                        onValueChange = { updatedText ->
                            subTasks[index] = sub.copy(title = updatedText)
                        },
                        modifier = Modifier.weight(1f),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = if (sub.isCompleted) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            textDecoration = if (sub.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        maxLines = 2
                    )
                    IconButton(
                        onClick = { subTasks.removeAt(index) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Add new sub-task row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (newSubTaskText.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.todo_add_subtask_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        )
                    }
                    BasicTextField(
                        value = newSubTaskText,
                        onValueChange = { newSubTaskText = it },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                val t = newSubTaskText.trim()
                                if (t.isNotEmpty()) {
                                    subTasks.add(
                                        TodoSubTask(
                                            id = Uuid.random().toString(),
                                            title = t,
                                            isCompleted = false
                                        )
                                    )
                                    newSubTaskText = ""
                                }
                            }
                        )
                    )
                }
                if (newSubTaskText.isNotBlank()) {
                    IconButton(
                        onClick = {
                            val t = newSubTaskText.trim()
                            if (t.isNotEmpty()) {
                                subTasks.add(
                                    TodoSubTask(
                                        id = Uuid.random().toString(),
                                        title = t,
                                        isCompleted = false
                                    )
                                )
                                newSubTaskText = ""
                            }
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = {
                        persistIfValid()
                        onDismissRequest()
                    },
                    enabled = title.isNotBlank(),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.todo_save_action),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        TodoDueDatePickerDialog(
            initialDate = dueDate,
            onDismissRequest = { showDatePicker = false },
            onDateSelected = { picked ->
                dueDate = picked
                showDatePicker = false
            }
        )
    }
}

@Composable
internal fun DueDateChip(
    dueDate: LocalDate,
    isCompleted: Boolean,
    today: LocalDate,
    onClick: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null
) {
    val urgency = remember(dueDate, isCompleted, today) {
        classifyDueDateUrgency(dueDate, isCompleted, today)
    }
    val label = formatTodoDueDateLabel(dueDate, isCompleted, today)

    val containerColor = when (urgency) {
        DueDateUrgency.OVERDUE -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
        DueDateUrgency.TODAY -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        DueDateUrgency.UPCOMING -> MaterialTheme.colorScheme.surfaceContainerHigh
        DueDateUrgency.COMPLETED -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
    }
    val contentColor = when (urgency) {
        DueDateUrgency.OVERDUE -> MaterialTheme.colorScheme.onErrorContainer
        DueDateUrgency.TODAY -> MaterialTheme.colorScheme.onPrimaryContainer
        DueDateUrgency.UPCOMING -> MaterialTheme.colorScheme.onSurfaceVariant
        DueDateUrgency.COMPLETED -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = if (onClick != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick) else Modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Event,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (urgency == DueDateUrgency.OVERDUE || urgency == DueDateUrgency.TODAY) {
                    FontWeight.SemiBold
                } else {
                    FontWeight.Medium
                },
                color = contentColor
            )
            if (onClear != null) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClear),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = contentColor.copy(alpha = 0.8f),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}
