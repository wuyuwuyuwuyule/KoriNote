package org.yangdai.kori.presentation.component.dialog

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.FolderDelete
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kolor.AlphaSlider
import kolor.BrightnessSlider
import kolor.ColorEnvelope
import kolor.HsvColorPicker
import kolor.rememberColorPickerController
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.color_picker
import kori.composeapp.generated.resources.exclude_from_all_hint
import kori.composeapp.generated.resources.exclude_from_all_inherited_hint
import kori.composeapp.generated.resources.exclude_from_all_title
import kori.composeapp.generated.resources.modify
import kori.composeapp.generated.resources.name
import kori.composeapp.generated.resources.parent_folder
import kori.composeapp.generated.resources.parent_folder_has_children_hint
import kori.composeapp.generated.resources.parent_folder_none
import kori.composeapp.generated.resources.pin_folder
import kori.composeapp.generated.resources.unpin_folder
import kotlinx.coroutines.launch
import org.yangdai.kori.presentation.screen.settings.PinColorMode
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.rememberPinAccentColor
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.defaultFolderColor
import org.yangdai.kori.data.local.entity.folderColorOptions
import org.yangdai.kori.presentation.component.HorizontalScrollbar
import org.yangdai.kori.presentation.util.toHexColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedTransitionScope.ModifyFolderDialog(
    folder: FolderEntity?,
    availableParentFolders: List<FolderEntity> = emptyList(),
    hasChildren: Boolean = false,
    modifier: Modifier = Modifier,
    onDismissRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    onConfirm: (FolderEntity) -> Unit
) = AnimatedContent(
    modifier = modifier,
    targetState = folder,
    transitionSpec = { fadeIn() togetherWith fadeOut() }
) { targetState ->
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (targetState != null) {

            Canvas(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { onDismissRequest() } }
            ) {
                drawRect(Color.Black, alpha = 0.6f)
            }

            var isStarred by remember { mutableStateOf(targetState.isStarred) }
            var excludeFromAll by remember(targetState.id, targetState.excludeFromAll) {
                mutableStateOf(targetState.excludeFromAll)
            }
            val textFieldState = rememberTextFieldState(initialText = targetState.name)
            var color by remember { mutableLongStateOf(targetState.colorValue) }
            var selectedParentId by remember(targetState.id, targetState.parentId) {
                mutableStateOf(targetState.parentId?.takeIf { it.isNotBlank() })
            }
            var showParentMenu by remember { mutableStateOf(false) }
            var isError by remember { mutableStateOf(false) }
            LaunchedEffect(textFieldState.text) {
                isError = false
            }
            val custom by remember {
                derivedStateOf {
                    !folderColorOptions.contains(Color(color)) && color != defaultFolderColor
                }
            }

            var showColorPicker by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val focusManager = LocalFocusManager.current
            val haptic = LocalHapticFeedback.current

            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(16.dp)
                    .sizeIn(minWidth = 280.dp, maxWidth = 512.dp)
                    .sharedBounds(
                        sharedContentState = rememberSharedContentState(key = "${targetState.id}-bounds"),
                        animatedVisibilityScope = this@AnimatedContent,
                        clipInOverlayDuringTransition = OverlayClip(DialogShape)
                    )
                    .background(
                        color = AlertDialogDefaults.containerColor,
                        shape = DialogShape
                    )
                    .clip(DialogShape)
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp, top = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(Res.string.modify),
                        style = MaterialTheme.typography.headlineSmallEmphasized
                            .copy(color = AlertDialogDefaults.titleContentColor)
                    )
                    val appConfig = LocalAppConfig.current
                    val pinColor = rememberPinAccentColor()
                    val pinCheckedContentColor = if (appConfig.pinColorMode == PinColorMode.FIXED_GOLD && !appConfig.darkMode) {
                        Color(0xFFD98A00)
                    } else {
                        pinColor
                    }
                    FilledIconToggleButton(
                        checked = isStarred,
                        onCheckedChange = {
                            if (it)
                                haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                            else
                                haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)
                            isStarred = it
                        },
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors = IconButtonDefaults.filledIconToggleButtonColors(
                            checkedContainerColor = pinColor.copy(alpha = 0.22f),
                            checkedContentColor = pinCheckedContentColor
                        )
                    ) {
                        Icon(
                            imageVector = if (isStarred) Icons.Default.PushPin else Icons.Outlined.PushPin,
                            contentDescription = stringResource(
                                if (isStarred) Res.string.unpin_folder else Res.string.pin_folder
                            )
                        )
                    }
                }

                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    state = textFieldState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    isError = isError,
                    onKeyboardAction = { focusManager.clearFocus() },
                    placeholder = { Text(stringResource(Res.string.name)) }
                )
                Box(
                    Modifier.padding(vertical = 8.dp).fillMaxWidth().background(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer
                    )
                ) {
                    val state = rememberLazyListState()
                    LazyRow(
                        state = state,
                        contentPadding = PaddingValues(vertical = 4.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(folderColorOptions.size + 2) {
                            when (it) {
                                0 -> {
                                    OutlinedTextCircle(
                                        selected = color == defaultFolderColor,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            color = defaultFolderColor
                                        }
                                    )
                                }

                                folderColorOptions.size + 1 -> {
                                    OutlinedCustomCircle(
                                        color = if (custom) Color(color) else Color.Black,
                                        selected = custom,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            showColorPicker = true
                                        }
                                    )
                                }

                                else -> {
                                    OutlinedCircle(
                                        color = folderColorOptions[it - 1],
                                        selected = Color(color) == folderColorOptions[it - 1],
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            color = folderColorOptions[it - 1].toArgb().toLong()
                                        }
                                    )
                                }
                            }
                        }
                    }
                    HorizontalScrollbar(
                        state = state,
                        modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    )
                }

                if (hasChildren) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp, top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountTree,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(Res.string.parent_folder_has_children_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (availableParentFolders.isNotEmpty()) {
                    val selectedParent = availableParentFolders.firstOrNull { it.id == selectedParentId }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { showParentMenu = true }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AccountTree,
                                    contentDescription = null,
                                    tint = if (selectedParent != null && selectedParent.colorValue != defaultFolderColor) {
                                        Color(selectedParent.colorValue)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(Res.string.parent_folder),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = selectedParent?.name ?: stringResource(Res.string.parent_folder_none),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showParentMenu,
                            onDismissRequest = { showParentMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(Res.string.parent_folder_none),
                                        fontWeight = if (selectedParentId == null) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                trailingIcon = if (selectedParentId == null) {
                                    { Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    selectedParentId = null
                                    showParentMenu = false
                                }
                            )
                            availableParentFolders.forEach { candidate ->
                                val isPicked = candidate.id == selectedParentId
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Circle,
                                            contentDescription = null,
                                            tint = if (candidate.colorValue != defaultFolderColor) {
                                                Color(candidate.colorValue)
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            modifier = Modifier.size(10.dp)
                                        )
                                    },
                                    text = {
                                        Text(
                                            text = candidate.name,
                                            fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = if (isPicked) {
                                        { Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                    } else null,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        selectedParentId = candidate.id
                                        showParentMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                val selectedParentForExclusion = if (!hasChildren) {
                    availableParentFolders.firstOrNull { it.id == selectedParentId }
                } else {
                    null
                }
                val isInheritedExcluded = selectedParentForExclusion?.excludeFromAll == true
                val effectiveExcluded = isInheritedExcluded || excludeFromAll

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(enabled = !isInheritedExcluded) {
                            val next = !excludeFromAll
                            haptic.performHapticFeedback(
                                if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                            )
                            excludeFromAll = next
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (effectiveExcluded) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = null,
                            tint = if (effectiveExcluded) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(Res.string.exclude_from_all_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    if (isInheritedExcluded) Res.string.exclude_from_all_inherited_hint
                                    else Res.string.exclude_from_all_hint
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = effectiveExcluded,
                            enabled = !isInheritedExcluded,
                            onCheckedChange = { checked ->
                                haptic.performHapticFeedback(
                                    if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                                )
                                excludeFromAll = checked
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (targetState.id.isNotEmpty())
                        IconButton(
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            shape = IconButtonDefaults.smallSquareShape,
                            onClick = onDeleteRequest,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderDelete,
                                contentDescription = null
                            )
                        }
                    else Spacer(Modifier.size(48.dp))

                    Row {
                        DismissButton(onDismissRequest)
                        Spacer(Modifier.width(8.dp))
                        val haptic = LocalHapticFeedback.current
                        ConfirmButton {
                            if (textFieldState.text.isBlank()) {
                                isError = true
                                return@ConfirmButton
                            }

                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)

                            onConfirm(
                                FolderEntity(
                                    id = targetState.id,
                                    name = textFieldState.text.toString(),
                                    colorValue = color,
                                    isStarred = isStarred,
                                    createdAt = targetState.createdAt,
                                    sortOrder = targetState.sortOrder,
                                    parentId = if (hasChildren) null else selectedParentId,
                                    excludeFromAll = excludeFromAll
                                )
                            )
                        }
                    }
                }
            }

            if (showColorPicker) {
                ColorPickerBottomSheet(
                    oColor = if (custom) Color(color) else Color.White,
                    sheetState = bottomSheetState,
                    onDismissRequest = { showColorPicker = false }
                ) {
                    color = it.toLong()
                    scope.launch { bottomSheetState.hide() }.invokeOnCompletion {
                        if (!bottomSheetState.isVisible) {
                            showColorPicker = false
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutlinedCircle(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) = OutlinedIconButton(
    border = if (selected) BorderStroke(2.dp, color) else null,
    onClick = onClick
) {
    Icon(
        modifier = Modifier.size(IconButtonDefaults.extraLargeIconSize),
        imageVector = Icons.Default.Circle,
        contentDescription = null,
        tint = color
    )
}

@Composable
private fun OutlinedCustomCircle(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) = OutlinedIconButton(
    border = if (selected) BorderStroke(2.dp, color) else null,
    onClick = onClick
) {
    Icon(
        modifier = Modifier.size(IconButtonDefaults.extraLargeIconSize),
        imageVector = Icons.Default.Circle,
        contentDescription = null,
        tint = color
    )
    Icon(
        imageVector = Icons.Outlined.Colorize,
        contentDescription = null
    )
}

@Composable
private fun OutlinedTextCircle(
    selected: Boolean,
    onClick: () -> Unit
) = OutlinedIconButton(
    border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    onClick = onClick
) {
    Icon(
        modifier = Modifier.size(IconButtonDefaults.extraLargeIconSize),
        imageVector = Icons.Default.Circle,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary
    )
    Text("A", color = MaterialTheme.colorScheme.onPrimary)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorPickerBottomSheet(
    oColor: Color,
    sheetState: SheetState,
    onDismissRequest: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var color by remember { mutableStateOf(oColor) }
    val controller = rememberColorPickerController().apply {
        wheelColor = MaterialTheme.colorScheme.outlineVariant
    }

    ModalBottomSheet(
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = {
            Box(Modifier.fillMaxWidth()) {
                Text(
                    modifier = Modifier.padding(start = 16.dp).align(Alignment.CenterStart),
                    style = MaterialTheme.typography.titleLarge,
                    text = stringResource(Res.string.color_picker)
                )
                Text(
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Light,
                    text = color.toArgb().toHexColor(),
                    color = color
                )
                val haptic = LocalHapticFeedback.current
                FilledIconButton(
                    modifier = Modifier.padding(end = 4.dp, top = 4.dp)
                        .align(Alignment.CenterEnd)
                        .minimumInteractiveComponentSize()
                        .size(
                            IconButtonDefaults.extraSmallContainerSize(
                                IconButtonDefaults.IconButtonWidthOption.Uniform
                            )
                        ),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onConfirm(color.toArgb())
                    }
                ) {
                    Icon(
                        Icons.Default.Done,
                        contentDescription = null,
                        modifier = Modifier.size(IconButtonDefaults.extraSmallIconSize)
                    )
                }
            }
        },
        onDismissRequest = onDismissRequest
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            HsvColorPicker(
                modifier = Modifier.fillMaxWidth(0.7f).height(320.dp),
                controller = controller,
                onColorChanged = { colorEnvelope: ColorEnvelope ->
                    color = colorEnvelope.color // ARGB color value.
                },
                initialColor = oColor
            )

            AlphaSlider(
                modifier = Modifier.fillMaxWidth(0.75f).height(32.dp),
                borderRadius = 16.dp,
                borderSize = 0.dp,
                borderColor = Color.Transparent,
                wheelColor = MaterialTheme.colorScheme.outlineVariant,
                controller = controller,
                initialColor = oColor
            )

            BrightnessSlider(
                modifier = Modifier.padding(bottom = 8.dp).fillMaxWidth(0.75f).height(32.dp),
                borderRadius = 16.dp,
                borderSize = 0.dp,
                borderColor = Color.Transparent,
                wheelColor = MaterialTheme.colorScheme.outlineVariant,
                controller = controller,
                initialColor = oColor
            )
        }
    }
}