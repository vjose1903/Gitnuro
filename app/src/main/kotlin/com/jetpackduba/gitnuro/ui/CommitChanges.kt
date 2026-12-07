package com.jetpackduba.gitnuro.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.draggable
import com.jetpackduba.gitnuro.LocalTabFocusRequester
import com.jetpackduba.gitnuro.compose.rememberInTab
import com.jetpackduba.gitnuro.domain.extensions.fileName
import com.jetpackduba.gitnuro.domain.extensions.filePath
import com.jetpackduba.gitnuro.domain.extensions.parentDirectoryPath
import com.jetpackduba.gitnuro.domain.models.Commit
import com.jetpackduba.gitnuro.domain.models.DiffSelected
import com.jetpackduba.gitnuro.domain.models.Identity
import com.jetpackduba.gitnuro.extensions.handMouseClickable
import com.jetpackduba.gitnuro.extensions.icon
import com.jetpackduba.gitnuro.extensions.iconColor
import com.jetpackduba.gitnuro.extensions.toSmartSystemString
import com.jetpackduba.gitnuro.repositoryopen.CommitChangesAction
import com.jetpackduba.gitnuro.repositoryopen.CommitChangesState
import com.jetpackduba.gitnuro.repositoryopen.RepositoryOpenViewModel
import com.jetpackduba.gitnuro.theme.onBackgroundSecondary
import com.jetpackduba.gitnuro.theme.secondarySurface
import com.jetpackduba.gitnuro.theme.deleteFile
import com.jetpackduba.gitnuro.theme.addFile
import com.jetpackduba.gitnuro.theme.conflictFile
import com.jetpackduba.gitnuro.ui.components.*
import com.jetpackduba.gitnuro.ui.context_menu.ContextMenuElement
import com.jetpackduba.gitnuro.ui.context_menu.committedChangesEntriesContextMenuItems
import com.jetpackduba.gitnuro.ui.tree_files.TreeItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import org.eclipse.jgit.diff.DiffEntry

@Composable
fun CommitChanges(
    viewModel: RepositoryOpenViewModel,
    commitChangesState: CommitChangesState,
    onBlame: (String) -> Unit,
    onHistory: (String) -> Unit,
) {
    val diffSelected by viewModel
        .diffSelected
        .filterIsInstance<DiffSelected.CommitedChanges>()
        .collectAsState(null)

    CommitChangesView(
        diffSelected = diffSelected,
        commitChangesState = commitChangesState,
        onBlame = onBlame,
        onHistory = onHistory,
        onOpenFileInFolder = { viewModel.openFileInFolder(it) },
        onDiffSelected = {
            viewModel.onAction(CommitChangesAction.SelectEntry(it))
        },
        onSearchFilterToggled = { visible ->
            viewModel.onAction(CommitChangesAction.SearchFilterToggle(visible))
        },
        onSearchFocused = {
            viewModel.onAction(CommitChangesAction.AddSearchToCloseables)
        },
        onSearchFilterChanged = { filter ->
            viewModel.onAction(CommitChangesAction.SearchFilterChanged(filter))
        },
        onDirectoryClicked = { viewModel.onAction(CommitChangesAction.TreeDirectoryToggle(it.fullPath)) },
        onAlternateShowAsTree = { viewModel.onAction(CommitChangesAction.ToggleShowAsTree) },
    )
}

