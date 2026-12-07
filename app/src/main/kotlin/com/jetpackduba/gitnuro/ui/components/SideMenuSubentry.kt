@file:OptIn(ExperimentalComposeUiApi::class)

package com.jetpackduba.gitnuro.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import com.jetpackduba.gitnuro.extensions.backgroundIf
import com.jetpackduba.gitnuro.extensions.onDoubleClick
import com.jetpackduba.gitnuro.theme.backgroundSelected
import com.jetpackduba.gitnuro.theme.linesHeight
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource


@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SideMenuSubentry(
    text: String,
    fontWeight: FontWeight = FontWeight.Normal,
    iconResourcePath: DrawableResource,
    isSelected: Boolean,
    isHighlighted: Boolean = false,
    extraPadding: Dp = 0.dp,
    onClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    additionalInfo: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .height(MaterialTheme.linesHeight.sidePanelItemHeight)
            .fillMaxWidth()
            .clickable { onClick() }
            .run {
                if (onDoubleClick != null)
                    this.onDoubleClick(onDoubleClick)
                else
                    this
            }
            .padding(start = extraPadding)
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .backgroundIf(isSelected, MaterialTheme.colors.primary.copy(alpha = 0.18f))
            .backgroundIf(isHighlighted, Color(0xFF2E7D4F))
            // Applied last on purpose: its pointer input runs before the clickable one
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isHighlighted) {
            Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(14.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF4CC38A)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "✓",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Icon(
            painter = painterResource(iconResourcePath),
            contentDescription = null,
            modifier = Modifier
                .padding(start = if (isHighlighted) 10.dp else 26.dp, end = 8.dp)
                .size(16.dp),
            tint = MaterialTheme.colors.primaryVariant,
        )

        Text(
            text = text,
            fontWeight = fontWeight,
            modifier = Modifier.weight(1f, fill = true),
            maxLines = 1,
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.onBackground,
            softWrap = false,
        )

        additionalInfo()
    }
}