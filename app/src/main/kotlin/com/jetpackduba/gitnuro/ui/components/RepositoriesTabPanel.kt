package com.jetpackduba.gitnuro.ui.components

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.ui.layout.onSizeChanged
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
    var dragIndex by remember { mutableStateOf<Int?>(null) }
    var dragDelta by remember { mutableStateOf(0f) }
    var dragStartX by remember { mutableStateOf(0f) }
    var dragGroupId by remember { mutableStateOf<String?>(null) }
    val chipWidths = remember { mutableMapOf<String, Int>() }

    fun pathOf(tab: TabInformation<T>): String? = tab.extraInfo.value

    fun moveNextToGroup(tab: TabInformation<T>, groupId: String) {
        val group = TabGroupsStore.groups.firstOrNull { it.id == groupId } ?: return
        val from = tabs.indexOf(tab)
        val lastMember = tabs.indexOfLast { it != tab && pathOf(it) in group.paths }
        if (from < 0 || lastMember < 0) return
        val to = if (from < lastMember) lastMember else lastMember + 1
        if (to != from) onMoveTab(from, to)
    }

    fun groupOfTab(tab: TabInformation<T>?): TabGroup? = tab?.let { TabGroupsStore.groupOf(pathOf(it)) }

    /** Reorders the real list of tabs so it ends up like [newList]. */
    fun applyOrder(newList: List<TabInformation<T>>) {
        val cur = tabs.toMutableList()
        newList.forEachIndexed { i, t ->
            val from = cur.indexOf(t)
            if (from >= 0 && from != i) {
                onMoveTab(from, i)
                cur.add(i, cur.removeAt(from))
            }
        }
    }

    // Tabs of a group always have to be next to each other. Used to repair the order after any change.
    fun groupedOrder(list: List<TabInformation<T>>): List<TabInformation<T>> {
        val result = mutableListOf<TabInformation<T>>()
        val emitted = mutableSetOf<String>()
        list.forEach { tab ->
            val group = groupOfTab(tab)
            if (group == null) {
                result += tab
            } else if (emitted.add(group.id)) {
                result += list.filter { groupOfTab(it)?.id == group.id }
            }
        }
        return result
    }

    /** What would happen if the tab (or group) being dragged was dropped at [pointerX]. */
    class DropPlan(
        val newList: List<TabInformation<T>>,
        val joinGroup: TabGroup?,
        val isGroupMove: Boolean,
        val indicatorX: Float?,
    )

    fun planDrop(
        pointerX: Float,
        draggedIndex: Int,
        movedGroupId: String?,
        stateHorizontal: androidx.compose.foundation.lazy.LazyListState,
    ): DropPlan? {
        val dragged = tabs.getOrNull(draggedIndex) ?: return null
        val infos = stateHorizontal.layoutInfo.visibleItemsInfo.filter { it.size > 0 }
        val target = infos.firstOrNull { pointerX >= it.offset && pointerX < it.offset + it.size }
        val targetTab = target?.let { tabs.getOrNull(it.index) }

        fun indicatorFor(rest: List<TabInformation<T>>, position: Int, joinGroup: TabGroup? = null): Float? {
            val next = rest.getOrNull(position)
            val nextInfo = infos.firstOrNull { tabs.getOrNull(it.index) == next }
            if (nextInfo != null) {
                // Joining a group at its first position: the indicator goes inside the group, after its chip
                val nextHasChip = joinGroup != null && next != null && groupOfTab(next)?.id == joinGroup.id &&
                        groupOfTab(tabs.getOrNull(tabs.indexOf(next) - 1))?.id != joinGroup.id
                val chip = if (nextHasChip) (chipWidths[joinGroup!!.id] ?: 0) else 0
                if (nextHasChip) return (nextInfo.offset + chip).toFloat()
                // Anchor to the end of the previous tab: the dragged tab may still occupy an empty slot before `next`
                val previousInfo = (position - 1 downTo 0).firstNotNullOfOrNull { i ->
                    infos.firstOrNull { tabs.getOrNull(it.index) == rest[i] }
                }
                return if (previousInfo != null) (previousInfo.offset + previousInfo.size).toFloat()
                else nextInfo.offset.toFloat()
            }
            val lastInfo = infos.lastOrNull { tabs.getOrNull(it.index) != dragged } ?: return null
            return (lastInfo.offset + lastInfo.size).toFloat()
        }

        if (movedGroupId != null) {
            // The whole group moves as one block
            val members = tabs.filter { groupOfTab(it)?.id == movedGroupId }
            val rest = tabs.filter { it !in members }
            if (targetTab != null && targetTab in members) return null

            val position = if (targetTab == null) {
                if (infos.isNotEmpty() && pointerX < infos.first().offset) 0 else rest.size
            } else {
                val targetGroup = groupOfTab(targetTab)
                val unit = if (targetGroup != null) tabs.filter { groupOfTab(it)?.id == targetGroup.id } else listOf(targetTab)
                val unitInfos = infos.filter { info -> tabs.getOrNull(info.index) in unit }
                val start = unitInfos.minOf { it.offset }
                val end = unitInfos.maxOf { it.offset + it.size }
                if (pointerX < (start + end) / 2f) rest.indexOf(unit.first()) else rest.indexOf(unit.last()) + 1
            }

            return DropPlan(rest.take(position) + members + rest.drop(position), null, true, indicatorFor(rest, position))
        }

        if (targetTab == dragged) return null

        val rest = tabs.filter { it != dragged }
        var joinGroup: TabGroup? = null
        val position: Int

        if (targetTab == null) {
            position = if (infos.isNotEmpty() && pointerX < infos.first().offset) 0 else rest.size
        } else {
            val targetGroup = groupOfTab(targetTab)
            val targetInfo = target
            val isFirstOfTargetGroup = targetGroup != null &&
                    groupOfTab(tabs.getOrNull(tabs.indexOf(targetTab) - 1))?.id != targetGroup.id
            val chipWidth = chipWidths[targetGroup?.id] ?: 0
            val overChip = isFirstOfTargetGroup && pointerX < targetInfo.offset + chipWidth

            if (targetGroup == null) {
                position = if (pointerX < targetInfo.offset + targetInfo.size / 2f) rest.indexOf(targetTab)
                else rest.indexOf(targetTab) + 1
            } else if (overChip) {
                if (targetGroup.collapsed && pointerX >= targetInfo.offset + chipWidth / 2f) {
                    // Dropped on the right half of a collapsed group: the tab joins it
                    joinGroup = targetGroup
                    position = rest.indexOfLast { groupOfTab(it)?.id == targetGroup.id } + 1
                } else {
                    position = rest.indexOf(targetTab)
                }
            } else {
                // Dropped over a tab of a group: it joins that group
                joinGroup = targetGroup
                position = if (pointerX < targetInfo.offset + targetInfo.size / 2f) rest.indexOf(targetTab)
                else rest.indexOf(targetTab) + 1
            }
        }

        return DropPlan(rest.take(position) + dragged + rest.drop(position), joinGroup, false, indicatorFor(rest, position, joinGroup))
    }

    fun finishDrag(stateHorizontal: androidx.compose.foundation.lazy.LazyListState) {
        val draggedIndex = dragIndex ?: return
        val pointerX = dragStartX + dragDelta
        val movedGroupId = dragGroupId
        dragIndex = null
        dragDelta = 0f
        dragGroupId = null

        val dragged = tabs.getOrNull(draggedIndex) ?: return
        val plan = planDrop(pointerX, draggedIndex, movedGroupId, stateHorizontal) ?: return

        if (!plan.isGroupMove) {
            val path = pathOf(dragged)
            val ownGroup = TabGroupsStore.groupOf(path)
            if (path != null) {
                when {
                    plan.joinGroup != null -> if (ownGroup?.id != plan.joinGroup.id) {
                        TabGroupsStore.addToGroup(path, plan.joinGroup.id)
                    }

                    ownGroup != null -> TabGroupsStore.removePath(path)
                }
            }
        }

        applyOrder(plan.newList)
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

    val livePlan = dragIndex?.let { planDrop(dragStartX + dragDelta, it, dragGroupId, stateHorizontal) }
    val liveDraggedTab = dragIndex?.let { tabs.getOrNull(it) }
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


        val draggableState = rememberDraggableState { dragDelta += it }

        LaunchedEffect(tabs.map { it.extraInfo.value }, TabGroupsStore.groups.map { it.paths }) {
            if (dragIndex != null) return@LaunchedEffect
            val desired = groupedOrder(tabs)
            if (desired != tabs) applyOrder(desired)
        }

        Row {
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

            Box(modifier = Modifier.weight(1f)) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .draggable(
                        state = draggableState,
                        orientation = Orientation.Horizontal,
                        startDragImmediately = false,
                        onDragStarted = { offset ->
                            val info = stateHorizontal.layoutInfo.visibleItemsInfo
                                .firstOrNull { offset.x >= it.offset && offset.x < it.offset + it.size }
                            val tab = info?.let { tabs.getOrNull(it.index) }

                            dragStartX = offset.x
                            dragDelta = 0f
                            dragGroupId = null

                            if (info != null && tab != null) {
                                val group = groupOfTab(tab)
                                val isFirst = group != null &&
                                        groupOfTab(tabs.getOrNull(info.index - 1))?.id != group.id
                                // Dragging the chip of a group moves the whole group
                                if (group != null && isFirst && offset.x < info.offset + (chipWidths[group.id] ?: 0)) {
                                    dragGroupId = group.id
                                } else {
                                    onTabSelected(tab)
                                }
                                dragIndex = info.index
                            }
                        },
                        onDragStopped = { finishDrag(stateHorizontal) },
                    ),
                state = stateHorizontal,
            ) {
                itemsIndexed(
                    items = tabs,
                    key = { _, tab -> tab.data }
                ) { index, tab ->
                    Column(
                        modifier = if (dragIndex == index) {
                            Modifier
                                .zIndex(1f)
                                // Group drags move the chip (the tabs are hidden); tab drags move only the tab
                                .then(
                                    if (dragGroupId != null) Modifier.graphicsLayer { translationX = dragDelta; alpha = 0.7f }
                                    else Modifier
                                )
                        } else Modifier
                    ) {
                        val tooltip by tab.extraInfo.collectAsState()
                        val tabName by tab.name.collectAsState()

                        val group = TabGroupsStore.groupOf(tooltip)
                        val previousGroup = TabGroupsStore.groupOf(tabs.getOrNull(index - 1)?.extraInfo?.value)
                        val isSelected = currentTab == tab
                        val isDraggedTab = dragIndex == index && dragGroupId == null
                        val tabColor = if (isDraggedTab && livePlan != null) livePlan.joinGroup?.composeColor else group?.composeColor
                        val isDropTarget = livePlan != null && !livePlan.isGroupMove && group != null && livePlan.joinGroup?.id == group.id
                        val isFirstOfGroup = group != null && group.id != previousGroup?.id
                        val isHidden = group != null && (group.collapsed ||
                                (dragGroupId == group.id && !isFirstOfGroup))

                        Row(modifier = Modifier.fillMaxHeight()) {
                            if (group != null && group.id != previousGroup?.id) {
                                TabGroupChip(
                                    group = group,
                                    onRename = { renameTarget = group.id },
                                    onWidth = { w -> chipWidths[group.id] = w },
                                    highlighted = isDropTarget,
                                )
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
                                            modifier = if (dragIndex == index && dragGroupId == null) {
                                                Modifier
                                                    .graphicsLayer { translationX = dragDelta; alpha = 0.7f }
                                                    .border(
                                                        1.5.dp,
                                                        (livePlan?.joinGroup?.composeColor ?: Color.White.copy(alpha = 0.5f)),
                                                        RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
                                                    )
                                            } else Modifier,
                                            title = tabName ?: defaultTabName,
                                            isSelected = isSelected,
                                            groupColor = tabColor,
                                            hideAccent = isDraggedTab && tabColor == null,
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

            val indicatorX = livePlan?.indicatorX
            if (indicatorX != null) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val indicatorColor = livePlan.joinGroup?.composeColor ?: Color.White
                Box(
                    modifier = Modifier
                        .offset(x = with(density) { indicatorX.toDp() } - 1.5.dp, y = 5.dp)
                        .size(width = 3.dp, height = 26.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(indicatorColor)
                )
            }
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
    hideAccent: Boolean = false,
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

        if (!hideAccent && (isSelected || groupColor != null)) {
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
private fun TabGroupChip(group: TabGroup, onRename: () -> Unit, onWidth: (Int) -> Unit, highlighted: Boolean = false) {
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
        modifier = Modifier
            .fillMaxHeight()
            .onSizeChanged { onWidth(it.width) }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        ContextMenu(items = { menu() }) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(group.composeColor)
                    .then(if (highlighted) Modifier.border(2.dp, Color.White, RoundedCornerShape(7.dp)) else Modifier)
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
