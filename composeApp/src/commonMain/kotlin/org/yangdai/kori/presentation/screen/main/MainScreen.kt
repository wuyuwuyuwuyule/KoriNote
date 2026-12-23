package org.yangdai.kori.presentation.screen.main

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.cancel
import kori.composeapp.generated.resources.confirm
import kori.composeapp.generated.resources.deleting_a_folder_will_also_delete_all_the_notes_it_contains_and_they_cannot_be_restored_do_you_want_to_continue
import kori.composeapp.generated.resources.name
import kori.composeapp.generated.resources.new_folder
import kori.composeapp.generated.resources.new_subfolder
import kori.composeapp.generated.resources.open_navigation_drawer
import kori.composeapp.generated.resources.rename
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.presentation.component.TooltipIconButton
import org.yangdai.kori.presentation.component.dialog.DeleteParentFolderDialog
import org.yangdai.kori.presentation.component.dialog.WarningDialog
import org.yangdai.kori.presentation.component.main.AdaptiveNavigationDrawerLayout
import org.yangdai.kori.presentation.component.main.DrawerState
import org.yangdai.kori.presentation.component.main.MainScreenContent
import org.yangdai.kori.presentation.component.main.NavigationDrawerContent
import org.yangdai.kori.presentation.component.main.rememberInteractiveDrawerState
import org.yangdai.kori.presentation.navigation.Screen
import org.yangdai.kori.presentation.util.AppLockManager
import org.yangdai.kori.presentation.util.rememberIsScreenWidthExpanded

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    navigateToScreen: (Screen) -> Unit
) {
    val scope = rememberCoroutineScope()
    val isWideScreen = rememberIsScreenWidthExpanded()
    val drawerState = rememberInteractiveDrawerState(initialValue = DrawerValue.Closed)

    // Persistent drawer/folder state stored in MainViewModel (prevents reset on back navigation)
    val currentDrawerItem by viewModel.currentDrawerItem.collectAsStateWithLifecycle()

    val foldersWithNoteCounts by viewModel.foldersWithNoteCounts.collectAsStateWithLifecycle()
    val folderHierarchy by viewModel.folderHierarchy.collectAsStateWithLifecycle()
    val selectedSubFolderByParent by viewModel.selectedSubFolderByParent.collectAsStateWithLifecycle()
    val allNotesCount by viewModel.activeNotesCount.collectAsStateWithLifecycle()
    val uncategorizedNotesCount by viewModel.uncategorizedNotesCount.collectAsStateWithLifecycle()
    val activeTodosCount by viewModel.activeTodosCount.collectAsStateWithLifecycle()
    val trashNotesCount by viewModel.trashNotesCount.collectAsStateWithLifecycle()
    val isAppProtected by viewModel.isAppProtected.collectAsStateWithLifecycle()
    val cloudSyncConfig by viewModel.cloudSyncConfig.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var creatingSubFolderParent by remember { mutableStateOf<FolderEntity?>(null) }
    var renamingFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var deletingFolder by remember { mutableStateOf<FolderEntity?>(null) }

    AdaptiveNavigationDrawerLayout(
        showPermanentDrawer = isWideScreen,
        drawerState = drawerState,
        drawerContent = {
            NavigationDrawerContent(
                drawerState = DrawerState(
                    allNotesCount = allNotesCount,
                    uncategorizedNotesCount = uncategorizedNotesCount,
                    activeTodosCount = activeTodosCount,
                    trashNotesCount = trashNotesCount,
                    foldersWithNoteCounts = foldersWithNoteCounts,
                    folderHierarchy = folderHierarchy,
                    selectedSubFolderByParent = selectedSubFolderByParent,
                    selectedItem = currentDrawerItem,
                    isAppProtected = isAppProtected,
                    isCloudSyncSupported = viewModel.isCloudSyncSupported,
                    cloudSyncConfig = cloudSyncConfig,
                    cloudSyncState = cloudSyncState
                ),
                showCloseButton = !isWideScreen,
                onCloseClick = { scope.launch { drawerState.close() } },
                onCreateFolderClick = {
                    showNewFolderDialog = true
                },
                onCreateSubFolderClick = { parentFolder ->
                    creatingSubFolderParent = parentFolder
                },
                onMoveFolderToTopLevel = { folder ->
                    viewModel.moveFolderToTopLevel(folder)
                },
                onTogglePinFolder = { folder ->
                    viewModel.toggleFolderPin(folder)
                },
                onToggleExcludeFromAll = { folder ->
                    viewModel.toggleFolderExcludeFromAll(folder)
                },
                onRenameFolder = { folder ->
                    renamingFolder = folder
                },
                onDeleteFolder = { folder ->
                    deletingFolder = folder
                },
                onSyncNowClick = {
                    viewModel.syncCloudNow()
                },
                onOpenSyncSettings = {
                    scope.launch { drawerState.close() }
                    viewModel.openSettingsSection(4)
                    navigateToScreen(Screen.Settings)
                },
                navigateToScreen = {
                    scope.launch { drawerState.close() }
                    navigateToScreen(it)
                },
                onLockClick = {
                    scope.launch { drawerState.close() }
                    AppLockManager.lock()
                },
                onItemClick = { item ->
                    scope.launch { drawerState.close() }
                    viewModel.selectDrawerItem(item)
                },
                onTopFolderClick = { folder ->
                    scope.launch { drawerState.close() }
                    viewModel.selectTopFolderFromDrawer(folder)
                },
                onSubFolderClick = { _, child ->
                    scope.launch { drawerState.close() }
                    viewModel.selectDrawerItem(
                        org.yangdai.kori.presentation.component.main.DrawerItem.Folder(child)
                    )
                }
            )
        }
    ) {
        MainScreenContent(
            viewModel = viewModel,
            currentDrawerItem = currentDrawerItem,
            drawerState = drawerState,
            onSelectDrawerItem = { viewModel.selectDrawerItem(it) },
            navigateToScreen = navigateToScreen,
            navigationIcon = {
                if (!isWideScreen) {
                    TooltipIconButton(
                        hint = stringResource(Res.string.open_navigation_drawer),
                        colors = IconButtonDefaults.iconButtonVibrantColors(),
                        icon = Icons.Default.Menu,
                        onClick = {
                            scope.launch {
                                drawerState.open()
                            }
                        }
                    )
                }
            }
        )
    }

    if (showNewFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text(stringResource(Res.string.new_folder)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(Res.string.name)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.createFolder(name)
                        showNewFolderDialog = false
                    }
                ) {
                    Text(stringResource(Res.string.confirm))
                }
            }
        )
    }

    renamingFolder?.let { folder ->
        var name by remember(folder.id) { mutableStateOf(folder.name) }
        AlertDialog(
            onDismissRequest = { renamingFolder = null },
            title = { Text(stringResource(Res.string.rename)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(Res.string.name)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = { renamingFolder = null }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.updateFolder(folder.copy(name = name.trim()))
                        renamingFolder = null
                    }
                ) {
                    Text(stringResource(Res.string.confirm))
                }
            }
        )
    }

    creatingSubFolderParent?.let { parent ->
        var name by remember(parent.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creatingSubFolderParent = null },
            title = { Text("${stringResource(Res.string.new_subfolder)} · ${parent.name}") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(Res.string.name)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = { creatingSubFolderParent = null }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.createFolder(name = name, parentId = parent.id)
                        creatingSubFolderParent = null
                    }
                ) {
                    Text(stringResource(Res.string.confirm))
                }
            }
        )
    }

    deletingFolder?.let { folder ->
        val childCount = folderHierarchy.firstOrNull { it.folder.id == folder.id }?.children?.size ?: 0
        if (childCount > 0) {
            DeleteParentFolderDialog(
                folder = folder,
                childCount = childCount,
                onDismissRequest = { deletingFolder = null },
                onConfirm = { mode ->
                    viewModel.deleteParentFolder(folder.id, mode)
                    deletingFolder = null
                }
            )
        } else {
            WarningDialog(
                message = stringResource(Res.string.deleting_a_folder_will_also_delete_all_the_notes_it_contains_and_they_cannot_be_restored_do_you_want_to_continue),
                onDismissRequest = { deletingFolder = null },
                onConfirm = {
                    viewModel.deleteFolder(folder)
                    deletingFolder = null
                }
            )
        }
    }
}
