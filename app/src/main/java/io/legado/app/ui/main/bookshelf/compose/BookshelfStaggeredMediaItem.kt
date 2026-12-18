package io.legado.app.ui.main.bookshelf.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.AppBookCover

/** 错落卡书名最多折 3 行；超出直接截断，不加省略号 */
private const val STAGGERED_NAME_MAX_LINES = 3

/**
 * 音频 / 视频的错落书架条目。
 *
 * 封面按图片真实比例撑高、内容铺满裁切（Crop）、两列高低错落；不叠书脊 / 折面 / 页块，
 * 只保留平面圆角——错落模式下立体封面无处安放，比例也由封面自己决定。
 * 视频 / 音频组固定两列，不跟书架宫格列数、列表 / 紧凑列表切换。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookshelfStaggeredMediaItem(
    modifier: Modifier = Modifier,
    bookItem: BookshelfBookItem,
    displayConfig: BookshelfDisplayConfig,
    onClick: (BookshelfBookItem) -> Unit,
    onLongClick: (BookshelfBookItem) -> Unit,
) {
    val coverPath = bookItem.display.getDisplayCover()
    val coverAspect = rememberShelfCoverAspect(coverPath)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = { onClick(bookItem) }, onLongClick = { onLongClick(bookItem) })
            .padding(AppDimens.shelfGridItemPadding),
    ) {
        AppBookCover(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(coverAspect),
            name = bookItem.display.name,
            author = bookItem.display.author,
            coverPath = coverPath,
            galleryIdentity = bookItem.display.bookUrl,
            sourceOrigin = bookItem.display.origin,
            contentDescription = bookItem.display.name,
            cornerRadius = AppDimens.shelfCoverCornerRadius,
            coverStyle = AppDimens.SHELF_COVER_STYLE_NONE,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AppDimens.shelfGridNameSpacing),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = bookItem.display.name,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = AppDimens.shelfTitleStartPadding),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = SHELF_TITLE_TEXT_SIZE.sp,
                lineHeight = SHELF_TITLE_LINE_HEIGHT.sp,
                // 书名不省略：按宽度折行，最多 3 行；再长就截断，不加省略号
                maxLines = STAGGERED_NAME_MAX_LINES,
                overflow = TextOverflow.Clip,
            )
            BookshelfItemStatus(
                modifier = Modifier.padding(start = AppDimens.shelfBadgeRowSpacing),
                bookItem = bookItem,
                showUnread = displayConfig.showUnread,
                loadingSize = AppDimens.shelfListLoadingSize,
            )
        }
        // 错落卡不放作者 / 章节 / 简介 / 标签：卡片高度已经由封面决定，再加行只会把错落感压平
    }
}
