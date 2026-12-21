package io.legado.app.ui.book.readRecord

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.legado.app.R
import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import io.legado.app.ui.book.readRecord.components.SummaryCard
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.pageTopBarBackground
import io.legado.app.ui.widget.components.AppPageTopBar
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.navigationBarBottomInset
import io.legado.app.ui.widget.components.settings.AppPanelListSurface
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 阅读记录页（精简版）：
 * 顶栏仅返回 + 标题；上半累计卡片仅保留累计时长、最长连续、今日时长、本月时长；
 * 下方为小说/音频/视频混排的「最近阅读」列表，一行一本，按最近实际使用时间倒序，
 * 数据由 Room Flow 驱动，实时同步且重启后一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadRecordScreen(
    viewModel: ReadRecordViewModel = viewModel(),
    onBackClick: () -> Unit,
    showBackIcon: Boolean = true,
    extraBottomPadding: Dp = 0.dp,
    onBookClick: (String, String) -> Unit,
    refreshToken: Int = 0,
) {
    val state by viewModel.uiState.collectAsState()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    AppScaffold(
        topBar = {
            AppPageTopBar(
                title = stringResource(R.string.read_record),
                onBackClick = onBackClick,
                showBack = showBackIcon,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            if (state.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                AppPanelListSurface(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = AppDimens.panelHorizontalPadding,
                            end = AppDimens.panelHorizontalPadding,
                            top = AppDimens.panelTopPadding,
                            bottom = navigationBarBottomInset + extraBottomPadding
                        )
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = AppDimens.panelSpacing),
                    ) {
                        item {
                            SummaryCard(
                                totalReadTime = state.totalReadTime,
                                todayReadTime = state.todayReadTime,
                                monthReadTime = state.monthReadTime,
                                activeDays = state.activeDays,
                                currentStreak = state.currentStreak,
                                longestStreak = state.longestStreak,
                                bookCount = state.recentBooks.size,
                            )
                        }
                        item {
                            Text(
                                text = "最近阅读",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        if (state.recentBooks.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = Icons.Default.MenuBook,
                                            contentDescription = null,
                                            modifier = Modifier.size(56.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = stringResource(R.string.rr_no_records),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        } else {
                            items(state.recentBooks, key = { it.bookUrl }) { book ->
                                RecentBookRow(
                                    book = book,
                                    onClick = { onBookClick(book.name, book.author) },
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentBookRow(book: Book, onClick: () -> Unit) {
    val typeLabel = when {
        book.type and BookType.audio != 0 -> "音频"
        book.type and BookType.video != 0 -> "视频"
        else -> "小说"
    }
    val percent = remember(book.durChapterIndex, book.totalChapterNum) {
        if (book.totalChapterNum > 0) {
            ((book.durChapterIndex + 1) * 100 / book.totalChapterNum).coerceIn(0, 100)
        } else 0
    }
    val chapterUnit = if (typeLabel == "小说") "章" else "集"
    val progress = buildString {
        append("$typeLabel · 第${book.durChapterIndex + 1}$chapterUnit")
        if (book.totalChapterNum > 0) append("/${book.totalChapterNum}")
        append(" · $percent%")
    }
    val chapterTitle = book.durChapterTitle?.takeIf { it.isNotBlank() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = book.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.padding(start = 8.dp))
            Text(
                text = formatRecentTime(book.durChapterTime),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (chapterTitle != null) "$progress · $chapterTitle" else progress,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatRecentTime(time: Long): String {
    if (time <= 0L) return ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = time }
    val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    val sameDay = sameYear && now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    val yesterday = Calendar.getInstance().apply {
        timeInMillis = now.timeInMillis
        add(Calendar.DAY_OF_YEAR, -1)
    }
    val isYesterday = sameYear && target.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
    val hm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))
    return when {
        sameDay -> "今天 $hm"
        isYesterday -> "昨天 $hm"
        sameYear -> SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(time))
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(time))
    }
}
