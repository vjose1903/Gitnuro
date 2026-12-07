@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)

package com.jetpackduba.gitnuro.ui.log

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.jetpackduba.gitnuro.ui.AtWindowOffsetProvider
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.common.printLog
import com.jetpackduba.gitnuro.domain.BranchesConstants.LOCAL_PREFIX_LENGTH
import com.jetpackduba.gitnuro.domain.models.*
import com.jetpackduba.gitnuro.domain.models.ui.SelectedItem
import com.jetpackduba.gitnuro.extensions.*
import com.jetpackduba.gitnuro.keybindings.KeybindingOption
import com.jetpackduba.gitnuro.keybindings.matchesBinding
import com.jetpackduba.gitnuro.repositoryopen.LogAction
import com.jetpackduba.gitnuro.repositoryopen.LogSearch
import com.jetpackduba.gitnuro.repositoryopen.LogState
import com.jetpackduba.gitnuro.repositoryopen.RepositoryOpenViewModel
import com.jetpackduba.gitnuro.theme.*
import com.jetpackduba.gitnuro.ui.components.AvatarImage
import com.jetpackduba.gitnuro.ui.components.ScrollableLazyColumn
import com.jetpackduba.gitnuro.ui.components.tooltip.InstantTooltip
import com.jetpackduba.gitnuro.ui.components.tooltip.InstantTooltipPosition
import com.jetpackduba.gitnuro.ui.context_menu.*
import com.jetpackduba.gitnuro.ui.resizePointerIconEast
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.eclipse.jgit.lib.Constants
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

private val colors = listOf(
    Color(0xFF4DA3FF),
    Color(0xFFFF6B8A),
    Color(0xFF2DD4BF),
    Color(0xFFFFA94D),
    Color(0xFFB794F6),
    Color(0xFF7BD66B),
)

private const val CANVAS_MIN_WIDTH = 100
private const val CANVAS_DEFAULT_WIDTH = 120
private const val MIN_GRAPH_LANES = 2

private const val HORIZONTAL_SCROLL_PIXELS_MULTIPLIER = 10

private const val ARC_DIRECTION_LEFT = -1
private const val ARC_DIRECTION_RIGHT = 1

/**
 * Additional number of lanes to simulate to create a margin at the end of the graph.
 */
private const val MARGIN_GRAPH_LANES = 2
private const val LANE_WIDTH = 26f
private const val DIVIDER_WIDTH = 8

/** Width of the "Branch / Tag" column shown at the left of the graph, like GitKraken. */
private const val REFS_COLUMN_WIDTH = 180

private const val LOG_BOTTOM_PADDING = 80

private const val MIN_COMMITS_BEFORE_REQUESTING_MORE = 200

private const val TAG = "LogView"

// TODO Min size for message column
@Composable
fun Log(
    modifier: Modifier,
    viewModel: RepositoryOpenViewModel,
    selectedItem: SelectedItem,
    repositoryState: RepositoryState,
    onCreateBranch: (Commit) -> Unit,
    onResetBranch: (Commit) -> Unit,
    onCreateTag: (Commit) -> Unit,
    onChangeUpstreamBranch: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
) {
    val logStatusState = viewModel.logState.collectAsState()
    val logStatus = logStatusState.value
    var graphPadding by remember(viewModel) { mutableStateOf(viewModel.graphPadding) }

    LaunchedEffect(logStatus.verticalScrollState, logStatus.commitList) {
        launch {
            viewModel.focusCommit.collect { commit ->
                scrollToCommit(logStatus.verticalScrollState, logStatus.commitList, commit.commit)
            }
        }
        launch {
            viewModel.scrollToUncommittedChanges.collect {
                scrollToUncommittedChanges(logStatus.verticalScrollState, logStatus.commitList)
            }
        }
    }

    LaunchedEffect(selectedItem) {
        if (
            (selectedItem is SelectedItem.CommitBasedItem && selectedItem !is SelectedItem.CommitItem) ||
            (selectedItem is SelectedItem.CommitItem && selectedItem.scrollToItem)
        ) {
            scrollToCommit(logStatus.verticalScrollState, logStatus.commitList, selectedItem.commit)
        }
    }

    Box(modifier) {
        LogView(
            logState = logStatus,
            selectedItem = selectedItem,
            repositoryState = repositoryState,
            graphPadding = graphPadding,
            onRequestMoreLogItems = { firstVisibleItemIndex -> viewModel.loadMoreLogItems(firstVisibleItemIndex) },
            onCreateBranch = onCreateBranch,
            onResetBranch = onResetBranch,
            onCreateTag = onCreateTag,
            onChangeUpstreamBranch = onChangeUpstreamBranch,
            onRenameBranch = onRenameBranch,
            onGraphPaddingChange = { newGraphPadding ->
                graphPadding += newGraphPadding
                viewModel.graphPadding = graphPadding
            },
            onAction = { viewModel.onAction(it) },
            searchView = {
                SearchFilter(
                    logViewModel = viewModel,
                    searchFilterResults = it,
                    searchFocused = { viewModel.addSearchToCloseableView() },
                )
            }
        )

        AnimatedVisibility(visible = logStatus.isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LogView(
    logState: LogState,
    selectedItem: SelectedItem,
    repositoryState: RepositoryState,
    graphPadding: Float,
    onRequestMoreLogItems: (Int) -> Unit,
    onCreateBranch: (Commit) -> Unit,
    onResetBranch: (Commit) -> Unit,
    onCreateTag: (Commit) -> Unit,
    onChangeUpstreamBranch: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
    onGraphPaddingChange: (Float) -> Unit,
    onAction: (LogAction) -> Unit,
    searchView: @Composable (LogSearch.SearchResults) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val hasUncommittedChanges = logState.hasUncommittedChanges
    val commitList = logState.commitList

    val verticalScrollState = logState.verticalScrollState
    val horizontalScrollState = logState.horizontalScrollState
    val searchFilterValue = logState.searchFilter

    LaunchedEffect(verticalScrollState, logState) {
        snapshotFlow { verticalScrollState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect {
                val commitsList = logState.commitList

                // TODO Check what would happen with a repo with multiple starting commits
                if (
                    commitsList.commits.isNotEmpty() &&
                    commitsList.commits.count() - it < MIN_COMMITS_BEFORE_REQUESTING_MORE &&
                    commitsList.commits.entries.last().value.commit.parentCount > 0
                ) {
                    printLog(TAG, "Requesting more items")
                    onRequestMoreLogItems(verticalScrollState.firstVisibleItemIndex)
                }
            }
    }

    val selectedCommit = if (selectedItem is SelectedItem.CommitBasedItem) {
        selectedItem.commit
    } else {
        null
    }

    Column(
        modifier = Modifier
            .background(MaterialTheme.colors.background)
            .fillMaxSize()
    ) {
        var graphWidth = (CANVAS_DEFAULT_WIDTH + graphPadding).dp

        if (graphWidth.value < CANVAS_MIN_WIDTH) graphWidth = CANVAS_MIN_WIDTH.dp

        val maxLinePosition = if (commitList.isNotEmpty())
            commitList.maxLane
        else
            MIN_GRAPH_LANES

        var graphRealWidth = ((maxLinePosition + MARGIN_GRAPH_LANES) * LANE_WIDTH).dp

        // Using remember(graphRealWidth, graphWidth) makes the selected background color glitch when changing tabs
        if (graphRealWidth < graphWidth) {
            graphRealWidth = graphWidth
        }


        if (searchFilterValue is LogSearch.SearchResults) {
            searchView(searchFilterValue)
        }

        GraphHeader(
            graphWidth = graphWidth,
            onPaddingChange = {
                onGraphPaddingChange(it)
            },
            onShowSearch = {
                onAction(LogAction.SearchValueChange(""))
            }
        )

        Box {

            // This Box is only used to get a scroll state. With this scroll state we will manually add an offset in
            // the messages list
            Box(
                Modifier
                    .padding(start = REFS_COLUMN_WIDTH.dp)
                    .width(graphWidth)
                    .fillMaxHeight()
                    .horizontalScroll(horizontalScrollState)
                    .padding(bottom = 8.dp)
            ) {
                // The content has to be bigger in order to show the scroll bar in the parent component
                Box(
                    modifier = Modifier.width(graphRealWidth)
                )
            }

            CommitsList(
                scrollState = verticalScrollState,
                horizontalScrollState = horizontalScrollState,
                hasUncommittedChanges = hasUncommittedChanges,
                searchFilter = if (searchFilterValue is LogSearch.SearchResults) searchFilterValue.commits else null,
                selectedCommit = selectedCommit,
                logState = logState,
                repositoryState = repositoryState,
                selectedItem = selectedItem,
                commitList = commitList,
                branches = logState.branches,
                tags = logState.tags,
                stashes = logState.stashes,
                graphWidth = graphWidth,
                onCreateBranch = onCreateBranch,
                onResetBranch = onResetBranch,
                onCreateTag = onCreateTag,
                onChangeUpstreamBranch = onChangeUpstreamBranch,
                onRenameBranch = onRenameBranch,
                onAction = onAction,
            )

            val density = LocalDensity.current.density
            DividerLog(
                modifier = Modifier.draggable(
                    rememberDraggableState {
                        onGraphPaddingChange(it / density)
                    }, Orientation.Horizontal
                ),
                graphWidth = graphWidth + REFS_COLUMN_WIDTH.dp,
            )


            // Scrollbar used to scroll horizontally the graph nodes
            // Added after every component to have the highest priority when clicking
            HorizontalScrollbar(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = REFS_COLUMN_WIDTH.dp)
                    .width(graphWidth)
                    .padding(start = 4.dp, bottom = 4.dp), style = LocalScrollbarStyle.current.copy(
                    unhoverColor = MaterialTheme.colors.scrollbarNormal,
                    hoverColor = MaterialTheme.colors.scrollbarHover,
                ),
                adapter = rememberScrollbarAdapter(horizontalScrollState)
            )

            val isFirstItemVisible by remember(verticalScrollState) {
                derivedStateOf { verticalScrollState.firstVisibleItemIndex > 0 }
            }

            if (isFirstItemVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 16.dp)
                        .clip(RoundedCornerShape(50))
                        .handMouseClickable {
                            scope.launch {
                                verticalScrollState.scrollToItem(0)
                            }
                        }
                        .background(MaterialTheme.colors.primary)
                        .padding(vertical = 4.dp, horizontal = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(Res.drawable.align_top),
                            contentDescription = null,
                            tint = MaterialTheme.colors.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )

                        Text(
                            text = "Scroll to top",
                            modifier = Modifier.padding(start = 8.dp),
                            color = MaterialTheme.colors.onPrimary,
                            maxLines = 1,
                            style = MaterialTheme.typography.body2,
                        )
                    }
                }
            }
        }
    }
}