@Composable
private fun CommitChangesView(
    commitChangesState: CommitChangesState,
    diffSelected: DiffSelected.CommitedChanges?,
    onBlame: (String) -> Unit,
    onHistory: (String) -> Unit,
    onOpenFileInFolder: (String) -> Unit,
    onDiffSelected: (DiffEntry) -> Unit,
    onSearchFilterToggled: (Boolean) -> Unit,
    onSearchFocused: () -> Unit,
    onSearchFilterChanged: (TextFieldValue) -> Unit,
    onDirectoryClicked: (TreeItem.Dir) -> Unit,
    onAlternateShowAsTree: () -> Unit,
) {
    val commit = commitChangesState.commit

    val showSearch = commitChangesState.showSearch
    val showAsTree = commitChangesState.showAsTree

    // TODO Is this needed?
    var searchFilter by remember(commitChangesState.searchFilter, showSearch, commitChangesState) {
        mutableStateOf(commitChangesState.searchFilter)
    }

    val changesListScroll = rememberInTab("commitChangesChangesScroll", commitChangesState.commit) {
        LazyListState()
    }

    val textScroll = rememberInTab("commitChangesTextScroll", commitChangesState.commit) {
        ScrollState(0)
    }

    Column(
        modifier = Modifier
            .padding(end = 8.dp, bottom = 8.dp)
            .fillMaxSize(),
    ) {
        MessageAuthorFooter(
            commit,
            textScroll,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .padding(bottom = 4.dp)
                .fillMaxWidth()
                .weight(1f, fill = true)
                .background(MaterialTheme.colors.background)
        ) {
            val changeTypes = commitChangesState.changes.map { it.changeType }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChangeCounter(changeTypes.count { it == org.eclipse.jgit.diff.DiffEntry.ChangeType.MODIFY || it == org.eclipse.jgit.diff.DiffEntry.ChangeType.RENAME || it == org.eclipse.jgit.diff.DiffEntry.ChangeType.COPY }, "modified", MaterialTheme.colors.conflictFile)
                ChangeCounter(changeTypes.count { it == org.eclipse.jgit.diff.DiffEntry.ChangeType.ADD }, "added", MaterialTheme.colors.addFile)
                ChangeCounter(changeTypes.count { it == org.eclipse.jgit.diff.DiffEntry.ChangeType.DELETE }, "deleted", MaterialTheme.colors.deleteFile)
            }

            FilesChangedHeader(
                title = "Files changed",
                showAsTree = showAsTree,
                showSearch = showSearch,
                onAlternateShowAsTree = onAlternateShowAsTree,
                searchFilter = searchFilter,
                onSearchFocused = onSearchFocused,
                onSearchFilterToggled = onSearchFilterToggled,
                onSearchFilterChanged = onSearchFilterChanged,
                showActionForSelected = false,
            )

            if (commitChangesState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (commitChangesState.showAsTree) {
                TreeCommitLogChanges(
                    diffSelected = diffSelected,
                    changesListScroll = changesListScroll,
                    treeItems = if (showSearch && searchFilter.text.isNotBlank()) {
                        commitChangesState.changesTreeFiltered
                    } else {
                        commitChangesState.changesTree
                    },
                    onDiffSelected = onDiffSelected,
                    onGenerateContextMenu = { diffEntry ->
                        committedChangesEntriesContextMenuItems(
                            diffEntry,
                            onBlame = { onBlame(diffEntry.filePath) },
                            onHistory = { onHistory(diffEntry.filePath) },
                            onOpenFileInFolder = { onOpenFileInFolder(diffEntry.parentDirectoryPath) },
                        )
                    },
                    onDirectoryClicked = onDirectoryClicked,
                )
            } else {
                ListCommitLogChanges(
                    diffSelected = diffSelected,
                    changesListScroll = changesListScroll,
                    diffEntries = if (showSearch && searchFilter.text.isNotBlank()) {
                        commitChangesState.changesFiltered
                    } else {
                        commitChangesState.changes
                    },
                    onDiffSelected = onDiffSelected,
                    onGenerateContextMenu = { diffEntry ->
                        committedChangesEntriesContextMenuItems(
                            diffEntry,
                            onBlame = { onBlame(diffEntry.filePath) },
                            onHistory = { onHistory(diffEntry.filePath) },
                            onOpenFileInFolder = { onOpenFileInFolder(diffEntry.parentDirectoryPath) },
                        )
                    }
                )
            }
        }

    }
}

