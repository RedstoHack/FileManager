package file.manager.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import file.manager.app.AppSettings
import file.manager.app.AppViewModel
import file.manager.app.Archives
import file.manager.app.Cat
import file.manager.app.DateFmt
import file.manager.app.FileItem
import file.manager.app.FileTypes
import file.manager.app.Place
import file.manager.app.PlaceKind
import file.manager.app.R
import file.manager.app.Screen
import file.manager.app.SortBy
import file.manager.app.formatSize
import file.manager.app.visibleItems

private sealed interface BrowserDialog {
    data object NewFolder : BrowserDialog
    data object NewFile : BrowserDialog
    data class Rename(val item: FileItem) : BrowserDialog
    data class Delete(val items: List<FileItem>) : BrowserDialog
    data class Menu(val items: List<FileItem>) : BrowserDialog
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BrowserPane(
    vm: AppViewModel,
    settings: AppSettings,
    hasAccess: Boolean,
    requestAccess: () -> Unit,
    onMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val place = vm.place
    val isTv = LocalIsTv.current
    val animScale = LocalAnimScale.current
    val del = LocalDeleteColor.current
    val visible = remember(vm.items, settings.showHidden, settings.sortBy, settings.sortAsc, settings.foldersFirst, vm.query) {
        visibleItems(vm.items, settings, vm.query)
    }
    var searchOpen by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var moreView by remember { mutableIntStateOf(0) }
    var fabMenu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<BrowserDialog?>(null) }
    val selecting = vm.selection.isNotEmpty()
    val selectedItems = vm.items.filter { it.path in vm.selection }
    val isArchive = place?.kind == PlaceKind.ARCHIVE
    val readOnly = isArchive || (place?.kind == PlaceKind.SYSTEM && !settings.rootEnabled)
    val needsAccess = place != null && (place.kind == PlaceKind.INTERNAL || place.kind == PlaceKind.REMOVABLE) && !hasAccess
    val thumbsOn = settings.thumbnails && place != null && (place.kind == PlaceKind.INTERNAL || place.kind == PlaceKind.REMOVABLE)
    val canCreate = !readOnly && !needsAccess && place != null

    fun askDelete(list: List<FileItem>) {
        if (settings.confirmDelete) dialog = BrowserDialog.Delete(list) else vm.delete(list)
    }

    /** Selects the item (keeping any existing selection) and opens the actions menu for the whole selection. */
    fun openMenuFor(item: FileItem, always: Boolean) {
        val sel = vm.selection + item.path
        if (item.path !in vm.selection) vm.toggleSelect(item)
        if (always || settings.menuOnSelect) dialog = BrowserDialog.Menu(vm.items.filter { it.path in sel })
    }

    BackHandler(enabled = selecting || searchOpen || vm.canGoUp) {
        when {
            selecting -> vm.clearSelection()
            searchOpen -> {
                searchOpen = false
                vm.query = ""
            }
            else -> vm.navigateUp()
        }
    }

