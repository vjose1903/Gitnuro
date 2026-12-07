@file:OptIn(ExperimentalAnimationApi::class, ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)

package com.jetpackduba.gitnuro.ui.status

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.TextRange
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.jetpackduba.gitnuro.ui.resizePointerIconNorth
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.common.systemSeparator
import com.jetpackduba.gitnuro.domain.extensions.fileName
import com.jetpackduba.gitnuro.domain.extensions.parentDirectoryPath
import com.jetpackduba.gitnuro.domain.models.*
import com.jetpackduba.gitnuro.extensions.handMouseClickable
import com.jetpackduba.gitnuro.extensions.icon
import com.jetpackduba.gitnuro.extensions.iconColor
import com.jetpackduba.gitnuro.extensions.setClipboardText
import com.jetpackduba.gitnuro.keybindings.KeybindingOption
import com.jetpackduba.gitnuro.keybindings.matchesBinding
import com.jetpackduba.gitnuro.theme.abortButton
import com.jetpackduba.gitnuro.theme.textFieldColors
import com.jetpackduba.gitnuro.theme.onBackgroundSecondary
import com.jetpackduba.gitnuro.ui.components.*
import com.jetpackduba.gitnuro.ui.context_menu.ContextMenuElement
import com.jetpackduba.gitnuro.ui.context_menu.statusDirEntriesContextMenuItems
import com.jetpackduba.gitnuro.ui.context_menu.statusEntriesContextMenuItems
import com.jetpackduba.gitnuro.ui.context_menu.statusEntryContextMenuItems
import com.jetpackduba.gitnuro.ui.tree_files.TreeItem
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun StatusPane(
    statusState: StatusState,
    onAction: (StatusAction) -> Unit,
    onBlameFile: (String) -> Unit,
    onHistoryFile: (String) -> Unit,
    branchName: String = "",
) {
    val swapUncommittedChanges = statusState.swapUncommittedChanges
    val stagedListState = statusState.stagedLazyListState
    val unstagedListState = statusState.unstagedLazyListState

    val commitMessage = statusState.commitMessage

    val isAmend = statusState.isAmend
    val isAmendRebaseInteractive = statusState.isAmendRebaseInteractive
    val rebaseInteractiveState = statusState.rebaseInteractiveState
    val selectedUnstagedDiffEntries = statusState.selectedUnstagedDiffEntries
    val selectedStagedDiffEntries = statusState.selectedStagedDiffEntries

    val showAsTree = statusState.showAsTree
    val showSearchStaged = statusState.showSearchStaged
    val searchFilterStaged = statusState.searchFilterStaged
    val showSearchUnstaged = statusState.showSearchUnstaged
    val searchFilterUnstaged = statusState.searchFilterUnstaged

    val isAmenableRebaseInteractive =
        statusState.repositoryState.isRebasing && rebaseInteractiveState is RebaseInteractiveState.ProcessingCommits && rebaseInteractiveState.isCurrentStepAmenable

    val doCommit = {
        onAction(StatusAction.Commit(commitMessage.text))
    }

    val canCommit = commitMessage.text.isNotEmpty() && statusState.hasStagedFiles
    val canAmend = commitMessage.text.isNotEmpty() && statusState.hasPreviousCommits

    Column(
        modifier = Modifier
            .padding(end = 8.dp, bottom = 8.dp)
            .fillMaxWidth(),
    ) {
        AnimatedVisibility(
            visible = statusState.isLoading,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colors.primaryVariant)
        }

        val changedFilesCount = (statusState.staged + statusState.unstaged)
            .mapNotNull { (it as? TreeItem.File)?.data?.filePath }
            .distinct()
            .size

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "$changedFilesCount file change${if (changedFilesCount == 1) "" else "s"}" +
                        if (branchName.isNotEmpty()) " on" else "",
                style = MaterialTheme.typography.body2,
                color = MaterialTheme.colors.onBackground,
            )

            if (branchName.isNotEmpty()) {
                Text(
                    text = branchName,
                    style = MaterialTheme.typography.body2,
                    color = MaterialTheme.colors.onBackground,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colors.primary.copy(alpha = 0.3f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
        ) {
            @Composable
            fun staged() {
                StatusChangesList(
                    entryType = EntryType.STAGED,
                    statusState,
                    showSearchStaged,
                    showAsTree = showAsTree,
                    searchFilter = searchFilterStaged,
                    listState = stagedListState,
                    selectedEntries = selectedStagedDiffEntries,
                    onSearchFilterToggled = { onAction(StatusAction.SearchFilterToggledStaged(it)) },
                    onSearchFocused = { onAction(StatusAction.AddStagedSearchToCloseableView) },
                    onBlameFile = onBlameFile,
                    onHistoryFile = onHistoryFile,
                    onAction = { onAction(it) },
                )
            }

            @Composable
            fun unstaged() {
                StatusChangesList(
                    entryType = EntryType.UNSTAGED,
                    statusState = statusState,
                    showSearch = showSearchUnstaged,
                    showAsTree = showAsTree,
                    searchFilter = searchFilterUnstaged,
                    listState = unstagedListState,
                    selectedEntries = selectedUnstagedDiffEntries,
                    onSearchFilterToggled = { onAction(StatusAction.SearchFilterToggledUnstaged(it)) },
                    onSearchFocused = { onAction(StatusAction.AddUnstagedSearchToCloseableView) },
                    onBlameFile = onBlameFile,
                    onHistoryFile = onHistoryFile,
                    onAction = { onAction(it) },
                )
            }

            if (swapUncommittedChanges) {
                unstaged()
                staged()
            } else {
                staged()
                unstaged()
            }
        }

        CommitField(
            canCommit,
            isAmend,
            canAmend,
            doCommit,
            commitMessage,
            previousCommitMessage = statusState.previousCommitMessage,
            statusState.repositoryState,
            isAmenableRebaseInteractive,
            statusState.hasUnstagedFiles,
            rebaseInteractiveState,
            statusState.hasStagedFiles,
            isAmendRebaseInteractive,
            !statusState.isLoading && statusState.haveConflictsBeenSolved,
            stagedCount = statusState.staged.count { it is TreeItem.File },
            setCommitMessage = {
                onAction(StatusAction.UpdateCommitMessage(it))
            },
            onResetRepoState = {
                onAction(StatusAction.ResetRepositoryState)
                onAction(StatusAction.UpdateCommitMessage(TextFieldValue("")))
            },
            onAbortRebase = {
                onAction(StatusAction.AbortRebase)
                onAction(StatusAction.UpdateCommitMessage(TextFieldValue("")))
            },
            onAmendChecked = { amend ->
                if (amend && commitMessage.text.isEmpty()) {
                    onAction(StatusAction.UpdateCommitMessage(TextFieldValue(statusState.previousCommitMessage.orEmpty())))
                }
                onAction(StatusAction.ToggleAmend(amend))
            },
            onContinueRebase = { onAction(StatusAction.ContinueRebase(commitMessage.text)) },
            onSkipRebase = { onAction(StatusAction.SkipRebase) },
            onAmendRebaseInteractiveChecked = { amend ->
                if (amend && commitMessage.text.isEmpty()) {
                    onAction(StatusAction.UpdateCommitMessage(TextFieldValue(statusState.previousCommitMessage.orEmpty())))
                }

                onAction(StatusAction.ToggleAmendRebaseInteractive(amend))
            }
        )
    }
}