@Composable
private fun MessageAuthorFooter(
    commit: Commit,
    textScroll: ScrollState,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colors.surface),
    ) {
        val clipboard = LocalClipboardManager.current
        var copied by remember(commit.hash) { mutableStateOf(false) }

        Row(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 8.dp, bottom = 2.dp),
        ) {
            Text(
                text = "commit: ",
                style = MaterialTheme.typography.caption,
                color = MaterialTheme.colors.onBackgroundSecondary,
            )
            Text(
                text = if (copied) "copied!" else commit.shortHash,
                style = MaterialTheme.typography.caption,
                color = MaterialTheme.colors.primary,
                modifier = Modifier.handMouseClickable {
                    clipboard.setText(AnnotatedString(commit.hash))
                    copied = true
                },
            )
        }

        LaunchedEffect(copied) {
            if (copied) {
                kotlinx.coroutines.delay(1200)
                copied = false
            }
        }

        var messageHeight by remember { mutableStateOf(240f) }
        val density = androidx.compose.ui.platform.LocalDensity.current.density

        SelectionContainer {
            Text(
                text = commit.message,
                style = MaterialTheme.typography.body1.copy(lineHeight = 24.sp),
                color = MaterialTheme.colors.onBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(messageHeight.dp)
                    .verticalScroll(textScroll)
                    .padding(12.dp),
            )
        }

        // Drag handle on the edge shared with the author section to resize the message area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .pointerHoverIcon(resizePointerIconNorth)
                .draggable(
                    state = androidx.compose.foundation.gestures.rememberDraggableState { delta ->
                        messageHeight = (messageHeight + delta / density).coerceIn(80f, 800f)
                    },
                    orientation = androidx.compose.foundation.gestures.Orientation.Vertical,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colors.onBackground.copy(alpha = 0.25f))
            )
        }

        CommitFooter(
            shortHash = commit.shortHash,
            hash = commit.hash,
            date = commit.date,
            author = commit.author,
            parents = commit.parentsHashes,
        )
    }
}

@Composable
fun CommitFooter(
    shortHash: String,
    hash: String,
    date: Long,
    author: Identity,
    parents: List<String> = emptyList(),
) {
    var copied by remember(hash) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .background(MaterialTheme.colors.secondarySurface),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AvatarImage(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .size(40.dp),
            personIdent = author,
        )

        Column(
            modifier = Modifier
                .fillMaxSize(),
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TooltipText(
                    text = author.name.orEmpty(),
                    maxLines = 1,
                    style = MaterialTheme.typography.body2,
                    tooltipTitle = author.email.orEmpty(),
                    modifier = Modifier.weight(1f, fill = false),
                )

                Spacer(modifier = Modifier.weight(1f, fill = true))

                if (parents.isNotEmpty()) {
                    Text(
                        text = "parent: " + parents.joinToString(", ") { it.take(7) },
                        style = MaterialTheme.typography.caption,
                        color = MaterialTheme.colors.onBackgroundSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = shortHash,
                    color = MaterialTheme.colors.onBackgroundSecondary,
                    maxLines = 1,
                    style = MaterialTheme.typography.body2,
                    modifier = Modifier.handMouseClickable {
                        scope.launch {
                            clipboard.setText(AnnotatedString(hash))
                            copied = true
                            delay(2000) // 2s
                            copied = false
                        }
                    }
                )

                if (copied) {
                    Text(
                        text = "Copied!",
                        color = MaterialTheme.colors.primaryVariant,
                        maxLines = 1,
                        style = MaterialTheme.typography.caption,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }


                Spacer(modifier = Modifier.weight(1f, fill = true))

                val smartDate = date.toSmartSystemString(
                    allowRelative = true,
                    showTime = true,
                )

                val smartDateTooltip = date.toSmartSystemString(
                    allowRelative = false,
                    showTime = true,
                )

                TooltipText(
                    text = smartDate,
                    color = MaterialTheme.colors.onBackgroundSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.body2,
                    tooltipTitle = smartDateTooltip,
                )
            }
        }
    }
}

