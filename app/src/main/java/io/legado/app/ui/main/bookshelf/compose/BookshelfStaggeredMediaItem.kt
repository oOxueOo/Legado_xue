package io.legado.app.ui.main.bookshelf.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.AppBookCover

/** 错落卡书名：12sp / 行高 16sp，最多 2 行，超出加省略号（比普通书架小一档） */
private const val STAGGERED_NAME_MAX_LINES = 2
private const val STAGGERED_TITLE_TEXT_SIZE = 12
private const val STAGGERED_TITLE_LINE_HEIGHT = 16

/** 封面底部来源 / 总集数字号：8sp，同一基线 */
private const val STAGGERED_OVERLAY_TEXT_SIZE = 8
private const val STAGGERED_OVERLAY_LINE_HEIGHT = 10

/** 书名区面板下圆角、下边距与文字内边距（与第4版定稿一致） */
private val STAGGERED_PANEL_RADIUS = 8.dp
private val STAGGERED_PANEL_TOP_PADDING = 10.dp
private val STAGGERED_PANEL_BOTTOM_PADDING = 7.dp
private val STAGGERED_PANEL_HORIZONTAL_PADDING = 12.dp
private val STAGGERED_COVER_RADIUS = 5.dp
private val STAGGERED_OVERLAY_INSET = 4.dp
private val STAGGERED_OVERLAY_INSET_HORIZONTAL = 3.dp

/**
 * 音频 / 视频的错落书架条目。
 *
 * 封面按图片真实比例撑高、内容铺满裁切（Crop）、两列高低错落；不叠书脊 / 折面 / 页块，
 * 只保留平面圆角——错落模式下立体封面无处安放，比例也由封面自己决定。
 * 视频 / 音频组固定两列，不跟书架宫格列数、列表 / 紧凑列表切换。
 *
 * 错落卡不受「显示未读标志」控制：封面底部常态显示来源名与总集数，
 * 检测到更新时用强调色胶囊包住「数字+集」，阅读后强调消失。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookshelfStaggeredMediaItem(
    modifier: Modifier = Modifier,
    bookItem: BookshelfBookItem,
    @Suppress("UNUSED_PARAMETER") displayConfig: BookshelfDisplayConfig,
    onClick: (BookshelfBookItem) -> Unit,
    onLongClick: (BookshelfBookItem) -> Unit,
) {
    val coverPath = bookItem.display.getDisplayCover()
    // 本地封面先按文件头给初值；网络封面读不到文件，等解码完由 onIntrinsicAspect 校正
    val fileAspect = rememberShelfCoverAspect(coverPath)
    var decodedAspect by remember(coverPath) { mutableStateOf<Float?>(null) }
    val coverAspect = decodedAspect ?: fileAspect
    val surface = MaterialTheme.colorScheme.onSurface
    val panelFill = remember(surface) { surface.copy(alpha = 0.02f) }
    val panelStroke = remember(surface) { surface.copy(alpha = 0.06f) }
    val accent = MaterialTheme.colorScheme.primary
    val accentText = MaterialTheme.colorScheme.onPrimary
    val density = LocalDensity.current
    val overlayStyle = remember(density) {
        val shadowOffset = with(density) { 1.dp.toPx() }
        val shadowBlur = with(density) { 3.dp.toPx() }
        TextStyle(
            fontSize = STAGGERED_OVERLAY_TEXT_SIZE.sp,
            lineHeight = STAGGERED_OVERLAY_LINE_HEIGHT.sp,
            color = Color.White.copy(alpha = 0.9f),
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.42f),
                offset = Offset(0f, shadowOffset),
                blurRadius = shadowBlur,
            ),
        )
    }
    // 短边 3% 自适应、下限 3dp；画面较宽的横版封面按短边收紧一档，避免压到封面主体
    val overlayInset = if (coverAspect < 1f) STAGGERED_OVERLAY_INSET_HORIZONTAL else STAGGERED_OVERLAY_INSET
    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = { onClick(bookItem) }, onLongClick = { onLongClick(bookItem) })
            .padding(AppDimens.shelfGridItemPadding),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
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
                cornerRadius = STAGGERED_COVER_RADIUS,
                topOnlyCorners = true,
                showShadow = false,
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
            // 封面底部：左下来源名，右下总集数（更新中转圈）；真正检测到更新时胶囊强调
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(overlayInset),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val sourceName = bookItem.display.originName.orEmpty()
                Text(
                    text = sourceName,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp, top = 1.dp, bottom = 1.dp),
                    style = overlayStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (bookItem.isUpdating) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 1.dp, vertical = 1.dp)
                            .size(14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    }
                } else {
                    val highlighted = bookItem.hasNewChapter
                    Box(
                        modifier = Modifier
                            .background(
                                color = if (highlighted) accent else Color.Transparent,
                                shape = CircleShape,
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${bookItem.display.getDisplayEpisodeCount()}集",
                            style = if (highlighted) overlayStyle.copy(color = accentText, shadow = null) else overlayStyle,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        // 书名区：随一行 / 两行自适应高度；2% 浅蒙版 + 仅左右/底部 6% 细边，顶部无线，下圆角 8dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val radius = STAGGERED_PANEL_RADIUS.toPx()
                    val strokeWidth = 1.dp.toPx()
                    drawRoundRect(
                        color = panelFill,
                        cornerRadius = CornerRadius(radius, radius),
                    )
                    // 上两角补成直角：封面对接处不露圆角缝
                    drawRect(
                        color = panelFill,
                        topLeft = Offset.Zero,
                        size = Size(size.width, radius),
                    )
                    // 只画左右和底边：裁剪掉顶部 1dp 以上的描边，避免出现顶线
                    clipRect(
                        left = 0f,
                        top = strokeWidth * 1.5f,
                        right = size.width,
                        bottom = size.height,
                    ) {
                        drawRoundRect(
                            color = panelStroke,
                            topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                            size = Size(
                                width = size.width - strokeWidth,
                                height = size.height - strokeWidth,
                            ),
                            cornerRadius = CornerRadius(radius, radius),
                            style = Stroke(width = strokeWidth),
                        )
                    }
                },
        ) {
            Text(
                text = bookItem.display.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = STAGGERED_PANEL_HORIZONTAL_PADDING,
                        end = STAGGERED_PANEL_HORIZONTAL_PADDING,
                        top = STAGGERED_PANEL_TOP_PADDING,
                        bottom = STAGGERED_PANEL_BOTTOM_PADDING,
                    ),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = STAGGERED_TITLE_TEXT_SIZE.sp,
                lineHeight = STAGGERED_TITLE_LINE_HEIGHT.sp,
                // 最多 2 行，超出加省略号：错落卡字号小、行数少，卡片高度才不被书名撑乱
                maxLines = STAGGERED_NAME_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 错落卡不放作者 / 章节 / 简介 / 标签：卡片高度已经由封面决定，再加行只会把错落感压平
    }
}