@Composable
fun ColumnScope.StatusChangesList(
    entryType: EntryType,
    statusState: StatusState,
    showSearch: Boolean,
    showAsTree: Boolean,
    searchFilter: TextFieldValue,
    listState: LazyListState,
    selectedEntries: List<DiffType.UncommittedDiff>,
    onSearchFilterToggled: (Boolean) -> Unit,
    onSearchFocused: () -> Unit,
    onBlameFile: (String) -> Unit,
    onHistoryFile: (String) -> Unit,
    onAction: (StatusAction) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current

    val title = when (entryType) {
        EntryType.STAGED -> "${stringResource(Res.string.uncommited_changes_staged_title)} (${statusState.staged.count { it is TreeItem.File }})"
        EntryType.UNSTAGED -> "${stringResource(Res.string.uncommited_changes_unstaged_title)} (${statusState.unstaged.count { it is TreeItem.File }})"
    }

    val actionInfo = getActionInfo(entryType)
    val entries = if (searchFilter.text.trim().isEmpty()) {
        when (entryType) {
            EntryType.STAGED -> statusState.staged
            EntryType.UNSTAGED -> statusState.unstaged
        }
    } else {
        when (entryType) {
            EntryType.STAGED -> statusState.filteredStaged
            EntryType.UNSTAGED -> statusState.filteredUnstaged
        }
    }

    this.ChangesList(
        title = title,
        actionInfo = actionInfo,
        entryType = entryType,
        entries = entries,
        showSearch = showSearch,
        showAsTree = showAsTree,
        searchFilter = searchFilter,
        listState = listState,
        selectedEntries = selectedEntries,
        onSearchFilterToggled = onSearchFilterToggled,
        onSearchFocused = onSearchFocused,
        onBlameFile = onBlameFile,
        onHistoryFile = onHistoryFile,
        onAction = onAction,
        onCopy = { relative, entries ->
            scope.launch {
                copyEntriesPath(clipboard, entries, relative, statusState.repositoryPath)
            }
        }
    )
}