    Column(modifier) {
        // ---------- top bar ----------
        TopAppBar(
            title = {
                val title = when {
                    selecting -> stringResource(R.string.selected_count, vm.selection.size)
                    place == null -> stringResource(R.string.app_name)
                    vm.path.trimEnd('/') == place.root.trimEnd('/') -> placeName(place)
                    else -> vm.path.trimEnd('/').substringAfterLast('/')
                }
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            navigationIcon = {
                if (selecting) {
                    IconButton(onClick = vm::clearSelection) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel))
                    }
                } else {
                    Row {
                        if (onMenu != null) {
                            IconButton(onClick = onMenu) {
                                Icon(Icons.Filled.Menu, contentDescription = stringResource(R.string.menu))
                            }
                        }
                        IconButton(onClick = vm::navigateUp, enabled = vm.canGoUp) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.go_up))
                        }
                    }
                }
            },
            actions = {
                if (selecting) {
                    IconButton(onClick = { vm.copyItems(selectedItems, cut = false) }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy))
                    }
                    IconButton(enabled = !readOnly, onClick = { vm.copyItems(selectedItems, cut = true) }) {
                        Icon(Icons.Filled.ContentCut, contentDescription = stringResource(R.string.cut))
                    }
                    IconButton(enabled = !readOnly, onClick = { askDelete(selectedItems) }) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = if (readOnly) Color.Unspecified else del)
                    }
                    Box {
                        IconButton(onClick = { moreMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more))
                        }
                        DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.select_all)) },
                                leadingIcon = { Icon(Icons.Filled.SelectAll, null) },
                                onClick = {
                                    moreMenu = false
                                    vm.selectAll(visible)
                                },
                            )
                            if (!readOnly) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.add_to_archive)) },
                                    leadingIcon = { Icon(Icons.Filled.FolderZip, null) },
                                    onClick = {
                                        moreMenu = false
                                        vm.requestCreateArchive(selectedItems)
                                    },
                                )
                            }
                            if (selectedItems.size == 1) {
                                val one = selectedItems[0]
                                if (!readOnly) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rename)) },
                                        leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) },
                                        onClick = {
                                            moreMenu = false
                                            dialog = BrowserDialog.Rename(one)
                                        },
                                    )
                                }
                                if (!one.isDir) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.share)) },
                                        leadingIcon = { Icon(Icons.Filled.Share, null) },
                                        onClick = {
                                            moreMenu = false
                                            vm.share(one)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.properties)) },
                                    leadingIcon = { Icon(Icons.Filled.Info, null) },
                                    onClick = {
                                        moreMenu = false
                                        vm.showProps(one)
                                    },
                                )
                            }
                        }
                    }
                } else {
                    IconButton(onClick = {
                        searchOpen = !searchOpen
                        if (!searchOpen) vm.query = ""
                    }) { Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search)) }
                    Box {
                        IconButton(onClick = { moreMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more))
                        }
                        DropdownMenu(
                            expanded = moreMenu,
                            onDismissRequest = {
                                moreMenu = false
                                moreView = 0
                            },
                        ) {
                            if (moreView == 1) {
                                SortBy.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(sortLabel(s))) },
                                        leadingIcon = { if (settings.sortBy == s) Icon(Icons.Filled.Check, null) },
                                        onClick = {
                                            moreMenu = false
                                            moreView = 0
                                            vm.settingsRepo.update { it.copy(sortBy = s) }
                                        },
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sort_desc)) },
                                    leadingIcon = { if (!settings.sortAsc) Icon(Icons.Filled.Check, null) },
                                    onClick = {
                                        moreMenu = false
                                        moreView = 0
                                        vm.settingsRepo.update { it.copy(sortAsc = !it.sortAsc) }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.folders_first)) },
                                    leadingIcon = { if (settings.foldersFirst) Icon(Icons.Filled.Check, null) },
                                    onClick = {
                                        moreMenu = false
                                        moreView = 0
                                        vm.settingsRepo.update { it.copy(foldersFirst = !it.foldersFirst) }
                                    },
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (settings.gridView) R.string.view_list else R.string.view_grid)) },
                                    leadingIcon = {
                                        Icon(if (settings.gridView) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView, null)
                                    },
                                    onClick = {
                                        moreMenu = false
                                        vm.settingsRepo.update { it.copy(gridView = !it.gridView) }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sort_by)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, null) },
                                    onClick = { moreView = 1 },
                                )
                                if (canCreate) {
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.new_folder)) },
                                        leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null) },
                                        onClick = {
                                            moreMenu = false
                                            dialog = BrowserDialog.NewFolder
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.new_file)) },
                                        leadingIcon = { Icon(Icons.Filled.NoteAdd, null) },
                                        onClick = {
                                            moreMenu = false
                                            dialog = BrowserDialog.NewFile
                                        },
                                    )
                                    HorizontalDivider()
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.show_hidden)) },
                                    leadingIcon = {
                                        if (settings.showHidden) Icon(Icons.Filled.Check, null) else Icon(Icons.Filled.Visibility, null)
                                    },
                                    onClick = {
                                        moreMenu = false
                                        vm.settingsRepo.update { it.copy(showHidden = !it.showHidden) }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.refresh)) },
                                    leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                                    onClick = {
                                        moreMenu = false
                                        vm.refresh()
                                    },
                                )
                                if (place?.kind == PlaceKind.SYSTEM && settings.rootEnabled) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.remount_rw)) },
                                        leadingIcon = { Icon(Icons.Filled.Info, null) },
                                        onClick = {
                                            moreMenu = false
                                            vm.remountRw()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = panelColor(),
                scrolledContainerColor = panelColor(),
            ),
        )

        if (searchOpen) {
            OutlinedTextField(
                value = vm.query,
                onValueChange = { vm.query = it },
                singleLine = true,
                label = { Text(stringResource(R.string.search)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        if (place != null) {
            Surface(color = panelColor(), contentColor = MaterialTheme.colorScheme.onSurface) {
                Breadcrumbs(place, vm.path) { vm.navigate(it) }
            }
        }
        if (vm.loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            Spacer(Modifier.height(4.dp))
        }

        if (readOnly && !needsAccess && place?.kind == PlaceKind.SYSTEM) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.readonly_banner),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.screen = Screen.SETTINGS }) { Text(stringResource(R.string.settings)) }
                }
            }
        }

        // ---------- content ----------
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val bottomPad = if (settings.showFab && canCreate) 88.dp else 4.dp
            when {
                needsAccess -> CenterMessage(
                    title = stringResource(R.string.access_required_title),
                    text = stringResource(R.string.access_required_text) + "\n\n" + stringResource(R.string.access_tv_hint),
                    action = stringResource(R.string.grant_access),
                    onAction = requestAccess,
                )
                vm.error != null -> CenterMessage(
                    title = stringResource(R.string.error_title),
                    text = if (vm.errorDenied) stringResource(R.string.err_no_access, vm.path) else vm.error ?: "",
                    action = stringResource(R.string.retry),
                    onAction = vm::refresh,
                )
                visible.isEmpty() && !vm.loading -> CenterMessage(
                    title = stringResource(if (vm.query.isNotBlank()) R.string.no_matches else R.string.folder_empty),
                    text = "",
                    action = null,
                    onAction = {},
                )
                settings.gridView -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(settings.gridSize.dp),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = bottomPad),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    gridItems(visible, key = { it.path }) { item ->
                        val itemAnim = if (animScale > 0f) {
                            Modifier.animateItem(
                                fadeInSpec = animSpec(animScale, 250),
                                placementSpec = animSpec(animScale, 250),
                                fadeOutSpec = animSpec(animScale, 150),
                            )
                        } else {
                            Modifier
                        }
                        FileCell(
                            item = item,
                            selected = item.path in vm.selection,
                            settings = settings,
                            thumbs = thumbsOn,
                            showMore = isTv && !selecting,
                            onClick = { if (selecting) vm.toggleSelect(item) else vm.openItem(item) },
                            onIcon = { vm.toggleSelect(item) },
                            onLong = { openMenuFor(item, always = false) },
                            onMore = { openMenuFor(item, always = true) },
                            modifier = itemAnim,
                        )
                    }
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = bottomPad),
                ) {
                    items(visible, key = { it.path }) { item ->
                        val itemAnim = if (animScale > 0f) {
                            Modifier.animateItem(
                                fadeInSpec = animSpec(animScale, 250),
                                placementSpec = animSpec(animScale, 250),
                                fadeOutSpec = animSpec(animScale, 150),
                            )
                        } else {
                            Modifier
                        }
                        FileRow(
                            item = item,
                            selected = item.path in vm.selection,
                            settings = settings,
                            thumbs = thumbsOn,
                            showMore = isTv && !selecting,
                            onClick = { if (selecting) vm.toggleSelect(item) else vm.openItem(item) },
                            onIcon = { vm.toggleSelect(item) },
                            onLong = { openMenuFor(item, always = false) },
                            onMore = { openMenuFor(item, always = true) },
                            modifier = itemAnim,
                        )
                    }
                }
            }

            if (settings.showFab && canCreate && !selecting) {
                Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                    FloatingActionButton(onClick = { fabMenu = true }) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.fab_create))
                    }
                    DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.new_folder)) },
                            leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null) },
                            onClick = {
                                fabMenu = false
                                dialog = BrowserDialog.NewFolder
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.new_file)) },
                            leadingIcon = { Icon(Icons.Filled.NoteAdd, null) },
                            onClick = {
                                fabMenu = false
                                dialog = BrowserDialog.NewFile
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.new_archive)) },
                            leadingIcon = { Icon(Icons.Filled.FolderZip, null) },
                            onClick = {
                                fabMenu = false
                                if (selectedItems.isEmpty()) vm.say(R.string.select_files_first) else vm.requestCreateArchive(selectedItems)
                            },
                        )
                    }
                }
            }
        }

        // ---------- paste bar ----------
        vm.clipboard?.let { cb ->
            Surface(
                color = panelColor(),
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (cb.cut) Icons.Filled.ContentCut else Icons.Filled.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.clipboard_items, cb.items.size), modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::cancelClipboard) { Text(stringResource(R.string.cancel)) }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = vm::paste, enabled = canCreate) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.paste))
                    }
                }
            }
        }
    }

    // ---------- dialogs ----------
    when (val d = dialog) {
        null -> {}
        BrowserDialog.NewFolder -> TextInputDialog(
            title = stringResource(R.string.new_folder),
            label = stringResource(R.string.folder_name),
            initial = "",
            confirm = stringResource(R.string.create),
            onDismiss = { dialog = null },
            onConfirm = {
                dialog = null
                vm.newFolder(it)
            },
        )
        BrowserDialog.NewFile -> TextInputDialog(
            title = stringResource(R.string.new_file),
            label = stringResource(R.string.file_name),
            initial = "",
            confirm = stringResource(R.string.create),
            onDismiss = { dialog = null },
            onConfirm = {
                dialog = null
                vm.newFile(it)
            },
        )
        is BrowserDialog.Rename -> TextInputDialog(
            title = stringResource(R.string.rename),
            label = stringResource(R.string.new_name),
            initial = d.item.name,
            confirm = stringResource(R.string.rename),
            selectBaseName = !d.item.isDir,
            onDismiss = { dialog = null },
            onConfirm = {
                dialog = null
                vm.rename(d.item, it)
            },
        )
        is BrowserDialog.Delete -> ConfirmDialog(
            title = stringResource(R.string.delete),
            text = if (d.items.size == 1) stringResource(R.string.delete_one, d.items[0].name)
            else stringResource(R.string.delete_many, d.items.size),
            confirm = stringResource(R.string.delete),
            confirmColor = del,
            onDismiss = { dialog = null },
            onConfirm = {
                dialog = null
                vm.delete(d.items)
            },
        )
        is BrowserDialog.Menu -> {
            val list = d.items
            val actions = buildList {
                if (list.size == 1) {
                    val item = list[0]
                    add(MenuAction(Icons.Filled.OpenInNew, stringResource(R.string.open)) { vm.openItem(item) })
                    if (!item.isDir) {
                        add(MenuAction(Icons.Filled.OpenInNew, stringResource(R.string.open_with)) { vm.openWith(item) })
                        val kind = FileTypes.category(item)
                        if (kind == Cat.IMAGE || kind == Cat.VIDEO || kind == Cat.AUDIO) {
                            add(MenuAction(Icons.Filled.Image, stringResource(R.string.open_builtin)) { vm.openBuiltin(item) })
                        }
                        add(MenuAction(Icons.Filled.Description, stringResource(R.string.open_as_text)) { vm.openAsText(item) })
                        add(MenuAction(Icons.Filled.Share, stringResource(R.string.share)) { vm.share(item) })
                    }
                    if (Archives.isArchive(item.name)) {
                        if (Archives.canBrowse(item.name)) {
                            add(MenuAction(Icons.Filled.FolderZip, stringResource(R.string.browse_archive)) { vm.browseArchive(item) })
                        }
                        if (!readOnly) {
                            add(MenuAction(Icons.Filled.FolderZip, stringResource(R.string.extract_here)) { vm.extractArchive(item, toFolder = false) })
                            add(MenuAction(Icons.Filled.FolderZip, stringResource(R.string.extract_to_folder)) { vm.extractArchive(item, toFolder = true) })
                        }
                    }
                } else {
                    add(MenuAction(Icons.Filled.SelectAll, stringResource(R.string.select_all)) { vm.selectAll(visible) })
                }
                if (!readOnly) {
                    add(MenuAction(Icons.Filled.FolderZip, stringResource(R.string.add_to_archive)) { vm.requestCreateArchive(list) })
                }
                add(MenuAction(Icons.Filled.ContentCopy, stringResource(R.string.copy)) { vm.copyItems(list, cut = false) })
                if (!readOnly) {
                    add(MenuAction(Icons.Filled.ContentCut, stringResource(R.string.cut)) { vm.copyItems(list, cut = true) })
                    if (list.size == 1) {
                        add(MenuAction(Icons.Filled.DriveFileRenameOutline, stringResource(R.string.rename)) { dialog = BrowserDialog.Rename(list[0]) })
                    }
                    add(MenuAction(Icons.Filled.Delete, stringResource(R.string.delete), del) { askDelete(list) })
                }
                if (list.size == 1) {
                    add(MenuAction(Icons.Filled.Info, stringResource(R.string.properties)) { vm.showProps(list[0]) })
                }
            }
            val title = if (list.size == 1) list[0].name else stringResource(R.string.selected_count, list.size)
            ItemMenuDialog(title, actions) { dialog = null }
        }
    }
}