suspend fun scrollToCommit(
    verticalScrollState: LazyListState,
    commitList: GraphCommits,
    commit: Commit,
) {
    val index = commitList.commits.entries.indexOfFirst { it.value.hash == commit?.hash }
    // TODO Show a message informing the user why we aren't scrolling
    // Index can be -1 if the ref points to a commit that is not shown in the graph due to the limited
    // number of displayed commits.
    val isCommitAlreadyVisible = verticalScrollState.layoutInfo.visibleItemsInfo.any {
        (it.key as? String).orEmpty().contains(commit.message)
    }

    if (!isCommitAlreadyVisible) {
        if (index >= 0) verticalScrollState.scrollToItem(index)
    }
}

suspend fun scrollToUncommittedChanges(
    verticalScrollState: LazyListState,
    commitList: GraphCommits,
) {
    if (commitList.isNotEmpty())
        verticalScrollState.scrollToItem(0)
}

@Composable
fun SearchFilter(
    logViewModel: RepositoryOpenViewModel,
    searchFilterResults: LogSearch.SearchResults,
    searchFocused: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var searchFilterText by remember { mutableStateOf(logViewModel.savedSearchFilter) }
    val textFieldFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        textFieldFocusRequester.requestFocus()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = searchFilterText,
            onValueChange = {
                searchFilterText = it
                scope.launch {
                    logViewModel.onSearchValueChanged(it)
                }
            },
            maxLines = 1,
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(textFieldFocusRequester)
                .onFocusChanged {
                    if (it.isFocused) {
                        searchFocused()
                    }
                }
                .onPreviewKeyEvent { keyEvent ->
                    when {
                        keyEvent.matchesBinding(KeybindingOption.SIMPLE_ACCEPT) -> {
                            scope.launch {
                                logViewModel.selectNextFilterCommit()
                            }
                            true
                        }

                        else -> false
                    }
                },
            label = {
                Text("Search by message, author name or commit ID")
            },
            colors = textFieldColors(),
            textStyle = MaterialTheme.typography.body1,
            trailingIcon = {
                Row(
                    modifier = Modifier
                        .fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (searchFilterText.isNotEmpty()) {
                        Text(
                            "${searchFilterResults.index}/${searchFilterResults.totalCount}",
                            color = MaterialTheme.colors.onBackgroundSecondary,
                        )
                    }

                    IconButton(
                        modifier = Modifier
                            .handOnHover(),
                        onClick = {
                            scope.launch { logViewModel.selectPreviousFilterCommit() }
                        }
                    ) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = null)
                    }

                    IconButton(
                        modifier = Modifier
                            .handOnHover(),
                        onClick = {
                            scope.launch { logViewModel.selectNextFilterCommit() }
                        }
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                    }

                    IconButton(
                        modifier = Modifier
                            .handOnHover()
                            .padding(end = 4.dp),
                        onClick = { logViewModel.closeSearch() }
                    ) {
                        Icon(painterResource(Res.drawable.close), contentDescription = null)
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CommitsList(
    scrollState: LazyListState,
    hasUncommittedChanges: Boolean,
    searchFilter: List<GraphCommit>?,
    selectedCommit: Commit?,
    logState: LogState,
    repositoryState: RepositoryState,
    selectedItem: SelectedItem,
    commitList: GraphCommits,
    branches: Map<String, List<Branch>>,
    tags: Map<String, List<Tag>>,
    stashes: HashSet<String>,
    onAction: (LogAction) -> Unit,
    onCreateBranch: (Commit) -> Unit,
    onResetBranch: (Commit) -> Unit,
    onCreateTag: (Commit) -> Unit,
    onChangeUpstreamBranch: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
    graphWidth: Dp,
    horizontalScrollState: ScrollState,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current

    scrollOnUncommittedChangesAppear(scrollState, hasUncommittedChanges)
    scrollOnNewCommitAdded(scrollState, commitList.commits)

    ScrollableLazyColumn(
        state = scrollState,
        modifier = Modifier
            .fillMaxSize()
            // The underlying composable assigned to the horizontal scroll bar won't be receiving the scroll events
            // because the commits list will consume the events, so this code tries to scroll manually when it detects
            // horizontal scrolling
            .onPointerEvent(PointerEventType.Scroll) { pointerEvent ->
                scope.launch {
                    val xScroll = pointerEvent.changes.map { it.scrollDelta.x }.sum()
                    horizontalScrollState.scrollBy(xScroll * HORIZONTAL_SCROLL_PIXELS_MULTIPLIER)
                }
            },
    ) {
        if (
            hasUncommittedChanges ||
            repositoryState.isMerging ||
            repositoryState.isRebasing ||
            repositoryState.isCherryPicking
        ) {
            item {
                Box(
                    modifier = Modifier.height(MaterialTheme.linesHeight.logCommitHeight)
                        .clipToBounds()
                        .fillMaxWidth()
                        .handMouseClickable { onAction(LogAction.UncommittedChangesSelected) }
                ) {
                    Box(modifier = Modifier.padding(start = REFS_COLUMN_WIDTH.dp)) {
                        UncommittedChangesGraphNode(
                            hasPreviousCommits = commitList.commits.isNotEmpty(),
                            isSelected = selectedItem is SelectedItem.UncommittedChanges,
                            modifier = Modifier.offset(-horizontalScrollState.value.dp)
                        )

                        UncommittedChangesLine(
                            graphWidth = graphWidth,
                            isSelected = selectedItem == SelectedItem.UncommittedChanges,
                            statusSummary = logState.statusSummary,
                            repositoryState = repositoryState,
                        )
                    }
                }
            }
        }

        // Setting a key makes the graph preserve the scroll position when a new line has been added on top (uncommitted changes)
        // Therefore, after popping a stash, the uncommitted changes wouldn't be visible and requires the user scrolling.
        // TODO This should be improved in case it's a dangling branch, shouldn't happen often but could be a thing
        val commitsInOrder = commitList.values.toList()
        val nowSeconds = System.currentTimeMillis() / 1000
        val timeLabels = HashMap<String, String>()
        var previousTimeLabel: String? = null
        commitsInOrder.forEach { commit ->
            val label = relativeTimeLabel(nowSeconds - commit.date)
            if (label != previousTimeLabel) {
                timeLabels[commit.hash] = label
                previousTimeLabel = label
            }
        }

        items(
            items = commitsInOrder,
            key = { commit ->
                commit.hash + commit.lane + branches[commit.hash].orEmpty().joinToString() + tags[commit.hash].orEmpty()
                    .joinToString()
            },
        )
        { graphNode ->
            val isStash = stashes.contains(graphNode.hash)
            CommitLine(
                timeLabel = timeLabels[graphNode.hash],
                graphWidth = graphWidth,
                graphNode = graphNode,
                isSelected = selectedCommit?.hash == graphNode.hash,
                showInAmend = logState.currentBranch?.hash == graphNode.hash && !hasUncommittedChanges,
                showAuthor = logState.showAuthor,
                showAuthorWithEmail = logState.showAuthorWithEmail,
                isStash = isStash,
                branches = branches[graphNode.hash].orEmpty(),
                tags = tags[graphNode.hash].orEmpty(),
                currentBranch = logState.currentBranch,
                matchesSearchFilter = searchFilter?.contains(graphNode),
                horizontalScrollState = horizontalScrollState,
                showCreateNewBranch = { onCreateBranch(graphNode.commit) },
                showCreateNewTag = { onCreateTag(graphNode.commit) },
                resetBranch = { onResetBranch(graphNode.commit) },
                groupBranchesWithRemotes = logState.groupBranchesWithRemotes,
                onMergeBranch = { onAction(LogAction.Merge(it)) },
                onDeleteBranch = { onAction(LogAction.DeleteBranch(it)) },
                onDeleteRemoteBranch = { onAction(LogAction.DeleteRemoteBranch(it)) },
                onCheckoutTag = { onAction(LogAction.CheckoutTag(it)) },
                onDeleteTag = { onAction(LogAction.DeleteTag(it)) },
                onPushToRemoteBranch = { onAction(LogAction.PushToRemoteBranch(it)) },
                onPullFromRemoteBranch = { onAction(LogAction.PullFromRemoteBranch(it)) },
                onRebaseBranch = { onAction(LogAction.Rebase(it)) },
                onRebaseInteractive = { onAction(LogAction.RebaseInteractive(graphNode.commit)) },
                onRevCommitSelected = { onAction(LogAction.CommitSelected(graphNode.commit, isStash)) },
                onChangeDefaultUpstreamBranch = { onChangeUpstreamBranch(it) },
                onRenameBranch = { onRenameBranch(it) },
                onDeleteStash = { onAction(LogAction.DeleteStash(graphNode.commit)) },
                onApplyStash = { onAction(LogAction.ApplyStash(graphNode.commit)) },
                onPopStash = { onAction(LogAction.PopStash(graphNode.commit)) },
                onShowStatusAmending = { onAction(LogAction.ShowStatusAmending) },
                onCheckoutCommit = { onAction(LogAction.CheckoutCommit(graphNode.commit)) },
                onRevertCommit = { onAction(LogAction.RevertCommit(graphNode.commit)) },
                onCherryPickCommit = { onAction(LogAction.CherryPickCommit(graphNode.commit)) },
                onCheckoutRemoteBranch = { onAction(LogAction.CheckoutRemoteBranch(it)) },
                onCheckoutBranch = { onAction(LogAction.CheckoutBranch(it)) },
                onCopyBranchNameToClipboard = {
                    scope.launch {
                        clipboard.setClipboardText(it.simpleName)
                    }
                },
            )
        }

        item {
            Box(modifier = Modifier.height(LOG_BOTTOM_PADDING.dp))
        }
    }
}

@Composable
private fun scrollOnUncommittedChangesAppear(
    scrollState: LazyListState,
    hasUncommittedChanges: Boolean
) {
    // On scrollstate/tab change this is reset to prevent triggering a scroll in other tabs
    val isFirst = remember(scrollState) { booleanArrayOf(true) }

    LaunchedEffect(scrollState, hasUncommittedChanges) {
        if (isFirst[0]) {
            isFirst[0] = false
            return@LaunchedEffect
        }

        if (hasUncommittedChanges && scrollState.firstVisibleItemIndex == 1) {
            scrollState.scrollToItem(0)
        }
    }
}

@Composable
private fun scrollOnNewCommitAdded(
    scrollState: LazyListState,
    commits: LinkedHashMap<String, GraphCommit>,
) {
    // On scrollstate/tab change this is reset to prevent triggering a scroll in other tabs
    val isFirst = remember(scrollState) { booleanArrayOf(true) }

    LaunchedEffect(scrollState, commits.keys.firstOrNull()) {
        if (isFirst[0]) {
            isFirst[0] = false
            return@LaunchedEffect
        }

        scrollState.scrollToItem(0)
    }
}


@Composable
fun GraphHeader(
    graphWidth: Dp,
    onPaddingChange: (Float) -> Unit,
    onShowSearch: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(MaterialTheme.colors.surface),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                modifier = Modifier
                    .width(REFS_COLUMN_WIDTH.dp)
                    .padding(start = 16.dp),
                text = "BRANCH / TAG",
                color = MaterialTheme.colors.onBackgroundSecondary,
                style = MaterialTheme.typography.caption.copy(fontSize = 11.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
            )

            Text(
                modifier = Modifier
                    .width(graphWidth)
                    .padding(start = 16.dp),
                text = "GRAPH",
                color = MaterialTheme.colors.onBackgroundSecondary,
                style = MaterialTheme.typography.caption.copy(fontSize = 11.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
            )

            val density = LocalDensity.current.density

            SimpleDividerLog(
                modifier = Modifier.draggable(
                    rememberDraggableState {
                        onPaddingChange(it / density) // Divide by density for screens with scaling > 1
                    }, Orientation.Horizontal
                ),
            )

            Text(
                modifier = Modifier
                    .padding(start = 16.dp)
                    .weight(1f),
                text = "COMMIT MESSAGE",
                color = MaterialTheme.colors.onBackgroundSecondary,
                style = MaterialTheme.typography.caption.copy(fontSize = 11.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
            )

            IconButton(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .handOnHover(),
                onClick = onShowSearch
            ) {
                Icon(
                    painterResource(Res.drawable.search),
                    modifier = Modifier.size(18.dp),
                    contentDescription = null,
                    tint = MaterialTheme.colors.onBackground,
                )
            }
        }
    }
}

@Composable
fun UncommittedChangesLine(
    graphWidth: Dp,
    isSelected: Boolean,
    repositoryState: RepositoryState,
    statusSummary: StatusSummary,
) {
    Row(
        modifier = Modifier
            .height(MaterialTheme.linesHeight.logCommitHeight)
            .padding(start = graphWidth)
            .backgroundIf(isSelected, MaterialTheme.colors.backgroundSelected)
            .padding(DIVIDER_WIDTH.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val text = when {
            repositoryState.isRebasing -> "Pending changes to rebase"
            repositoryState.isMerging -> "Pending changes to merge"
            repositoryState.isCherryPicking -> "Pending changes to cherry-pick"
            repositoryState.isReverting -> "Pending changes to revert"
            else -> "Uncommitted changes"
        }

        Text(
            text = "// WIP",
            style = MaterialTheme.typography.caption,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = colors[0],
            modifier = Modifier
                .padding(start = 12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors[0].copy(alpha = 0.18f))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )

        Text(
            text = text,
            fontStyle = FontStyle.Italic,
            modifier = Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.body2,
            maxLines = 1,
            color = MaterialTheme.colors.onBackground,
        )

        Spacer(modifier = Modifier.weight(1f))

        LogStatusSummary(
            statusSummary = statusSummary,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

@Composable
fun LogStatusSummary(statusSummary: StatusSummary, modifier: Modifier) {
    Row(
        modifier = modifier,
    ) {
        if (statusSummary.modifiedCount > 0) {
            SummaryEntry(
                count = statusSummary.modifiedCount,
                icon = Icons.Default.Edit,
                color = MaterialTheme.colors.modifyFile,
            )
        }

        if (statusSummary.addedCount > 0) {
            SummaryEntry(
                count = statusSummary.addedCount,
                icon = Icons.Default.Add,
                color = MaterialTheme.colors.addFile,
            )
        }

        if (statusSummary.deletedCount > 0) {
            SummaryEntry(
                count = statusSummary.deletedCount,
                icon = Icons.Default.Delete,
                color = MaterialTheme.colors.deleteFile,
            )
        }

        if (statusSummary.conflictingCount > 0) {
            SummaryEntry(
                count = statusSummary.conflictingCount,
                icon = Icons.Default.Warning,
                color = MaterialTheme.colors.conflictFile,
            )
        }
    }
}

@Composable
fun SummaryEntry(
    count: Int, icon: ImageVector, color: Color,
) {
    Row(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.onBackground,
        )

        Icon(
            imageVector = icon, tint = color, contentDescription = null, modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun CommitLine(
    timeLabel: String?,
    graphWidth: Dp,
    graphNode: GraphCommit,
    isSelected: Boolean,
    currentBranch: Branch?,
    showAuthor: Boolean,
    showAuthorWithEmail: Boolean,
    isStash: Boolean,
    showInAmend: Boolean,
    matchesSearchFilter: Boolean?,
    showCreateNewBranch: () -> Unit,
    showCreateNewTag: () -> Unit,
    resetBranch: () -> Unit,
    groupBranchesWithRemotes: Boolean,
    onApplyStash: () -> Unit,
    onPopStash: () -> Unit,
    onDeleteStash: () -> Unit,
    onMergeBranch: (Branch) -> Unit,
    onDeleteBranch: (Branch) -> Unit,
    onDeleteRemoteBranch: (Branch) -> Unit,
    onCheckoutTag: (Tag) -> Unit,
    onDeleteTag: (Tag) -> Unit,
    onPushToRemoteBranch: (Branch) -> Unit,
    onPullFromRemoteBranch: (Branch) -> Unit,
    onRebaseBranch: (Branch) -> Unit,
    onRevCommitSelected: () -> Unit,
    onRebaseInteractive: () -> Unit,
    onShowStatusAmending: () -> Unit,
    onCheckoutCommit: () -> Unit,
    onRevertCommit: () -> Unit,
    onCherryPickCommit: () -> Unit,
    onCheckoutRemoteBranch: (Branch) -> Unit,
    onCheckoutBranch: (Branch) -> Unit,
    onChangeDefaultUpstreamBranch: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
    onCopyBranchNameToClipboard: (Branch) -> Unit,
    horizontalScrollState: ScrollState,
    branches: List<Branch>,
    tags: List<Tag>,
) {
    val isLastCommitOfCurrentBranch = currentBranch?.hash == graphNode.hash

    ContextMenu(
        items = {
            if (isStash) {
                stashesContextMenuItems(
                    onApply = onApplyStash,
                    onPop = onPopStash,
                    onDelete = onDeleteStash,
                )
            } else {
                logContextMenu(
                    onShowStatusAmending = onShowStatusAmending,
                    onCheckoutCommit = onCheckoutCommit,
                    onCreateNewBranch = showCreateNewBranch,
                    onCreateNewTag = showCreateNewTag,
                    onRevertCommit = onRevertCommit,
                    onCherryPickCommit = onCherryPickCommit,
                    onRebaseInteractive = onRebaseInteractive,
                    onResetBranch = { resetBranch() },
                    isLastCommit = isLastCommitOfCurrentBranch,
                    showInAmend = showInAmend,
                )
            }
        },
    ) {
        val nodeColor = colors[graphNode.lane % colors.size]

        val rowHoverSource = remember { MutableInteractionSource() }
        val isRowHovered by rowHoverSource.collectIsHoveredAsState()

        Row(
            modifier = Modifier
                .height(MaterialTheme.linesHeight.logCommitHeight)
                .hoverable(rowHoverSource)
                .drawWithContent {
                    drawContent()
                    if (isRowHovered) {
                        drawRect(Color.White.copy(alpha = 0.05f))
                    }
                }
                .handMouseClickable { onRevCommitSelected() }
        ) {
            RefsColumn(
                nodeColor = nodeColor,
                isSelected = isSelected,
                isStash = isStash,
                branches = branches,
                tags = tags,
                currentBranch = currentBranch,
                groupBranchesWithRemotes = groupBranchesWithRemotes,
                onCheckoutBranch = { ref ->
                    if (ref.isRemote) {
                        onCheckoutRemoteBranch(ref)
                    } else {
                        onCheckoutBranch(ref)
                    }
                },
                onMergeBranch = onMergeBranch,
                onDeleteBranch = onDeleteBranch,
                onDeleteRemoteBranch = onDeleteRemoteBranch,
                onCheckoutTag = onCheckoutTag,
                onDeleteTag = onDeleteTag,
                onRebaseBranch = onRebaseBranch,
                onPushRemoteBranch = onPushToRemoteBranch,
                onPullRemoteBranch = onPullFromRemoteBranch,
                onChangeDefaultUpstreamBranch = onChangeDefaultUpstreamBranch,
                onRenameBranch = onRenameBranch,
                onCopyBranchNameToClipboard = onCopyBranchNameToClipboard,
            )

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Box {
                Row(
                    modifier = Modifier
                        .clipToBounds()
                        .fillMaxHeight()
                        .fillMaxWidth()
                        .offset(-horizontalScrollState.value.dp)
                ) {
                    CommitsGraph(
                        modifier = Modifier
                            .fillMaxHeight(),
                        plotCommit = graphNode,
                        isStash = isStash,
                        nodeColor = nodeColor,
                        isSelected = isSelected,
                        hasRefs = !isStash && (branches.isNotEmpty() || tags.isNotEmpty()),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .padding(start = graphWidth)
                    .fillMaxHeight()
                    .background(MaterialTheme.colors.background)
                    .background(nodeColor.copy(alpha = 0.03f))
                    .backgroundIf(isSelected, MaterialTheme.colors.backgroundSelected)
            ) {

                if (timeLabel != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.08f))
                    )

                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.caption.copy(fontSize = 10.sp),
                        color = MaterialTheme.colors.onBackgroundSecondary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colors.surface)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }

                if (matchesSearchFilter == true) {
                    Box(
                        modifier = Modifier
                            .padding(start = DIVIDER_WIDTH.dp)
                            .background(MaterialTheme.colors.secondary)
                            .fillMaxHeight()
                            .width(4.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 4.dp),
                ) {
                    CommitMessage(
                        graphCommit = graphNode,
                        matchesSearchFilter = matchesSearchFilter,
                        showAuthor = showAuthor,
                        showAuthorWithEmail = showAuthorWithEmail,
                    )
                }
            }
            }
        }
    }
}

/**
 * Column at the left of the graph that shows the branches and tags pointing to a commit (only the tip commit of each
 * branch has refs), with a line connecting them to the commit node, like GitKraken.
 */
@Composable
private fun RefsColumn(
    nodeColor: Color,
    isSelected: Boolean,
    isStash: Boolean,
    branches: List<Branch>,
    tags: List<Tag>,
    currentBranch: Branch?,
    groupBranchesWithRemotes: Boolean,
    onCheckoutBranch: (ref: Branch) -> Unit,
    onMergeBranch: (ref: Branch) -> Unit,
    onDeleteBranch: (ref: Branch) -> Unit,
    onDeleteRemoteBranch: (ref: Branch) -> Unit,
    onRebaseBranch: (ref: Branch) -> Unit,
    onCheckoutTag: (tag: Tag) -> Unit,
    onDeleteTag: (tag: Tag) -> Unit,
    onPushRemoteBranch: (ref: Branch) -> Unit,
    onPullRemoteBranch: (ref: Branch) -> Unit,
    onChangeDefaultUpstreamBranch: (ref: Branch) -> Unit,
    onRenameBranch: (ref: Branch) -> Unit,
    onCopyBranchNameToClipboard: (ref: Branch) -> Unit,
) {
    val density = LocalDensity.current.density

    Box(
        modifier = Modifier
            .width(REFS_COLUMN_WIDTH.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colors.background)
            .background(nodeColor.copy(alpha = 0.05f))
            .backgroundIf(isSelected, MaterialTheme.colors.backgroundSelected),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (isStash || (branches.isEmpty() && tags.isEmpty())) return@Box

        // Line that connects the chips with the commit node in the graph
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLine(
                color = nodeColor,
                start = Offset(0f, center.y),
                end = Offset(size.width, center.y),
                strokeWidth = 2f * density,
            )
        }

        val branchesGrouped = remember(groupBranchesWithRemotes, branches) {
            getBranchesGrouped(groupBranchesWithRemotes, branches)
        }

        // Like GitKraken, only one ref is shown and the rest are collapsed in a "+N" badge. The current branch goes
        // first, then local branches, tags and finally remote branches.
        val refs = remember(branchesGrouped, tags, currentBranch) {
            (tags.map { RefItem.TagRef(it) } + branchesGrouped.map { (branch, remote) -> RefItem.BranchRef(branch, remote) })
                .sortedBy { item ->
                    when {
                        item is RefItem.BranchRef && item.branch.isSameBranch(currentBranch) -> 0
                        item is RefItem.BranchRef && item.branch.isLocal -> 1
                        item is RefItem.TagRef -> 2
                        else -> 3
                    }
                }
        }

        val renderRef: @Composable (RefItem, Modifier) -> Unit = { item, chipModifier ->
            when (item) {
                is RefItem.TagRef -> TagChip(
                    outerModifier = chipModifier,
                    tag = item.tag,
                    color = nodeColor,
                    onCheckoutTag = { onCheckoutTag(item.tag) },
                    onDeleteTag = { onDeleteTag(item.tag) },
                )

                is RefItem.BranchRef -> BranchChip(
                    outerModifier = chipModifier,
                    branch = item.branch,
                    trackingRemoteBranch = item.trackingRemoteBranch,
                    color = nodeColor,
                    currentBranch = currentBranch,
                    isCurrentBranch = item.branch.isSameBranch(currentBranch),
                    onCheckoutBranch = { onCheckoutBranch(it) },
                    onMergeBranch = { onMergeBranch(it) },
                    onDeleteBranch = { onDeleteBranch(it) },
                    onDeleteRemoteBranch = { onDeleteRemoteBranch(it) },
                    onRebaseBranch = { onRebaseBranch(it) },
                    onPullRemoteBranch = { onPullRemoteBranch(it) },
                    onPushRemoteBranch = { onPushRemoteBranch(it) },
                    onChangeDefaultUpstreamBranch = { onChangeDefaultUpstreamBranch(it) },
                    onRenameBranch = { onRenameBranch(it) },
                    onCopyBranchNameToClipboard = { onCopyBranchNameToClipboard(it) },
                )
            }
        }

        val contextMenuTracker = remember { ContextMenuTracker() }
        val hoverSource = remember { MutableInteractionSource() }
        val isCellHovered by hoverSource.collectIsHoveredAsState()
        val popupHoverSource = remember { MutableInteractionSource() }
        val isPopupHovered by popupHoverSource.collectIsHoveredAsState()
        var cellPosition by remember { mutableStateOf(IntOffset.Zero) }
        var isExpanded by remember { mutableStateOf(false) }
        // Stays open while a context menu of one of its chips is shown
        val isAnyHovered = refs.size > 1 && (isCellHovered || isPopupHovered || contextMenuTracker.openCount > 0)

        // The small delay avoids closing the popover when the pointer moves from the cell to the popover
        LaunchedEffect(isAnyHovered) {
            if (isAnyHovered) {
                isExpanded = true
            } else {
                delay(120)
                isExpanded = false
            }
        }

        CompositionLocalProvider(LocalContextMenuTracker provides contextMenuTracker) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 4.dp)
                    .onGloballyPositioned { cellPosition = it.positionInWindow().round() }
                    .hoverable(hoverSource),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                renderRef(refs.first(), Modifier.weight(1f, fill = false))

                if (refs.size > 1) {
                    Box(
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colors.background)
                            .border(width = 2.dp, color = nodeColor, shape = RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "+${refs.size - 1}",
                            style = MaterialTheme.typography.caption,
                            color = MaterialTheme.colors.onBackground,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (isExpanded && refs.size > 1) {
                Popup(
                    popupPositionProvider = AtWindowOffsetProvider(cellPosition),
                    properties = PopupProperties(focusable = false),
                ) {
                    Surface(
                        modifier = Modifier.hoverable(popupHoverSource),
                        shape = RoundedCornerShape(8.dp),
                        elevation = 8.dp,
                        color = MaterialTheme.colors.surface,
                    ) {
                        Column(
                            modifier = Modifier
                                .width(IntrinsicSize.Max)
                                .widthIn(min = REFS_COLUMN_WIDTH.dp)
                                .padding(vertical = 4.dp),
                        ) {
                            for (item in refs) {
                                Box(modifier = Modifier.padding(vertical = 2.dp)) {
                                    renderRef(item, Modifier)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed interface RefItem {
    data class TagRef(val tag: Tag) : RefItem
    data class BranchRef(val branch: Branch, val trackingRemoteBranch: Branch?) : RefItem
}

@Composable
fun CommitMessage(
    graphCommit: GraphCommit,
    matchesSearchFilter: Boolean?,
    showAuthor: Boolean,
    showAuthorWithEmail: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxSize()
            .hoverable(
                // This modifier is added just to prevent committer tooltip is shown then it is underneath this message
                remember { MutableInteractionSource() },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val message = remember(graphCommit.hash) {
            graphCommit.commit.shortMessage
        }

        val description = remember(graphCommit.hash) {
            graphCommit.commit.message
                .replace("\r\n", "\n")
                .trim()
                .lineSequence()
                .drop(1)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(1)
                .firstOrNull()
                .orEmpty()
        }

        val messageColor = if (matchesSearchFilter == false || graphCommit.commit.parentCount > 1) {
            MaterialTheme.colors.onBackgroundSecondary
        } else {
            MaterialTheme.colors.onBackground
        }
        val descriptionColor = MaterialTheme.colors.onBackgroundSecondary.copy(alpha = 0.7f)

        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = messageColor)) { append(message) }

                if (description.isNotEmpty()) {
                    withStyle(SpanStyle(color = descriptionColor)) { append("   $description") }
                }
            },
            modifier = Modifier
                .padding(start = 8.dp, end = 16.dp)
                .weight(1f),
            style = MaterialTheme.typography.body2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (showAuthor) {
            val tooltipTime = graphCommit.date.toSmartSystemString(allowRelative = false, showTime = true)

            InstantTooltip(
                text = "$tooltipTime - ${graphCommit.author.formatted(true)}",
                modifier = Modifier.padding(horizontal = 16.dp),
                position = InstantTooltipPosition.LEFT,
            ) {
                Text(
                    text = graphCommit.author.formatted(showEmail = showAuthorWithEmail),
                    style = MaterialTheme.typography.caption,
                    color = MaterialTheme.colors.onBackgroundSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

fun getBranchesGrouped(groupBranches: Boolean, branches: List<Branch>): List<Pair<Branch, Branch?>> {
    return if (groupBranches) {
        val branchesToSkip = mutableListOf<Branch>()

        branches.mapNotNull { branch ->
            if (branchesToSkip.contains(branch)) {
                return@mapNotNull null
            }

            val trackingBranch = branch.trackingBranch
            val trackingRemoteBranch = if (branch.matchesTrackingBranchName && trackingBranch != null) {
                val remoteBranchInSameCommit = branches.firstOrNull {
                    it.isRemote && it.remoteName == trackingBranch.remote &&
                            it.simpleName == trackingBranch.branch
                }

                if (remoteBranchInSameCommit != null) {
                    branchesToSkip.add(remoteBranchInSameCommit)
                    remoteBranchInSameCommit
                } else {
                    null
                }
            } else {
                null
            }

            branch to trackingRemoteBranch
        }
    } else {
        branches.map { it to (null as Branch?) }
    }
}

@Composable
fun DividerLog(modifier: Modifier, graphWidth: Dp) {
    Box(
        modifier = Modifier
            .padding(start = graphWidth)
            .width(DIVIDER_WIDTH.dp)
            .then(modifier)
            .pointerHoverIcon(resizePointerIconEast)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(2.dp)
                .background(color = MaterialTheme.colors.onBackground.copy(alpha = 0.2F))
                .align(Alignment.Center)
        )
    }
}

@Composable
fun SimpleDividerLog(modifier: Modifier) {
    DividerLog(modifier, graphWidth = 0.dp)
}


@Composable
fun CommitsGraph(
    modifier: Modifier = Modifier,
    plotCommit: GraphCommit,
    isStash: Boolean,
    nodeColor: Color,
    isSelected: Boolean,
    hasRefs: Boolean = false,
) {
    val passingLanes = plotCommit.passingLanes
    val forkingOffLanes = plotCommit.forkingOffLanes
    val mergingLanes = plotCommit.mergingLanes
    val density = LocalDensity.current.density
    val laneWidthWithDensity = remember(density) {
        LANE_WIDTH * density
    }

    Box(
        modifier = modifier
            .background(nodeColor.copy(alpha = 0.08f))
            .backgroundIf(isSelected, MaterialTheme.colors.backgroundSelected)
            .fillMaxHeight(),
        contentAlignment = Alignment.CenterStart,
    ) {

        val itemPosition = plotCommit.lane
        val arcsAngleMultiplier = 0.50F

        val hasMergeAndForkOff = forkingOffLanes.isNotEmpty() && mergingLanes.isNotEmpty()

        val laneHeightModifier = if (hasMergeAndForkOff) {
            2f
        } else {
            0f
        }

        Canvas(
            modifier = Modifier.fillMaxSize()
        ) {
            clipRect {
                if (hasRefs) {
                    // Connects the node with its branch/tag chips in the refs column
                    drawLine(
                        color = colors[itemPosition % colors.size],
                        start = Offset(0f, this.center.y),
                        end = Offset(laneWidthWithDensity * (itemPosition + 1), this.center.y),
                        strokeWidth = 2f * density,
                    )
                }

                if (plotCommit.childCount > 0) {
                    drawLine(
                        color = colors[itemPosition % colors.size],
                        start = Offset(laneWidthWithDensity * (itemPosition + 1), this.center.y),
                        end = Offset(laneWidthWithDensity * (itemPosition + 1), 0f),
                        strokeWidth = 2f * density,
                    )
                }

                forkingOffLanes.forEach { plotLane ->

                    val x1 = laneWidthWithDensity * (itemPosition + 1)
                    val x2 = laneWidthWithDensity * (plotLane + 1) - (laneWidthWithDensity * arcsAngleMultiplier)
                    val x3 = laneWidthWithDensity * (plotLane + 1)
                    val y1 = this@clipRect.center.y - (laneHeightModifier * density)
                    val y2 = this@clipRect.center.y - (laneWidthWithDensity * arcsAngleMultiplier)
                    val y3 = 0F
                    val startAngle = 90F
                    val sweepAngleDegrees = -90F

                    val arcRect = Rect(x2, y2, x3, y1)

                    graphArc(x1, y1, x2, arcRect, startAngle, sweepAngleDegrees, x3, y3, plotLane, density)
                }

                mergingLanes.forEach { plotLane ->
                    val direction = if (plotLane < itemPosition) {
                        ARC_DIRECTION_LEFT
                    } else {
                        ARC_DIRECTION_RIGHT
                    }

                    val x1 = laneWidthWithDensity * (itemPosition + 1)
                    val x2 =
                        laneWidthWithDensity * (plotLane + 1) + (laneWidthWithDensity * arcsAngleMultiplier * direction * -1)
                    val x3 = laneWidthWithDensity * (plotLane + 1)
                    val y1 = this@clipRect.center.y + (laneHeightModifier * density)
                    val y2 = this@clipRect.center.y + (laneWidthWithDensity * arcsAngleMultiplier)
                    val y3 = this@clipRect.size.height
                    val startAngle = 270F
                    val sweepAngleDegrees = 90F * direction

                    val arcRect = if (plotLane < itemPosition) {
                        Rect(x3, y1, x2, y2)
                    } else {
                        Rect(x2, y1, x3, y2)
                    }

                    graphArc(x1, y1, x2, arcRect, startAngle, sweepAngleDegrees, x3, y3, plotLane, density)
                }

                if (plotCommit.commit.parentCount > 0) {
                    drawLine(
                        color = colors[itemPosition % colors.size],
                        start = Offset(laneWidthWithDensity * (itemPosition + 1), this.center.y),
                        end = Offset(laneWidthWithDensity * (itemPosition + 1), this.size.height),
                        strokeWidth = 2f * density,
                    )
                }

                passingLanes.forEach { plotLane ->
                    drawLine(
                        color = colors[plotLane % colors.size],
                        start = Offset(laneWidthWithDensity * (plotLane + 1), 0f),
                        end = Offset(laneWidthWithDensity * (plotLane + 1), this.size.height),
                        strokeWidth = 2f * density,
                    )
                }
            }
        }

        CommitNode(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = ((itemPosition + 1) * 30 - 15).dp),
            author = plotCommit.author,
            isMerge = plotCommit.commit.parentCount > 1,
            isStash = isStash,
            color = nodeColor,
        )
    }
}

private fun DrawScope.graphArc(
    x1: Float,
    y1: Float,
    x2: Float,
    arcRect: Rect,
    startAngle: Float,
    sweepAngleDegrees: Float,
    x3: Float,
    y3: Float,
    plotLane: Int,
    density: Float
) {
    val path = Path().apply {
        moveTo(x1, y1)
        lineTo(x2, y1)
        arcTo(
            rect = arcRect,
            startAngleDegrees = startAngle,
            sweepAngleDegrees = sweepAngleDegrees,
            forceMoveTo = false
        )
        lineTo(x3, y3)
    }

    drawPath(
        path = path,
        color = colors[plotLane % colors.size],
        style = Stroke(width = 2f * density)
    )
}

@Composable
fun CommitNode(
    modifier: Modifier = Modifier,
    author: Identity,
    isMerge: Boolean,
    isStash: Boolean,
    color: Color,
) {
    if (isStash) {
        Box(
            modifier = modifier
                .size(22.dp)
                .border(2.dp, color, shape = CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colors.background),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(Res.drawable.stash),
                modifier = Modifier.size(14.dp),
                contentDescription = null,
                colorFilter = ColorFilter.tint(color),
            )
        }
    } else {
        val shape = CircleShape

        if (isMerge) {
            Box(
                modifier = modifier
                    .size(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colors.background)
                        .border(3.dp, color, CircleShape)
                )
            }
            return
        }

        InstantTooltip(
            author.toString(),
            position = InstantTooltipPosition.RIGHT,
        ) {
            Box(
                modifier = modifier
                    .size(22.dp)
                    .border(2.dp, color, shape = shape)
                    .clip(shape)
            ) {
                AvatarImage(
                    modifier = Modifier.fillMaxSize(),
                    personIdent = author,
                    shape = shape,
                    color = color,
                )
            }
        }
    }
}

@Composable
fun UncommittedChangesGraphNode(
    modifier: Modifier = Modifier,
    hasPreviousCommits: Boolean,
    isSelected: Boolean,
) {
    val density = LocalDensity.current.density

    val laneWidthWithDensity = remember(density) {
        LANE_WIDTH * density
    }
    Box(
        modifier = modifier
            .backgroundIf(isSelected, MaterialTheme.colors.backgroundSelected)
    ) {
        Canvas(
            modifier = Modifier.fillMaxSize()
        ) {
            clipRect {
                val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                    floatArrayOf(4f * density, 4f * density)
                )

                if (hasPreviousCommits) drawLine(
                    color = colors[0],
                    start = Offset(laneWidthWithDensity, this.center.y),
                    end = Offset(laneWidthWithDensity, this.size.height),
                    strokeWidth = 2f * density,
                    pathEffect = dash,
                )

                drawCircle(
                    color = colors[0].copy(alpha = 0.18f),
                    radius = 11f * density,
                    center = Offset(laneWidthWithDensity, this.center.y),
                )
                drawCircle(
                    color = colors[0],
                    radius = 10f * density,
                    center = Offset(laneWidthWithDensity, this.center.y),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2f * density,
                        pathEffect = dash,
                    ),
                )
            }
        }
    }
}

@Composable
fun BranchChip(
    modifier: Modifier = Modifier,
    outerModifier: Modifier = Modifier,
    trackingRemoteBranch: Branch?,
    isCurrentBranch: Boolean = false,
    branch: Branch,
    currentBranch: Branch?,
    onCheckoutBranch: (Branch) -> Unit,
    onMergeBranch: (Branch) -> Unit,
    onDeleteBranch: (Branch) -> Unit,
    onDeleteRemoteBranch: (Branch) -> Unit,
    onRebaseBranch: (Branch) -> Unit,
    onPushRemoteBranch: (Branch) -> Unit,
    onPullRemoteBranch: (Branch) -> Unit,
    onChangeDefaultUpstreamBranch: (Branch) -> Unit,
    onCopyBranchNameToClipboard: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
    color: Color,
) {
    val remoteBranchIconColor = Color(0xFFbd9b46)
    val contextMenuItemsList = {
        branchContextMenuItems(
            branch = branch,
            currentBranch = currentBranch,
            isCurrentBranch = isCurrentBranch,
            isLocal = branch.isLocal,
            onCheckoutBranch = onCheckoutBranch,
            onMergeBranch = onMergeBranch,
            onDeleteBranch = onDeleteBranch,
            onDeleteRemoteBranch = onDeleteRemoteBranch,
            onRebaseBranch = onRebaseBranch,
            onPushToRemoteBranch = onPushRemoteBranch,
            onPullFromRemoteBranch = onPullRemoteBranch,
            onChangeDefaultUpstreamBranch = onChangeDefaultUpstreamBranch,
            onRenameBranch = onRenameBranch,
            onCopyBranchNameToClipboard = onCopyBranchNameToClipboard,
        )
    }
    val remoteContextMenuItemsList = {
        if (trackingRemoteBranch != null) {
            branchContextMenuItems(
                branch = trackingRemoteBranch,
                currentBranch = currentBranch,
                isCurrentBranch = isCurrentBranch,
                isLocal = false,
                onCheckoutBranch = onCheckoutBranch,
                onMergeBranch = onMergeBranch,
                onDeleteBranch = onDeleteBranch,
                onDeleteRemoteBranch = onDeleteRemoteBranch,
                onRebaseBranch = onRebaseBranch,
                onPushToRemoteBranch = onPushRemoteBranch,
                onPullFromRemoteBranch = onPullRemoteBranch,
                onChangeDefaultUpstreamBranch = onChangeDefaultUpstreamBranch,
                onRenameBranch = onRenameBranch,
                onCopyBranchNameToClipboard = onCopyBranchNameToClipboard,
            )
        } else {
            emptyList()
        }
    }

    val endingContent: @Composable RowScope.() -> Unit = {
        val sizeMultiplierCurrentBranch by animateFloatAsState(if (isCurrentBranch) 1f else 0f)
        val refIconTint = MaterialTheme.colors.onBackground.copy(alpha = 0.85f)

        Icon(
            painter = painterResource(Res.drawable.location),
            contentDescription = null,
            modifier = Modifier
                .size((18 * sizeMultiplierCurrentBranch).dp)
                .padding(end = (6 * sizeMultiplierCurrentBranch).dp),
            tint = MaterialTheme.colors.primaryVariant,
        )

        // Like GitKraken: a laptop means the branch exists locally, a cloud that it exists in the remote
        if (branch.isLocal) {
            Icon(
                painter = painterResource(Res.drawable.computer),
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp).size(16.dp),
                tint = refIconTint,
            )
        }

        if (branch.isRemote) {
            Icon(
                painter = painterResource(Res.drawable.cloud),
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp).size(16.dp),
                tint = refIconTint,
            )
        } else if (trackingRemoteBranch != null) {
            val tooltipText = buildAnnotatedString {
                val branchNameStyle = SpanStyle(fontWeight = FontWeight.SemiBold)
                val defaultStyle = SpanStyle(fontWeight = FontWeight.Normal)

                this.pushStyle(style = defaultStyle)
                this.append("Local branch ")

                this.pushStyle(style = branchNameStyle)
                this.append(branch.simpleName)

                this.pushStyle(style = SpanStyle(fontWeight = FontWeight.Normal))
                this.append(" is up to date with remote branch ")

                this.pushStyle(style = branchNameStyle)
                this.append(trackingRemoteBranch.simpleNameWithRemote)
            }

            InstantTooltip(
                text = tooltipText,
                position = InstantTooltipPosition.RIGHT,
            ) {
                ContextMenu(
                    items = remoteContextMenuItemsList,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.cloud),
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp).size(16.dp),
                        tint = refIconTint,
                    )
                }
            }
        }
    }

    Chip(
        outerModifier = outerModifier,
        modifier = modifier.draggable(
            rememberDraggableState {

            },
            orientation = Orientation.Vertical,
        ),
        color = color,
        iconBackgroundColor = if (branch.isLocal) color else remoteBranchIconColor,
        text = branch.simpleName,
        icon = if (branch.isLocal) Res.drawable.branch else Res.drawable.cloud,
        showLeadingIcon = false,
        onCheckoutRef = { onCheckoutBranch(branch) },
        contextMenuItemsList = contextMenuItemsList,
        endingContent = endingContent,
    )
}

val Branch.logName: String
    get() = when {
        this.name == Constants.HEAD -> {
            this.name
        }

        this.isRemote -> {
            name.replace("refs/remotes/", "")
        }

        else -> {
            val split = this.name.split("/")
            split.takeLast(split.size - LOCAL_PREFIX_LENGTH).joinToString("/")
        }
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TagChip(
    modifier: Modifier = Modifier,
    outerModifier: Modifier = Modifier,
    tag: Tag,
    onCheckoutTag: () -> Unit,
    onDeleteTag: () -> Unit,
    color: Color,
) {
    val contextMenuItemsList = {
        tagContextMenuItems(
            onCheckoutTag = onCheckoutTag,
            onDeleteTag = onDeleteTag,
        )
    }

    Chip(
        modifier = modifier,
        outerModifier = outerModifier,
        text = tag.simpleName,
        icon = Res.drawable.tag,
        onCheckoutRef = onCheckoutTag,
        contextMenuItemsList = contextMenuItemsList,
        color = color,
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun Chip(
    modifier: Modifier = Modifier,
    outerModifier: Modifier = Modifier,
    text: String,
    icon: DrawableResource,
    color: Color,
    iconBackgroundColor: Color = color,
    showLeadingIcon: Boolean = true,
    onCheckoutRef: () -> Unit,
    contextMenuItemsList: () -> List<ContextMenuElement>,
    endingContent: @Composable RowScope.() -> Unit = {},
) {
    Box(
        modifier = outerModifier
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colors.background)
            .background(color.copy(alpha = 0.22f))
            .border(width = 1.dp, color = color.copy(alpha = 0.35f), shape = RoundedCornerShape(6.dp))
            .combinedClickable(onDoubleClick = onCheckoutRef, onClick = {})
            .handOnHover()
    ) {
        ContextMenu(
            items = contextMenuItemsList
        ) {
            Row(
                modifier = modifier,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showLeadingIcon) {
                    Box(modifier = Modifier.background(color = iconBackgroundColor)) {
                        Icon(
                            modifier = Modifier
                                .padding(6.dp)
                                .size(14.dp),
                            painter = painterResource(icon),
                            contentDescription = null,
                            tint = MaterialTheme.colors.background,
                        )
                    }
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.body2.copy(fontSize = 12.sp),
                    color = MaterialTheme.colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                        .padding(start = if (showLeadingIcon) 6.dp else 8.dp, end = 6.dp)
                )

                endingContent()
            }
        }
    }
}

private fun relativeTimeLabel(secondsAgo: Long): String {
    val minutes = secondsAgo / 60
    val hours = minutes / 60
    val days = hours / 24

    return when {
        hours < 1 -> "Less than 1 hour ago"
        hours == 1L -> "1 hour ago"
        hours < 24 -> "$hours hours ago"
        days == 1L -> "1 day ago"
        days < 30 -> "$days days ago"
        days < 365 -> "${days / 30} months ago"
        else -> "${days / 365} years ago"
    }
}