@Composable
fun ColumnScope.ChangesList(
    title: String,
    actionInfo: ActionInfo,
    entryType: EntryType,
    showSearch: Boolean,
    searchFilter: TextFieldValue,
    listState: LazyListState,
    selectedEntries: List<DiffType.UncommittedDiff>,
    showAsTree: Boolean,
    entries: List<TreeItem<StatusEntry>>,
    onSearchFilterToggled: (Boolean) -> Unit,
    onSearchFocused: () -> Unit,
    onBlameFile: (String) -> Unit,
    onHistoryFile: (String) -> Unit,
    onAction: (StatusAction) -> Unit,
    onCopy: (relative: Boolean, entries: List<StatusEntry>) -> Unit,
) {
    fun entriesContextMenu(): (StatusEntry) -> List<ContextMenuElement> = { statusEntry ->
        statusEntryContextMenuItems(
            statusEntry = statusEntry,
            entryType = entryType,
            onBlame = { onBlameFile(statusEntry.filePath) },
            onHistory = { onHistoryFile(statusEntry.filePath) },
            onReset = { onAction(StatusAction.Reset(statusEntry)) },
            onDelete = { onAction(StatusAction.Delete(statusEntry)) },
            onOpenFileInFolder = { onAction(StatusAction.OpenInFolder(statusEntry.parentDirectoryPath)) },
            onCopyFilePath = { relative ->
                onCopy(
                    relative,
                    listOf(statusEntry),
                )
            },
        )
    }

    fun selectedEntriesContextMenu(): (StatusEntry) -> List<ContextMenuElement> = {
        statusEntriesContextMenuItems(
            selectedEntriesCount = selectedEntries.count(),
            entryType = entryType,
            onDiscard = { onAction(StatusAction.DiscardSelected(entryType)) },
            onStageSelected = { onAction(StatusAction.SelectedEntriesAction(EntryType.UNSTAGED)) },
            onUnstageSelected = { onAction(StatusAction.SelectedEntriesAction(EntryType.STAGED)) },
            onCopyFilesPath = { relative ->
                onCopy(
                    relative,
                    selectedEntries.map { it.statusEntry },
                )
            },
        )
    }

    val showActionForSelected = remember(selectedEntries) { selectedEntries.count() > 1 }
    val keyboardModifiers = LocalWindowInfo.current.keyboardModifiers

    ChangesList(
        collapsedKey = "changes_collapsed_${entryType.name}",
        title = title,
        actionInfo = actionInfo,
        showSearch = showSearch,
        showAsTree = showAsTree,
        showActionForSelected = showActionForSelected,
        searchFilter = searchFilter,
        onSearchFilterToggled = onSearchFilterToggled,
        onSearchFocused = onSearchFocused,
        onSearchFilterChanged = { onAction(StatusAction.SearchFilterChanged(it, entryType)) },
        listState = listState,
        onAllAction = { onAction(StatusAction.AllEntriesAction(entryType)) },
        onAlternateShowAsTree = { onAction(StatusAction.ToggleShowAsTree) },
    ) {
        items(entries, key = { it.fullPath }) { treeEntry ->
            val isEntrySelected = treeEntry is TreeItem.File<StatusEntry> &&
                    selectedEntries.any { entry ->
                        entry.statusEntry == treeEntry.data && ((entry.isUnstagedDiff && entryType == EntryType.UNSTAGED) ||
                                (entry.isStagedDiff && entryType == EntryType.STAGED))
                    }

            UncommittedTreeItemEntry(
                treeEntry,
                isSelected = isEntrySelected,
                actionTitle = actionInfo.applyToOneTitle,
                actionColor = actionInfo.color,
                showAsTree = showAsTree,
                onClick = {
                    if (treeEntry is TreeItem.File<StatusEntry>) {
                        onAction(
                            StatusAction.SelectEntry(
                                statusEntry = treeEntry.data,
                                isCtrlPressed = keyboardModifiers.isCtrlPressed,
                                isMetaPressed = keyboardModifiers.isMetaPressed,
                                isShiftPressed = keyboardModifiers.isShiftPressed,
                                diffEntries = entries,
                                selectedEntries = selectedEntries,
                            )
                        )
                    } else if (treeEntry is TreeItem.Dir) {
                        onAction(
                            StatusAction.TreeDirectoryToggle(
                                treeEntry.fullPath
                            )
                        )
                    }
                },
                onButtonClick = {
                    if (treeEntry is TreeItem.File<StatusEntry>) {
                        onAction(StatusAction.EntryAction(treeEntry.data))
                    }
                },
                onGenerateContextMenu = if (isEntrySelected && selectedEntries.count() > 1)
                    selectedEntriesContextMenu()
                else
                    entriesContextMenu(),
                onGenerateDirectoryContextMenu = { dir ->
                    statusDirEntriesContextMenuItems(
                        entryType = entryType,
                        onStageChanges = { onAction(StatusAction.DirectoryAction(dir.fullPath, entryType)) },
                        onDiscardDirectoryChanges = {},
                    )
                },
            )
        }
    }
}

