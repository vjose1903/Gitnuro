package com.jetpackduba.gitnuro.ui.components

import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.AlertDialog
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.shape.RoundedCornerShape
import com.jetpackduba.gitnuro.ui.context_menu.ContextMenu
import com.jetpackduba.gitnuro.ui.context_menu.ContextMenuElement
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.v2.maxScrollOffset
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jetpackduba.gitnuro.app.generated.resources.Res
import com.jetpackduba.gitnuro.app.generated.resources.close
import com.jetpackduba.gitnuro.app.generated.resources.folder
import com.jetpackduba.gitnuro.theme.onBackgroundSecondary
import com.jetpackduba.gitnuro.extensions.handMouseClickable
import com.jetpackduba.gitnuro.extensions.handOnHover
import com.jetpackduba.gitnuro.extensions.onMiddleMouseButtonClick
import com.jetpackduba.gitnuro.ui.components.tooltip.DelayedTooltip
import com.jetpackduba.gitnuro.ui.components.tooltip.InstantTooltip
import com.jetpackduba.gitnuro.ui.drag_sorting.HorizontalDraggableItem
import com.jetpackduba.gitnuro.ui.drag_sorting.horizontalDragContainer
import com.jetpackduba.gitnuro.ui.drag_sorting.rememberHorizontalDragDropState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun <T : TabInformationProvider> TabsRow(
    tabs: List<TabInformation<T>>,
    defaultTabName: String,
    currentTab: TabInformation<T>?,
    onTabSelected: (TabInformation<T>) -> Unit,
    onTabClosed: (TabInformation<T>) -> Unit,
    onMoveTab: (Int, Int) -> Unit,
    onAddNewTab: () -> Unit,
) {
    var renameTarget by remember { mutableStateOf<String?>(null) }
    val latestTabs by rememberUpdatedState(tabs)
    var draggedTab by remember { mutableStateOf<TabInformation<T>?>(null) }
    var tabsBeforeDrag by remember { mutableStateOf<List<TabInformation<T>>>(emptyList()) }
    val dropScope = rememberCoroutineScope()

    fun pathOf(tab: TabInformation<T>): String? = tab.extraInfo.value

    fun moveNextToGroup(tab: TabInformation<T>, groupId: String) {
        val group = TabGroupsStore.groups.firstOrNull { it.id == groupId } ?: return
        val from = tabs.indexOf(tab)
        val lastMember = tabs.indexOfLast { it != tab && pathOf(it) in group.paths }
        if (from < 0 || lastMember < 0) return
        val to = if (from < lastMember) lastMember else lastMember + 1
        if (to != from) onMoveTab(from, to)
    }

    // Dropping a tab between two tabs of a group makes it join the group; dropping it away from its own group makes it
    // leave (same behaviour as Chrome). It's evaluated once the drag finished, with the final order of the tabs.
    fun applyGroupDrop() {
        val tab = draggedTab ?: return
        draggedTab = null

        dropScope.launch {
            delay(80) // Let the new order of the tabs reach the list

            val list = latestTabs
            val index = list.indexOf(tab)
            val path = pathOf(tab)
            if (index < 0 || path == null) return@launch

            val before = list.getOrNull(index - 1)?.let { TabGroupsStore.groupOf(pathOf(it)) }
            val after = list.getOrNull(index + 1)?.let { TabGroupsStore.groupOf(pathOf(it)) }
            val own = TabGroupsStore.groupOf(path)

            // Groups whose tabs were crossed while dragging, and that now are right next to the dragged tab
            val originalIndex = tabsBeforeDrag.indexOf(tab)
            val crossedGroups = if (originalIndex >= 0) {
                val range = if (originalIndex < index) originalIndex + 1..index else index until originalIndex
                tabsBeforeDrag.slice(range.first.coerceAtLeast(0)..range.last.coerceAtMost(tabsBeforeDrag.lastIndex))
                    .filter { it != tab }
                    .mapNotNull { TabGroupsStore.groupOf(pathOf(it)) }
                    .map { it.id }
                    .toSet()
            } else emptySet()
            val joinedByCrossing = listOfNotNull(before, after).firstOrNull {
                it.id in crossedGroups && it.id != own?.id
            }

            when {
                joinedByCrossing != null -> TabGroupsStore.addToGroup(path, joinedByCrossing.id)

                before != null && before.id == after?.id -> {
                    if (own?.id != before.id) TabGroupsStore.addToGroup(path, before.id)
                }

                own != null && before?.id != own.id && after?.id != own.id -> {
                    TabGroupsStore.removePath(path)
                }
            }
        }
    }

    fun tabMenu(tab: TabInformation<T>): List<ContextMenuElement> {
        val path = pathOf(tab) ?: return emptyList()
        val current = TabGroupsStore.groupOf(path)
        val items = mutableListOf<ContextMenuElement>()

        items += ContextMenuElement.ContextTextEntry(
            label = "Add tab to new group",
            onClick = {
                val group = TabGroupsStore.createGroup(path)
                renameTarget = group.id
            },
        )

        TabGroupsStore.groups.filter { it.id != current?.id }.forEach { group ->
            items += ContextMenuElement.ContextTextEntry(
                label = "Add to group: ${group.name.ifEmpty { "(unnamed)" }}",
                onClick = {
                    TabGroupsStore.addToGroup(path, group.id)
                    moveNextToGroup(tab, group.id)
                },
            )
        }

        if (current != null) {
            items += ContextMenuElement.ContextTextEntry(
                label = "Remove from group",
                onClick = { TabGroupsStore.removePath(path) },
            )
        }

        return items
    }

    val stateHorizontal = rememberLazyListState()
    val scrollAdapter = rememberScrollbarAdapter(stateHorizontal)

    val canBeScrolled by remember {
        derivedStateOf {
            val layoutInfo = stateHorizontal.layoutInfo
            val visibleItemsInfo = layoutInfo.visibleItemsInfo
            if (layoutInfo.totalItemsCount == 0) {
                false
            } else {
                val firstVisibleItem = visibleItemsInfo.first()
                val lastVisibleItem = visibleItemsInfo.last()

                val viewportHeight = layoutInfo.viewportEndOffset + layoutInfo.viewportStartOffset

                !(firstVisibleItem.index == 0 &&
                        firstVisibleItem.offset == 0 &&
                        lastVisibleItem.index + 1 == layoutInfo.totalItemsCount &&
                        lastVisibleItem.offset + lastVisibleItem.size <= viewportHeight)
            }
        }
    }

    Column {
        if (canBeScrolled) {
            DelayedTooltip(
                "\"Shift + Mouse wheel\" to scroll"
            ) {
                HorizontalScrollbar(
                    modifier = Modifier
                        .fillMaxWidth(),
                    adapter = scrollAdapter
                )
            }
        }


        val dragDropState = rememberHorizontalDragDropState(stateHorizontal) { fromIndex, toIndex ->
            onMoveTab(fromIndex, toIndex)
        }

        Row {
            LazyRow(
                modifier = Modifier
                    .height(36.dp)
                    .weight(1f, false)
                    .horizontalDragContainer(
                        dragDropState = dragDropState,
                        onDragEnded = { applyGroupDrop() },
                        onDraggedItem = {
                            val tab = tabs.getOrNull(it)
                            draggedTab = tab
                            tabsBeforeDrag = tabs

                            if (tab != null) {
                                onTabSelected(tab)
                            }
                        },
                    ),
                state = stateHorizontal,
            ) {
                itemsIndexed(
                    items = tabs,
                    key = { _, tab -> tab.data }
                ) { index, tab ->
                    HorizontalDraggableItem(dragDropState, index) { _ ->
                        val tooltip by tab.extraInfo.collectAsState()
                        val tabName by tab.name.collectAsState()

                        val group = TabGroupsStore.groupOf(tooltip)
                        val previousGroup = TabGroupsStore.groupOf(tabs.getOrNull(index - 1)?.extraInfo?.value)
                        val isSelected = currentTab == tab
                        val isHidden = group != null && group.collapsed

                        Row(modifier = Modifier.fillMaxHeight()) {
                            if (group != null && group.id != previousGroup?.id) {
                                TabGroupChip(group = group, onRename = { renameTarget = group.id })
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visible = !isHidden,
                                enter = androidx.compose.animation.expandHorizontally(
                                    animationSpec = androidx.compose.animation.core.tween(220),
                                ) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)),
                                exit = androidx.compose.animation.shrinkHorizontally(
                                    animationSpec = androidx.compose.animation.core.tween(220),
                                ) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)),
                            ) {
                                ContextMenu(items = { tabMenu(tab) }) {
                                    InstantTooltip(tooltip) {
                                        Tab(
                                            modifier = Modifier,
                                            title = tabName ?: defaultTabName,
                                            isSelected = isSelected,
                                            groupColor = group?.composeColor,
                                            onClick = {
                                                onTabSelected(tab)
                                            },
                                            onCloseTab = {
                                                pathOf(tab)?.let { TabGroupsStore.removePath(it) }
                                                onTabClosed(tab)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = {
                    onAddNewTab()
                },
                modifier = Modifier
                    .size(36.dp)
                    .handOnHover()
                    .align(Alignment.CenterVertically),
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colors.primaryVariant,
                )
            }
        }
    }

    val renaming = TabGroupsStore.groups.firstOrNull { it.id == renameTarget }
    if (renaming != null) {
        TabGroupDialog(group = renaming, onClose = { renameTarget = null })
    }

    LaunchedEffect(currentTab) {
        val currentTabOffset = stateHorizontal
            .layoutInfo
            .visibleItemsInfo
            .firstOrNull { info -> info.key == currentTab?.data }
            ?.offset

        val isCurrentTabVisible = (currentTabOffset ?: -1) >= 0

        if (!isCurrentTabVisible) {
            stateHorizontal.animateScrollToItem(tabs.indexOf(currentTab))
        }
    }
}

@Composable
fun Tab(
    modifier: Modifier,
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onCloseTab: () -> Unit,
    groupColor: Color? = null,
) {
    val hoverInteraction = remember { MutableInteractionSource() }
    val isHovered by hoverInteraction.collectIsHoveredAsState()

    val backgroundColor = when {
        isSelected -> MaterialTheme.colors.surface
        isHovered -> MaterialTheme.colors.surface.copy(alpha = 0.5f)
        else -> MaterialTheme.colors.background
    }

    Box(
        modifier = modifier
            .widthIn(min = 180.dp)
            .width(IntrinsicSize.Max)
            .fillMaxHeight()
            .hoverable(hoverInteraction)
            .handMouseClickable { onClick() }
            .onMiddleMouseButtonClick {
                onCloseTab()
            }
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            .background(backgroundColor),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(
                painterResource(Res.drawable.folder),
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colors.primaryVariant else MaterialTheme.colors.onBackgroundSecondary,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(16.dp),
            )

            Text(
                text = title,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .weight(1f)
                    .widthIn(max = 720.dp),
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.body2,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colors.onBackground,
                maxLines = 1,
                softWrap = false,
            )

            IconButton(
                onClick = onCloseTab,
                enabled = isHovered || isSelected,
                modifier = Modifier
                    .alpha(if (isHovered || isSelected) 1f else 0f)
                    .padding(horizontal = 8.dp)
                    .size(14.dp)
            ) {
                Icon(
                    painterResource(Res.drawable.close),
                    contentDescription = null,
                    tint = MaterialTheme.colors.onBackground
                )
            }
        }

        if (isSelected || groupColor != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(if (isSelected) 3.dp else 2.dp)
                    .background(groupColor ?: MaterialTheme.colors.primaryVariant)
            )
        }
    }
}


@Composable
private fun TabGroupChip(group: TabGroup, onRename: () -> Unit) {
    fun menu(): List<ContextMenuElement> {
        val items = mutableListOf<ContextMenuElement>()
        items += ContextMenuElement.ContextTextEntry(label = "Rename group", onClick = onRename)
        items += ContextMenuElement.ContextTextEntry(
            label = if (group.collapsed) "Expand group" else "Collapse group",
            onClick = { TabGroupsStore.toggleCollapsed(group.id) },
        )
        items += ContextMenuElement.ContextSeparator
        TAB_GROUP_COLORS.forEach { (colorName, colorValue) ->
            items += ContextMenuElement.ContextTextEntry(
                label = colorName,
                dotColor = Color(colorValue),
                dotSelected = colorValue == group.color,
                onClick = { TabGroupsStore.setColor(group.id, colorValue) },
            )
        }
        items += ContextMenuElement.ContextSeparator
        items += ContextMenuElement.ContextTextEntry(label = "Ungroup", onClick = { TabGroupsStore.ungroup(group.id) })
        return items
    }

    Box(
        modifier = Modifier.fillMaxHeight().padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        ContextMenu(items = { menu() }) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(group.composeColor)
                    .handMouseClickable { TabGroupsStore.toggleCollapsed(group.id) }
                    .padding(horizontal = if (group.name.isEmpty()) 8.dp else 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (group.name.isEmpty()) "  " else group.name,
                    style = MaterialTheme.typography.body2,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF202124),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun TabGroupDialog(group: TabGroup, onClose: () -> Unit) {
    var name by remember(group.id) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(group.name, androidx.compose.ui.text.TextRange(group.name.length))) }
    var color by remember(group.id) { mutableStateOf(group.color) }
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }

    fun save() {
        TabGroupsStore.rename(group.id, name.text)
        TabGroupsStore.setColor(group.id, color)
        onClose()
    }

    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        DialogBox(modifier = Modifier.width(380.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "Tab group",
                    style = MaterialTheme.typography.h6,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colors.onBackground,
                )

                Text(
                    text = "Give it a name and a color to find your repositories faster.",
                    style = MaterialTheme.typography.body2,
                    color = MaterialTheme.colors.onBackgroundSecondary,
                )

                // Name field with the live preview of the group chip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colors.background)
                        .border(1.dp, Color(color).copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(12.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Color(color)),
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        if (name.text.isEmpty()) {
                            Text(
                                "Group name",
                                style = MaterialTheme.typography.body1,
                                color = MaterialTheme.colors.onBackgroundSecondary,
                            )
                        }
                        androidx.compose.foundation.text.BasicTextField(
                            value = name,
                            onValueChange = { name = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.body1.copy(color = MaterialTheme.colors.onBackground),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(color)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onPreviewKeyEvent {
                                    if (it.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) {
                                        when (it.key) {
                                            androidx.compose.ui.input.key.Key.Enter -> { save(); true }
                                            androidx.compose.ui.input.key.Key.Escape -> { onClose(); true }
                                            else -> false
                                        }
                                    } else false
                                },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TAB_GROUP_COLORS.forEach { (colorName, value) ->
                        val selected = value == color
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .border(
                                    width = 2.dp,
                                    color = if (selected) MaterialTheme.colors.onBackground else Color.Transparent,
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                )
                                .padding(3.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(Color(value))
                                .handMouseClickable { color = value },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.body2,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colors.onBackgroundSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .handMouseClickable { onClose() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )

                    PrimaryButton(text = "Save", onClick = { save() })
                }
            }
        }
    }

    LaunchedEffect(group.id) { focusRequester.requestFocus() }
}
