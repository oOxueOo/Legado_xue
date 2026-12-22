package io.legado.app.ui.widget.components.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.composePanelShape
import io.legado.app.ui.theme.pagePanelContainerColor
import io.legado.app.ui.theme.pageSecondaryTextColor

/**
 * 设置页分组面板：一块圆角卡片，内部按顺序摆放 [AppSettingsActionRow]。
 *
 * MD3 filled card 口径：surfaceContainerLow 底色 + 16dp 圆角，不加描边，
 * 用 tonal surface 与背景形成层级，行与行之间用细分隔线区分。
 *
 * @param modifier 外部修饰符，调用方负责面板之间的间距
 * @param content 面板内容，通常是 [AppSettingsSectionTitle] + 若干行
 */
@Composable
fun AppSettingsPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = composePanelShape()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pagePanelContainerColor()),
        content = content
    )
}

/**
 * 分组标题，位于 [AppSettingsPanel] 内部的第一行。
 *
 * @param title 分组名，调用方从 string resource 取
 */
@Composable
fun AppSettingsSectionTitle(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(
            start = AppDimens.panelRowHorizontalPadding,
            top = AppDimens.panelTitleTopPadding,
            end = AppDimens.panelRowHorizontalPadding,
            bottom = AppDimens.panelTitleBottomPadding
        )
    )
}