@Composable
fun ColumnScope.ChangesList(
    collapsedKey: String,
    title: String,
    actionInfo: ActionInfo,
    showSearch: Boolean,
    showAsTree: Boolean,
    showActionForSelected: Boolean,
    searchFilter: TextFieldValue,
    listState: LazyListState,
    onSearchFilterToggled: (Boolean) -> Unit,
    onSearchFocused: () -> Unit,
    onSearchFilterChanged: (TextFieldValue) -> Unit,
    onAllAction: () -> Unit,
    onAlternateShowAsTree: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    var isCollapsed by remember(collapsedKey) {
        mutableStateOf(com.jetpackduba.gitnuro.ui.UiStatePrefs.getBoolean(collapsedKey, false))
    }

    val modifier = Modifier
        .then(if (isCollapsed) Modifier else Modifier.weight(5f))
        .padding(bottom = 4.dp)
        .fillMaxWidth()
    Column(
        modifier = modifier
    ) {
        FilesChangedHeader(
            isCollapsed = isCollapsed,
            onToggleCollapse = {
                isCollapsed = !isCollapsed
                com.jetpackduba.gitnuro.ui.UiStatePrefs.setBoolean(collapsedKey, isCollapsed)
            },
            title = title,
            actionInfo = actionInfo,
            onAllAction = onAllAction,
            onAlternateShowAsTree = onAlternateShowAsTree,
            searchFilter = searchFilter,
            onSearchFilterChanged = onSearchFilterChanged,
            onSearchFilterToggled = onSearchFilterToggled,
            onSearchFocused = onSearchFocused,
            showAsTree = showAsTree,
            showSearch = showSearch,
            showActionForSelected = showActionForSelected,
        )

        if (!isCollapsed) {
            ScrollableLazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colors.background),
                state = listState,
            ) {
                this.content()
            }
        }
    }
}


