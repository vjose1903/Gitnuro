package com.jetpackduba.gitnuro.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jetpackduba.gitnuro.app.generated.resources.Res
import com.jetpackduba.gitnuro.app.generated.resources.close
import com.jetpackduba.gitnuro.extensions.handMouseClickable
import com.jetpackduba.gitnuro.theme.onBackgroundSecondary
import org.jetbrains.compose.resources.painterResource

/** GitKraken-like header shared by the Blame and File History views: mode chip, file name, folder and close button. */
@Composable
fun FileViewHeader(
    mode: String,
    filePath: String,
    onClose: () -> Unit,
) {
    val fileName = filePath.substringAfterLast('/')
    val dir = filePath.substringBeforeLast('/', "")

    Column(Modifier.fillMaxWidth().background(MaterialTheme.colors.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = mode.uppercase(),
                style = MaterialTheme.typography.caption,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colors.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colors.primary.copy(alpha = 0.15f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = fileName,
                style = MaterialTheme.typography.body2,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (dir.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = dir,
                    style = MaterialTheme.typography.caption,
                    color = MaterialTheme.colors.onBackgroundSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Spacer(Modifier.weight(1f))
            Image(
                painter = painterResource(Res.drawable.close),
                contentDescription = "Close $mode",
                colorFilter = ColorFilter.tint(MaterialTheme.colors.onBackgroundSecondary),
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .handMouseClickable { onClose() }
                    .padding(5.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colors.onBackground.copy(alpha = 0.1f)))
    }
}
