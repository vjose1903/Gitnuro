package com.jetpackduba.gitnuro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jetpackduba.gitnuro.extensions.handOnHover
import com.jetpackduba.gitnuro.app.generated.resources.Res
import com.jetpackduba.gitnuro.app.generated.resources.list
import com.jetpackduba.gitnuro.app.generated.resources.expand_more
import com.jetpackduba.gitnuro.app.generated.resources.chevron_right
import com.jetpackduba.gitnuro.app.generated.resources.search
import com.jetpackduba.gitnuro.app.generated.resources.tree
import com.jetpackduba.gitnuro.theme.onBackgroundSecondary
import com.jetpackduba.gitnuro.theme.tertiarySurface
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

@Immutable
data class ActionInfo(
    val applyToOneTitle: String,
    val applyToAllTitle: String,
    val applyToSelectedTitle: String,
    val icon: DrawableResource,
    val color: Color,
    val textColor: Color,
)

@Composable
fun FilesChangedHeader(
    title: String,
    showAsTree: Boolean,
    showSearch: Boolean,
    showActionForSelected: Boolean,
    actionInfo: ActionInfo? = null,
    onAllAction: (() -> Unit)? = null,
    onAlternateShowAsTree: () -> Unit,
    onSearchFilterToggled: (Boolean) -> Unit,
    onSearchFocused: () -> Unit,
    searchFilter: TextFieldValue,
    onSearchFilterChanged: (TextFieldValue) -> Unit,
    isCollapsed: Boolean = false,
    onToggleCollapse: (() -> Unit)? = null,
) {
    val searchFocusRequester = remember { FocusRequester() }

    /**
     * State used to prevent the text field from getting the focus when returning from another tab
     */
    var requestFocus by remember { mutableStateOf(false) }

    val headerHoverInteraction = remember { MutableInteractionSource() }
    val isHeaderHovered by headerHoverInteraction.collectIsHoveredAsState()
    Column {
        Row(
            modifier = Modifier
                .height(34.dp)
                .fillMaxWidth()
                .background(color = MaterialTheme.colors.surface)
                .hoverable(headerHoverInteraction),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onToggleCollapse != null) {
                Icon(
                    painter = painterResource(if (isCollapsed) Res.drawable.chevron_right else Res.drawable.expand_more),
                    contentDescription = null,
                    tint = MaterialTheme.colors.onBackgroundSecondary,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(18.dp),
                )
            }

            Text(
                modifier = Modifier
                    .padding(start = if (onToggleCollapse != null) 4.dp else 16.dp, end = 8.dp)
                    .weight(1f)
                    .then(if (onToggleCollapse != null) Modifier.handOnHover().clickable { onToggleCollapse() } else Modifier),
                text = title,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Left,
                color = MaterialTheme.colors.onBackground,
                style = MaterialTheme.typography.body2,
                maxLines = 1,
            )

            Row(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colors.onBackground.copy(alpha = 0.08f)),
            ) {
                listOf(false to "Path", true to "Tree").forEach { (isTree, label) ->
                    val selected = showAsTree == isTree

                    Text(
                        text = label,
                        style = MaterialTheme.typography.caption,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) MaterialTheme.colors.onBackground else MaterialTheme.colors.onBackgroundSecondary,
                        modifier = Modifier
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                            .background(if (selected) MaterialTheme.colors.primary.copy(alpha = 0.35f) else androidx.compose.ui.graphics.Color.Transparent)
                            .handOnHover()
                            .clickable { if (!selected) onAlternateShowAsTree() }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            IconButton(
                onClick = {
                    onSearchFilterToggled(!showSearch)

                    if (!showSearch)
                        requestFocus = true
                },
                modifier = Modifier.handOnHover()
            ) {
                Icon(
                    painter = painterResource(Res.drawable.search),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colors.onBackground,
                )
            }

            if (actionInfo != null && onAllAction != null) {
                SecondaryButtonCompactable(
                    text = if (showActionForSelected) actionInfo.applyToSelectedTitle else actionInfo.applyToAllTitle,
                    icon = actionInfo.icon,
                    isParentHovered = isHeaderHovered,
                    backgroundButton = actionInfo.color,
                    onBackgroundColor = actionInfo.textColor,
                    onClick = onAllAction,
                    modifier = Modifier.padding(start = 4.dp, end = 16.dp),
                )
            }
        }

        if (showSearch) {
            SearchTextField(
                searchFilter = searchFilter,
                onSearchFilterChanged = onSearchFilterChanged,
                searchFocusRequester = searchFocusRequester,
                onSearchFocused = onSearchFocused,
                onClose = { onSearchFilterToggled(false) },
            )
        }

        LaunchedEffect(showSearch, requestFocus) {
            if (showSearch && requestFocus) {
                searchFocusRequester.requestFocus()
                requestFocus = false
            }
        }
    }
}