@Composable
private fun CommitField(
    canCommit: Boolean,
    isAmend: Boolean,
    canAmend: Boolean,
    doCommit: () -> Unit,
    commitMessage: TextFieldValue,
    previousCommitMessage: String?,
    repositoryState: RepositoryState,
    isAmenableRebaseInteractive: Boolean,
    hasUnstagedFiles: Boolean,
    rebaseInteractiveState: RebaseInteractiveState,
    hasStagedFiles: Boolean,
    isAmendRebaseInteractive: Boolean,
    haveConflictsBeenSolved: Boolean,
    stagedCount: Int,
    setCommitMessage: (TextFieldValue) -> Unit,
    onResetRepoState: () -> Unit,
    onAbortRebase: () -> Unit,
    onContinueRebase: () -> Unit,
    onSkipRebase: () -> Unit,
    onAmendChecked: (Boolean) -> Unit,
    onAmendRebaseInteractiveChecked: (Boolean) -> Unit,
) {
    val isReadOnlyRebase = repositoryState.isRebasing && !isAmenableRebaseInteractive
    var boxHeight by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(280f) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density

    // Drag handle on the top edge to resize the commit box
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .pointerHoverIcon(resizePointerIconNorth)
            .draggable(
                state = rememberDraggableState { delta ->
                    boxHeight = (boxHeight - delta / density).coerceIn(200f, 700f)
                },
                orientation = Orientation.Vertical,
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

    Column(
        modifier = Modifier
            .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
            .height(boxHeight.dp)
            .fillMaxWidth()
            .padding(8.dp)
    ) {
        val messageEnabled = !repositoryState.isRebasing || isAmenableRebaseInteractive
        val effectiveMessage = if (isReadOnlyRebase) previousCommitMessage.orEmpty() else commitMessage.text
        val acceptKeyModifier = Modifier.onPreviewKeyEvent { keyEvent ->
            if (keyEvent.matchesBinding(KeybindingOption.TEXT_ACCEPT) && (canCommit || isAmend && canAmend)) {
                doCommit()
                true
            } else
                false
        }

        // The message is edited as a summary (first line) and a description (the rest, after a blank line),
        // like GitKraken, but it is still stored as a single commit message.
        var summary by remember { mutableStateOf(TextFieldValue(effectiveMessage.substringBefore('\n'))) }
        var description by remember {
            mutableStateOf(TextFieldValue(effectiveMessage.substringAfter('\n', "").removePrefix("\n")))
        }

        fun composeMessage(summaryText: String, descriptionText: String): String =
            if (descriptionText.isEmpty()) summaryText else "$summaryText\n\n$descriptionText"

        LaunchedEffect(effectiveMessage) {
            if (composeMessage(summary.text, description.text) != effectiveMessage) {
                val newSummary = effectiveMessage.substringBefore('\n')
                val newDescription = effectiveMessage.substringAfter('\n', "").removePrefix("\n")
                summary = TextFieldValue(newSummary, selection = TextRange(newSummary.length))
                description = TextFieldValue(newDescription, selection = TextRange(newDescription.length))
            }
        }

        val isPlainCommit = !repositoryState.isMerging && !repositoryState.isRebasing &&
                !repositoryState.isCherryPicking && !repositoryState.isReverting

        if (isPlainCommit) {
            CheckboxText(
                value = isAmend,
                onCheckedChange = { onAmendChecked(!isAmend) },
                text = stringResource(Res.string.uncommited_changes_amend_check)
            )
        }

        val editorShape = RoundedCornerShape(8.dp)
        val textStyle = MaterialTheme.typography.body1.copy(color = MaterialTheme.colors.onBackground)
        val cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colors.primaryVariant)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(editorShape)
                .background(MaterialTheme.colors.background)
                .border(1.dp, MaterialTheme.colors.onBackground.copy(alpha = 0.12f), editorShape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 4.dp)
                        .then(acceptKeyModifier),
                    value = summary,
                    onValueChange = {
                        summary = it.copy(text = it.text.replace("\n", " "))
                        setCommitMessage(TextFieldValue(composeMessage(summary.text, description.text)))
                    },
                    enabled = messageEnabled,
                    singleLine = true,
                    textStyle = textStyle.copy(fontSize = 16.sp),
                    cursorBrush = cursorBrush,
                    decorationBox = { inner ->
                        Box {
                            if (summary.text.isEmpty()) {
                                Text(
                                    text = if (isReadOnlyRebase) {
                                        stringResource(Res.string.uncommited_changes_text_input_label_message_read_only)
                                    } else {
                                        "Commit summary"
                                    },
                                    style = textStyle.copy(fontSize = 16.sp),
                                    color = MaterialTheme.colors.onBackgroundSecondary,
                                )
                            }
                            inner()
                        }
                    },
                )

                Text(
                    text = "${summary.text.length}",
                    style = MaterialTheme.typography.body2,
                    color = if (summary.text.length > 72) MaterialTheme.colors.error else MaterialTheme.colors.onBackgroundSecondary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            androidx.compose.foundation.text.BasicTextField(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 8.dp)
                    .then(acceptKeyModifier),
                value = description,
                onValueChange = {
                    description = it
                    setCommitMessage(TextFieldValue(composeMessage(summary.text, description.text)))
                },
                enabled = messageEnabled,
                textStyle = textStyle.copy(fontSize = 14.sp),
                cursorBrush = cursorBrush,
                decorationBox = { inner ->
                    Box {
                        if (description.text.isEmpty()) {
                            Text(
                                text = "Description",
                                style = textStyle.copy(fontSize = 14.sp),
                                color = MaterialTheme.colors.onBackgroundSecondary,
                            )
                        }
                        inner()
                    }
                },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        when {
            repositoryState.isMerging -> MergeButtons(
                haveConflictsBeenSolved = !hasUnstagedFiles,
                onAbort = onResetRepoState,
                onMerge = { doCommit() }
            )

            repositoryState.isRebasing -> {
                val isCurrentStepAmenable =
                    (rebaseInteractiveState as? RebaseInteractiveState.ProcessingCommits)?.isCurrentStepAmenable == true
                RebasingButtons(
                    canContinue = hasStagedFiles || hasUnstagedFiles || (isAmenableRebaseInteractive && isAmendRebaseInteractive && commitMessage.text.isNotEmpty()),
                    haveConflictsBeenSolved = !hasUnstagedFiles,
                    onAbort = onAbortRebase,
                    onContinue = onContinueRebase,
                    onSkip = onSkipRebase,
                    isAmendable = isCurrentStepAmenable,
                    isAmend = isAmendRebaseInteractive,
                    onAmendChecked = onAmendRebaseInteractiveChecked,
                )
            }

            repositoryState.isCherryPicking -> CherryPickingButtons(
                haveConflictsBeenSolved = !hasUnstagedFiles,
                onAbort = onResetRepoState,
                onCommit = {
                    doCommit()
                }
            )

            repositoryState.isReverting -> RevertingButtons(
                haveConflictsBeenSolved = haveConflictsBeenSolved,
                canCommit = commitMessage.text.isNotBlank(),
                onAbort = onResetRepoState,
                onCommit = {
                    doCommit()
                }
            )

            else -> UncommittedChangesButtons(
                canCommit = canCommit,
                canAmend = canAmend,
                isAmend = isAmend,
                onAmendChecked = onAmendChecked,
                onCommit = doCommit,
                stagedCount = stagedCount,
            )
        }
    }
}

