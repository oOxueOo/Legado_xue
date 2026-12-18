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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.AppBookCover

/** 错落卡书名：12sp / 行高 16sp，最多 2 行，超出加省略号（比普通书架小一档） */
private const val STAGGERED_NAME_MAX_LINES = 2
private const val STAGGERED_TITLE_TEXT_SIZE = 12
private const val STAGGERED_TITLE_LINE_HEIGHT = 16

/** 书名与封面的间距：错落卡收到 4dp，卡片更紧凑 */
private val STAGGERED_NAME_GAP = 4.dp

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
    // 本地封面先按文件头给初值；网络封面读不到文件，等解码完由 onIntrinsicAspect 校正
    val fileAspect = rememberShelfCoverAspect(coverPath)
    var decodedAspect by remember(coverPath) { mutableStateOf<Float?>(null) }
    val coverAspect = decodedAspect ?: fileAspect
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
            onIntrinsicAspect = { raw ->
                val clamped = ShelfCoverAspect.clamp(raw)
                val current = decodedAspect
                // 比例只做一次落定：差异小于 3% 不重排，避免解码尺寸微差把卡片来回抖
                if (current == null || kotlin.math.abs(current - clamped) > 0.03f) {
                    decodedAspect = clamped
                }
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = STAGGERED_NAME_GAP),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = bookItem.display.name,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = AppDimens.shelfTitleStartPadding),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = STAGGERED_TITLE_TEXT_SIZE.sp,
                lineHeight = STAGGERED_TITLE_LINE_HEIGHT.sp,
                // 最多 2 行，超出加省略号：错落卡字号小、行数少，卡片高度才不被书名撑乱
                maxLines = STAGGERED_NAME_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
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