@Composable
fun ListCommitLogChanges(
    diffEntries: List<DiffEntry>,
    diffSelected: DiffSelected.CommitedChanges?,
    changesListScroll: LazyListState,
    onDiffSelected: (DiffEntry) -> Unit,
    onGenerateContextMenu: (DiffEntry) -> List<ContextMenuElement>,
) {
    ScrollableLazyColumn(
        modifier = Modifier
            .fillMaxSize(),
        state = changesListScroll,
    ) {
        items(items = diffEntries) { diffEntry ->
            FileEntry(
                icon = diffEntry.icon,
                iconColor = diffEntry.iconColor,
                parentDirectoryPath = diffEntry.parentDirectoryPath,
                fileName = diffEntry.fileName,
                isSelected = diffSelected?.items?.any { it.diffEntry == diffEntry} ?: false,
                onClick = { onDiffSelected(diffEntry) },
                onDoubleClick = {},
                onGenerateContextMenu = { onGenerateContextMenu(diffEntry) },
                trailingAction = null,
            )
        }
    }
}

@Composable
fun TreeCommitLogChanges(
    treeItems: List<TreeItem<DiffEntry>>,
    diffSelected: DiffSelected.CommitedChanges?,
    changesListScroll: LazyListState,
    onDiffSelected: (DiffEntry) -> Unit,
    onDirectoryClicked: (TreeItem.Dir) -> Unit,
    onGenerateContextMenu: (DiffEntry) -> List<ContextMenuElement>,
) {
    ScrollableLazyColumn(
        modifier = Modifier
            .fillMaxSize(),
        state = changesListScroll,
    ) {
        items(items = treeItems) { entry ->
            CommitTreeItemEntry(
                entry = entry,
                isSelected = entry is TreeItem.File &&
                        diffSelected?.items?.any { it.diffEntry == entry.data } ?: false,
                onFileClick = { onDiffSelected(it) },
                onDirectoryClick = { onDirectoryClicked(it) },
                onGenerateContextMenu = onGenerateContextMenu,
                onGenerateDirectoryContextMenu = { emptyList() },
            )
        }
    }
}


@Composable
private fun CommitTreeItemEntry(
    entry: TreeItem<DiffEntry>,
    isSelected: Boolean,
    onFileClick: (DiffEntry) -> Unit,
    onDirectoryClick: (TreeItem.Dir) -> Unit,
    onGenerateContextMenu: (DiffEntry) -> List<ContextMenuElement>,
    onGenerateDirectoryContextMenu: (TreeItem.Dir) -> List<ContextMenuElement>,
) {
    when (entry) {
        is TreeItem.File -> CommitFileEntry(
            fileEntry = entry,
            isSelected = isSelected,
            onClick = { onFileClick(entry.data) },
            onGenerateContextMenu = onGenerateContextMenu,
        )

        is TreeItem.Dir -> DirectoryEntry(
            dirName = entry.displayName,
            isExpanded = entry.isExpanded,
            onClick = { onDirectoryClick(entry) },
            depth = entry.depth,
            onGenerateContextMenu = { onGenerateDirectoryContextMenu(entry) },
        )
    }
}

@Composable
private fun CommitFileEntry(
    fileEntry: TreeItem.File<DiffEntry>,
    isSelected: Boolean,
    onClick: () -> Unit,
    onGenerateContextMenu: (DiffEntry) -> List<ContextMenuElement>,
) {
    val diffEntry = fileEntry.data

    FileEntry(
        icon = diffEntry.icon,
        iconColor = diffEntry.iconColor,
        parentDirectoryPath = "",
        fileName = diffEntry.fileName,
        isSelected = isSelected,
        onClick = onClick,
        onDoubleClick = {},
        depth = fileEntry.depth,
        onGenerateContextMenu = { onGenerateContextMenu(diffEntry) },
        trailingAction = null,
    )
}
@Composable
private fun ChangeCounter(count: Int, label: String, color: androidx.compose.ui.graphics.Color) {
    if (count == 0) return

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(color)
        )
        Text(
            text = "$count $label",
            modifier = Modifier.padding(start = 6.dp),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.onBackground,
        )
    }
}