@Composable
fun UncommittedChangesButtons(
    canCommit: Boolean,
    canAmend: Boolean,
    isAmend: Boolean,
    onAmendChecked: (Boolean) -> Unit,
    onCommit: () -> Unit,
    stagedCount: Int = 0,
) {
    val buttonText = if (isAmend)
        stringResource(Res.string.uncommited_changes_primary_button_amend)
    else if (stagedCount > 0)
        stringResource(Res.string.uncommited_changes_commit_n_files, stagedCount)
    else
        stringResource(Res.string.uncommited_changes_primary_button_commit)

    Column {
        Row(
            modifier = Modifier
                .padding(top = 2.dp)
        ) {
            ConfirmationButton(
                text = buttonText,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                onClick = {
                    onCommit()
                },
                enabled = canCommit || (canAmend && isAmend),
                enabledColor = Color(0xFF2E7D4F),
                disabledColor = Color(0xFF2E7D4F),
                shape = RoundedCornerShape(8.dp)
            )
        }
    }
}

@Composable
fun MergeButtons(
    haveConflictsBeenSolved: Boolean,
    onAbort: () -> Unit,
    onMerge: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .height(36.dp)
    ) {
        AbortButton(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp)
                .fillMaxHeight(),
            onClick = onAbort
        )

        ConfirmationButton(
            text = stringResource(Res.string.uncommited_changes_primary_button_merge),
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
                .fillMaxHeight(),
            enabled = haveConflictsBeenSolved,
            onClick = onMerge,
        )
    }
}

