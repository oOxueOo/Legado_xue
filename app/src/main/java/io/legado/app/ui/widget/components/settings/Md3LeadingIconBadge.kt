package io.legado.app.ui.widget.components.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/**
 * MD3 设置行/列表行行首图标：36dp 圆形 tonal 容器 + 20dp 居中图标。
 *
 * 用 primaryContainer / onPrimaryContainer 替代裸图标，危险操作用 errorContainer，
 * 让行首在视觉上形成 MD3 的 tonal icon badge，同时不改变行高和点击区域。
 */
@Composable
fun Md3LeadingIconBadge(
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    contentDescription: String? = null,
) {
    val container = if (danger) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val tint = if (danger) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size(20.dp),
        )
    }
}