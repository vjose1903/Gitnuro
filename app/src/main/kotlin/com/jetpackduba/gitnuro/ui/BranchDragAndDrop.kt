package com.jetpackduba.gitnuro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.domain.models.Branch
import com.jetpackduba.gitnuro.repositoryopen.RepositoryOpenViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

data class PendingBranchDrop(val source: Branch, val target: Branch, val position: Offset)

/**
 * State of a branch being dragged in the side panel. Positions are in window coordinates.
 */
@Stable
class BranchDragState {
    var dragged by mutableStateOf<Branch?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set
    var hoverTarget by mutableStateOf<Branch?>(null)
        private set
    var pendingDrop by mutableStateOf<PendingBranchDrop?>(null)
        private set

    // Not observable on purpose: it changes on every layout/scroll and is only read while hit-testing
    private val rows = mutableMapOf<String, Pair<Branch, Rect>>()

    fun registerRow(branch: Branch, bounds: Rect) {
        rows[branch.name] = branch to bounds
    }

    fun unregisterRow(branch: Branch) {
        rows.remove(branch.name)
    }

    fun start(branch: Branch, pointerInWindow: Offset) {
        pendingDrop = null
        dragged = branch
        updatePointer(pointerInWindow)
    }

    fun rowOrigin(branch: Branch): Offset = rows[branch.name]?.second?.topLeft ?: Offset.Zero

    fun dragBy(delta: Offset) = updatePointer(pointer + delta)

    private fun updatePointer(newPointer: Offset) {
        pointer = newPointer
        val source = dragged
        hoverTarget = rows.values
            .firstOrNull { (branch, bounds) -> branch.name != source?.name && bounds.contains(newPointer) }
            ?.first
    }

    fun drop() {
        val source = dragged
        val target = hoverTarget

        if (source != null && target != null) {
            pendingDrop = PendingBranchDrop(source, target, pointer)
        }

        dragged = null
        hoverTarget = null
    }

    fun cancel() {
        dragged = null
        hoverTarget = null
    }

    fun dismissPendingDrop() {
        pendingDrop = null
    }
}

/** Makes a branch row draggable and registers it as a possible drop target. */
@Composable
fun Modifier.branchDragAndDrop(branch: Branch, state: BranchDragState): Modifier {
    DisposableEffect(branch.name) {
        onDispose { state.unregisterRow(branch) }
    }

    val isHoverTarget = state.hoverTarget?.name == branch.name
    val isBeingDragged = state.dragged?.name == branch.name
    val hoverAmount by animateFloatAsState(
        if (isHoverTarget) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f),
    )
    val dragAmount by animateFloatAsState(if (isBeingDragged) 1f else 0f, androidx.compose.animation.core.tween(150))
    val accent = MaterialTheme.colors.primary
    val onBg = MaterialTheme.colors.onBackground

    return this
        .onGloballyPositioned { state.registerRow(branch, it.boundsInWindow()) }
        .pointerInput(branch.name) {
            detectDragGestures(
                onDragStart = { offset -> state.start(branch, state.rowOrigin(branch) + offset) },
                onDrag = { change, dragAmount ->
                    change.consume()
                    state.dragBy(dragAmount)
                },
                onDragEnd = { state.drop() },
                onDragCancel = { state.cancel() },
            )
        }
        .drawBehind {
            if (hoverAmount > 0.01f) {
                val corner = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                drawRoundRect(accent.copy(alpha = 0.22f * hoverAmount), cornerRadius = corner)
                drawRoundRect(
                    accent.copy(alpha = hoverAmount),
                    cornerRadius = corner,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                )
                // accent bar that grows from the left edge
                drawRect(accent, size = androidx.compose.ui.geometry.Size(4.dp.toPx() * hoverAmount, size.height))
            } else if (dragAmount > 0.01f) {
                drawRect(onBg.copy(alpha = 0.08f * dragAmount))
            }
        }
        .graphicsLayer {
            val scale = 1f + 0.015f * hoverAmount
            scaleX = scale
            scaleY = scale
            alpha = 1f - 0.45f * dragAmount
        }
}

internal class AtWindowOffsetProvider(private val position: IntOffset) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        // Keeps the popup inside the window
        val x = position.x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val y = position.y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
        return IntOffset(x, y)
    }
}

/** Draws the "ghost" that follows the cursor and the menu shown after dropping. */
@Composable
fun BranchDragOverlay(
    state: BranchDragState,
    viewModel: RepositoryOpenViewModel,
) {
    val dragged = state.dragged

    if (dragged != null) {
        Popup(
            popupPositionProvider = AtWindowOffsetProvider(
                IntOffset(state.pointer.x.toInt() + 12, state.pointer.y.toInt() + 12)
            ),
            properties = PopupProperties(focusable = false),
        ) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                elevation = 6.dp,
                color = MaterialTheme.colors.surface.copy(alpha = 0.9f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.branch),
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp).size(16.dp),
                        tint = MaterialTheme.colors.primaryVariant,
                    )
                    Text(
                        text = dragged.simpleName,
                        style = MaterialTheme.typography.body2,
                        color = MaterialTheme.colors.onBackground,
                    )
                    state.hoverTarget?.let { target ->
                        Text(
                            text = "  →  ${target.simpleName}",
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.primary,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    val pending = state.pendingDrop

    if (pending != null) {
        val canFastForward by produceState(false, pending) {
            value = viewModel.canFastForwardBranch(pending.target, pending.source)
        }

        Popup(
            popupPositionProvider = AtWindowOffsetProvider(
                IntOffset(pending.position.x.toInt(), pending.position.y.toInt())
            ),
            onDismissRequest = { state.dismissPendingDrop() },
            properties = PopupProperties(focusable = true),
        ) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                elevation = 8.dp,
                color = MaterialTheme.colors.surface,
            ) {
                // IntrinsicSize.Max makes the menu as wide as its widest item instead of the whole window
                Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = 4.dp)) {
                    val sourceName = pending.source.simpleName
                    val targetName = pending.target.simpleName

                    if (canFastForward) {
                        DropMenuItem(stringResource(Res.string.branch_drop_fast_forward, targetName, sourceName)) {
                            state.dismissPendingDrop()
                            viewModel.fastForwardBranch(pending.target, pending.source)
                        }
                    }

                    DropMenuItem(stringResource(Res.string.branch_drop_merge, sourceName, targetName)) {
                        state.dismissPendingDrop()
                        viewModel.mergeBranchInto(pending.target, pending.source)
                    }

                    DropMenuItem(stringResource(Res.string.branch_drop_rebase, sourceName, targetName)) {
                        state.dismissPendingDrop()
                        viewModel.rebaseBranchOnto(pending.source, pending.target)
                    }
                }
            }
        }
    }
}

@Composable
private fun DropMenuItem(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.onBackground,
        )
    }
}