@Composable
fun CherryPickingButtons(
    haveConflictsBeenSolved: Boolean,
    onAbort: () -> Unit,
    onCommit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .height(36.dp)
    ) {
        AbortButton(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp)
                .fillMaxHeight(),
            onClick = onAbort
        )

        ConfirmationButton(
            text = stringResource(Res.string.uncommited_changes_primary_button_commit),
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
                .fillMaxHeight(),
            enabled = haveConflictsBeenSolved,
            onClick = onCommit,
        )
    }
}

@Composable
fun RebasingButtons(
    canContinue: Boolean,
    isAmendable: Boolean,
    isAmend: Boolean,
    onAmendChecked: (Boolean) -> Unit,
    haveConflictsBeenSolved: Boolean,
    onAbort: () -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
) {
    Column {
        if (isAmendable) {
            CheckboxText(
                value = isAmend,
                onCheckedChange = { onAmendChecked(!isAmend) },
                text = stringResource(Res.string.uncommited_changes_amend_check)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(36.dp)
        ) {
            AbortButton(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
                    .fillMaxHeight(),
                onClick = onAbort
            )

            if (canContinue) {
                ConfirmationButton(
                    text = stringResource(Res.string.uncommited_changes_primary_button_continue),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                        .fillMaxHeight(),
                    enabled = haveConflictsBeenSolved,
                    onClick = onContinue,
                )
            } else {
                ConfirmationButton(
                    text = stringResource(Res.string.uncommited_changes_primary_button_skip),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                        .fillMaxHeight(),
                    onClick = onSkip,
                )
            }
        }
    }
}

@Composable
fun RevertingButtons(
    canCommit: Boolean,
    haveConflictsBeenSolved: Boolean,
    onAbort: () -> Unit,
    onCommit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .height(36.dp)
    ) {
        AbortButton(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp),
            onClick = onAbort
        )

        ConfirmationButton(
            text = stringResource(Res.string.uncommited_changes_primary_button_continue),
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
                .fillMaxHeight(),
            enabled = canCommit && haveConflictsBeenSolved,
            onClick = onCommit,
        )
    }
}

@Composable
fun AbortButton(modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .handMouseClickable { onClick() }
            .focusable(false)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colors.abortButton),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(Res.string.uncommited_changes_secondary_button_abort),
            style = MaterialTheme.typography.body1.copy(color = MaterialTheme.colors.onError),
        )
    }
}

