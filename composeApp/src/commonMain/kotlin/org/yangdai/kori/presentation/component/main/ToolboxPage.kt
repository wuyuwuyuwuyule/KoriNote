package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.outlined.ArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kfile.PlatformFile
import kfile.PlatformFilePicker
import kfile.path
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.add_sample_note
import kori.composeapp.generated.resources.edit_local_file
import kori.composeapp.generated.resources.markdown
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.currentPlatformInfo
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.isDesktop
import org.yangdai.kori.presentation.navigation.Screen

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolboxPage(
    navigateToScreen: (Screen) -> Unit,
    addSampleNote: (NoteType) -> Unit,
    recentFiles: List<String> = emptyList()
) {

    var showFilePickerDialog by remember { mutableStateOf(false) }
    var showDropTarget by remember { mutableStateOf(false) }
    val degrees by animateFloatAsState(if (showDropTarget) 90f else 0f)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp).padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Spacer(Modifier.height(16.dp))

            ListItem(
                modifier = Modifier.padding(bottom = 8.dp).clip(CardDefaults.shape),
                colors = ListItemDefaults.colors(containerColor = CardDefaults.elevatedCardColors().containerColor),
                headlineContent = { Text(stringResource(Res.string.add_sample_note)) },
                trailingContent = {
                    FilledTonalButton(
                        onClick = { addSampleNote(NoteType.MARKDOWN) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.NoteAdd,
                            modifier = Modifier.size(18.dp),
                            contentDescription = null
                        )
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(Res.string.markdown))
                    }
                }
            )

            Column(
                modifier = Modifier.padding(bottom = 8.dp).clip(CardDefaults.shape)
                    .background(CardDefaults.elevatedCardColors().containerColor)
            ) {
                ListItem(
                    onClick = { showFilePickerDialog = true },
                    colors = ListItemDefaults.colors(containerColor = CardDefaults.elevatedCardColors().containerColor),
                    content = { Text(stringResource(Res.string.edit_local_file)) },
                    trailingContent = {
                        if (currentPlatformInfo.isDesktop())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VerticalDivider(Modifier.height(40.dp).padding(end = 8.dp))
                                IconButton(onClick = { showDropTarget = !showDropTarget }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowRight,
                                        modifier = Modifier.rotate(degrees),
                                        contentDescription = null
                                    )
                                }
                            }
                        else
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowRight,
                                contentDescription = null
                            )
                    }
                )
                // 显示最近访问的文件
                if (recentFiles.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(bottom = 8.dp))
                    recentFiles.forEach { item ->
                        // 解析存储的格式："路径 | 文件名"
                        val parts = item.split(" | ")
                        val path = parts.firstOrNull() ?: item
                        val fileName =
                            parts.lastOrNull()?.substringAfterLast('/')?.substringAfterLast('\\')
                                ?: item
                        ListItem(
                            modifier = Modifier.padding(bottom = 4.dp, start = 8.dp, end = 8.dp)
                                .clip(MaterialTheme.shapes.small),
                            onClick = { navigateToScreen(Screen.File(path)) },
                            content = {
                                Text(
                                    fileName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            trailingContent = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null
                                )
                            }
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }

            AnimatedVisibility(showDropTarget) {
                DropTarget { navigateToScreen(Screen.File(it.path)) }
            }

            WidgetListItem()

            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }

    if (showFilePickerDialog) {
        PlatformFilePicker { pickedFile ->
            showFilePickerDialog = false
            pickedFile?.let { navigateToScreen(Screen.File(it.path)) }
        }
    }
}

@Composable
expect fun DropTarget(onFilePicked: (PlatformFile) -> Unit)

@Composable
expect fun WidgetListItem()