private fun sortLabel(s: SortBy): Int = when (s) {
    SortBy.NAME -> R.string.sort_name
    SortBy.SIZE -> R.string.sort_size
    SortBy.DATE -> R.string.sort_date
    SortBy.TYPE -> R.string.sort_type
}

@Composable
private fun CenterMessage(title: String, text: String, action: String?, onAction: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (text.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun Breadcrumbs(place: Place, path: String, onNavigate: (String) -> Unit) {
    val root = place.root.trimEnd('/')
    val rel = path.removePrefix(root).split('/').filter { it.isNotEmpty() }
    val scroll = rememberScrollState()
    LaunchedEffect(path) {
        delay(60)
        scroll.scrollTo(scroll.maxValue)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crumb(placeName(place), last = rel.isEmpty()) { onNavigate(place.root) }
        var acc = root
        rel.forEachIndexed { index, seg ->
            acc = "$acc/$seg"
            val target = acc
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Crumb(seg, last = index == rel.lastIndex) { onNavigate(target) }
        }
    }
}

@Composable
private fun Crumb(text: String, last: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Text(
        text,
        maxLines = 1,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (last) FontWeight.Bold else FontWeight.Normal,
        color = if (last) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .tvFocus(shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

@Composable
private fun subtitle(item: FileItem): String {
    if (item.denied) return stringResource(R.string.access_denied)
    val parts = ArrayList<String>(2)
    if (!item.isDir) parts.add(formatSize(item.size))
    val d = DateFmt.format(item.modified)
    if (d.isNotEmpty()) parts.add(d)
    return parts.joinToString("  •  ")
}

/** Glyph drawn on top of well-known folders (Download, DCIM, Music ...). */
private fun folderGlyph(name: String): ImageVector? = when (name) {
    "Android" -> Icons.Filled.Android
    "DCIM", "Camera" -> Icons.Filled.CameraAlt
    "Documents" -> Icons.Filled.Work
    "Download", "Downloads" -> Icons.Filled.Download
    "Movies" -> Icons.Filled.Movie
    "Music" -> Icons.Filled.Headphones
    "Pictures" -> Icons.Filled.Image
    "Ringtones" -> Icons.Filled.RingVolume
    "Alarms" -> Icons.Filled.Alarm
    "Notifications" -> Icons.Filled.Notifications
    "Podcasts" -> Icons.Filled.Podcasts
    "Audiobooks" -> Icons.Filled.Book
    "Recordings" -> Icons.Filled.Mic
    else -> null
}

@Composable
fun FileIcon(
    item: FileItem,
    selected: Boolean,
    settings: AppSettings,
    modifier: Modifier = Modifier,
    thumbs: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val cat = remember(item.name, item.isDir) { FileTypes.category(item) }
    val folderColor = if (settings.folderColor != 0) Color(settings.folderColor) else scheme.primary
    val tint: Color
    val icon: ImageVector
    when (cat) {
        Cat.FOLDER -> { tint = folderColor; icon = Icons.Filled.Folder }
        Cat.IMAGE -> { tint = Color(0xFF43A047); icon = Icons.Filled.Image }
        Cat.VIDEO -> { tint = Color(0xFFE53935); icon = Icons.Filled.Movie }
        Cat.AUDIO -> { tint = Color(0xFF8E24AA); icon = Icons.Filled.AudioFile }
        Cat.ARCHIVE -> { tint = Color(0xFFFB8C00); icon = Icons.Filled.FolderZip }
        Cat.APK -> { tint = Color(0xFF3DDC84); icon = Icons.Filled.Android }
        Cat.PDF -> { tint = Color(0xFFD32F2F); icon = Icons.Filled.PictureAsPdf }
        Cat.DOC -> { tint = Color(0xFF2F6BE0); icon = Icons.Filled.Description }
        Cat.SHEET -> { tint = Color(0xFF1E8E57); icon = Icons.Filled.TableChart }
        Cat.SLIDES -> { tint = Color(0xFFD9472B); icon = Icons.Filled.Slideshow }
        Cat.CODE -> { tint = Color(0xFF546E7A); icon = Icons.Filled.Code }
        Cat.OTHER -> { tint = scheme.onSurfaceVariant; icon = Icons.Filled.InsertDriveFile }
    }
    var thumbShown by remember(item.path) { mutableStateOf(false) }
    val wantThumb = thumbs && (cat == Cat.IMAGE || cat == Cat.VIDEO || cat == Cat.APK || cat == Cat.AUDIO)
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!(wantThumb && thumbShown)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.fillMaxSize(0.62f))
            if (cat == Cat.FOLDER && settings.folderIcons) {
                val glyph = folderGlyph(item.name)
                if (glyph != null) {
                    Icon(
                        glyph,
                        contentDescription = null,
                        tint = if (folderColor.luminance() > 0.5f) Color.Black else Color.White,
                        modifier = Modifier
                            .fillMaxSize(0.26f)
                            .graphicsLayer { translationY = size.height * 0.45f },
                    )
                }
            }
        }
        if (wantThumb) MediaThumbnail(item, cat) { shown -> thumbShown = shown }
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(scheme.primary.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.onPrimary)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    item: FileItem,
    selected: Boolean,
    settings: AppSettings,
    thumbs: Boolean,
    showMore: Boolean,
    onClick: () -> Unit,
    onIcon: () -> Unit,
    onLong: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val target = if (selected) MaterialTheme.colorScheme.primaryContainer else cardColor()
    val bg by animateColorAsState(target, animSpec(LocalAnimScale.current, 180), label = "rowBg")
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .tvFocus(shape)
            .clip(shape)
            .background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // tapping the icon selects the item; the rest of the row opens it
        FileIcon(
            item, selected, settings,
            Modifier
                .size(44.dp)
                .pointerInput(item.path) {
                    detectTapGestures(onTap = { onIcon() }, onLongPress = { onLong() })
                },
            thumbs,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            // long names simply continue on the next line
            Text(item.name, style = MaterialTheme.typography.bodyLarge)
            val sub = subtitle(item)
            if (sub.isNotEmpty()) {
                Text(
                    sub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.denied) LocalDeleteColor.current else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showMore) {
            IconButton(onClick = onMore) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileCell(
    item: FileItem,
    selected: Boolean,
    settings: AppSettings,
    thumbs: Boolean,
    showMore: Boolean,
    onClick: () -> Unit,
    onIcon: () -> Unit,
    onLong: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val target = if (selected) MaterialTheme.colorScheme.primaryContainer else cardColor()
    val bg by animateColorAsState(target, animSpec(LocalAnimScale.current, 180), label = "cellBg")
    Column(
        modifier
            .padding(4.dp)
            .tvFocus(shape)
            .clip(shape)
            .background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FileIcon(
            item, selected, settings,
            Modifier
                .size(56.dp)
                .pointerInput(item.path) {
                    detectTapGestures(onTap = { onIcon() }, onLongPress = { onLong() })
                },
            thumbs,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            item.name,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
        )
        if (showMore) {
            IconButton(onClick = onMore, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more), modifier = Modifier.size(18.dp))
            }
        }
    }
}