@Composable
fun ConfirmationButton(
    text: String,
    modifier: Modifier,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.small,
    enabledColor: Color = MaterialTheme.colors.primary,
    disabledColor: Color? = null,
    onClick: () -> Unit,
) {
    val (backgroundColor, contentColor) = if (!enabled && disabledColor != null) {
        (disabledColor.copy(alpha = 0.25f) to Color.White.copy(alpha = 0.45f))
    } else if (enabled) {
        (enabledColor to if (enabledColor == MaterialTheme.colors.primary) MaterialTheme.colors.onPrimary else Color.White)
    } else {
        (MaterialTheme.colors.onSurface.copy(alpha = 0.12f)
            .compositeOver(MaterialTheme.colors.surface) to MaterialTheme.colors.onSurface.copy(alpha = ContentAlpha.disabled))
    }

    Box(
        modifier = modifier
            .handMouseClickable { if (enabled) onClick() }
            .focusable(false) // TODO this and the abort button should be focusable (show some kind of border when focused?)
            .clip(shape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.body1.copy(color = contentColor, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
        )
    }
}

@Composable
private fun UncommittedFileEntry(
    statusEntry: StatusEntry,
    isSelected: Boolean,
    showDirectory: Boolean,
    actionTitle: String,
    actionColor: Color,
    onClick: () -> Unit,
    onButtonClick: () -> Unit,
    depth: Int = 0,
    onGenerateContextMenu: (StatusEntry) -> List<ContextMenuElement>,
) {
    FileEntry(
        icon = statusEntry.icon,
        depth = depth,
        iconColor = statusEntry.iconColor,
        parentDirectoryPath = if (showDirectory) statusEntry.parentDirectoryPath else "",
        fileName = statusEntry.fileName,
        isSelected = isSelected,
        onClick = onClick,
        onDoubleClick = onButtonClick,
        onGenerateContextMenu = { onGenerateContextMenu(statusEntry) },
        trailingAction = { isHovered ->
            AnimatedVisibility(
                modifier = Modifier
                    .align(Alignment.CenterEnd),
                visible = isHovered,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                SecondaryButton(
                    onClick = onButtonClick,
                    text = actionTitle,
                    backgroundButton = actionColor,
                    modifier = Modifier
                        .padding(horizontal = 16.dp),
                )
            }
        }
    )
}

@Composable
private fun TreeFileEntry(
    fileEntry: TreeItem.File<StatusEntry>,
    isSelected: Boolean,
    actionTitle: String,
    actionColor: Color,
    showAsTree: Boolean,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onGenerateContextMenu: (StatusEntry) -> List<ContextMenuElement>,
) {
    UncommittedFileEntry(
        statusEntry = fileEntry.data,
        isSelected = isSelected,
        showDirectory = !showAsTree,
        actionTitle = actionTitle,
        actionColor = actionColor,
        onClick = onClick,
        onButtonClick = onDoubleClick,
        depth = fileEntry.depth,
        onGenerateContextMenu = onGenerateContextMenu,
    )
}

@Composable
private fun UncommittedTreeItemEntry(
    entry: TreeItem<StatusEntry>,
    isSelected: Boolean,
    actionTitle: String,
    actionColor: Color,
    showAsTree: Boolean,
    onClick: () -> Unit,
    onButtonClick: () -> Unit,
    onGenerateContextMenu: (StatusEntry) -> List<ContextMenuElement>,
    onGenerateDirectoryContextMenu: (TreeItem.Dir) -> List<ContextMenuElement>,
) {
    when (entry) {
        is TreeItem.File -> TreeFileEntry(
            entry,
            isSelected,
            actionTitle,
            actionColor,
            showAsTree,
            onClick,
            onButtonClick,
            onGenerateContextMenu,
        )

        is TreeItem.Dir -> DirectoryEntry(
            dirName = entry.displayName,
            isExpanded = entry.isExpanded,
            onClick = onClick,
            depth = entry.depth,
            onGenerateContextMenu = { onGenerateDirectoryContextMenu(entry) },
        )
    }
}

@Composable
fun getActionInfo(entryType: EntryType): ActionInfo {
    val applyToOneTitle: String
    val applyToAllTitle: String
    val applyToSelectedTitle: String
    val icon: DrawableResource
    val color: Color
    val textColor: Color

    if (entryType == EntryType.STAGED) {
        applyToOneTitle = stringResource(Res.string.uncommited_changes_staged_item_action)
        applyToAllTitle = stringResource(Res.string.uncommited_changes_staged_all_items_action)
        applyToSelectedTitle = stringResource(Res.string.uncommited_changes_staged_selected_items_action)
        icon = Res.drawable.remove_done
        color = MaterialTheme.colors.error
        textColor = MaterialTheme.colors.onError
    } else {
        applyToOneTitle = stringResource(Res.string.uncommited_changes_unstaged_item_action)
        applyToAllTitle = stringResource(Res.string.uncommited_changes_unstaged_all_items_action)
        applyToSelectedTitle = stringResource(Res.string.uncommited_changes_unstaged_selected_items_action)
        icon = Res.drawable.done
        color = MaterialTheme.colors.primary
        textColor = MaterialTheme.colors.onPrimary
    }

    return ActionInfo(
        applyToOneTitle = applyToOneTitle,
        applyToAllTitle = applyToAllTitle,
        applyToSelectedTitle = applyToSelectedTitle,
        icon = icon,
        color = color,
        textColor = textColor,
    )
}


private suspend fun copyEntriesPath(
    clipboard: Clipboard,
    entries: List<StatusEntry>,
    relative: Boolean,
    repositoryPath: String?,
) {
    val pathsToCopy = entries.joinToString("\n") { entry ->
        if (relative) {
            entry.filePath
        } else {
            repositoryPath.orEmpty() + systemSeparator + entry.filePath
        }
    }

    clipboard.setClipboardText(pathsToCopy)
}