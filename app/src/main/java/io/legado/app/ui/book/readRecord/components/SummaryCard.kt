package io.legado.app.ui.book.readRecord.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.book.readRecord.readRecordCardBorder
import io.legado.app.ui.book.readRecord.readRecordSecondaryTextColor
import io.legado.app.ui.book.readRecord.readRecordSummaryCardContainerColor

@Composable
fun SummaryCard(
    totalReadTime: Long,
    todayReadTime: Long,
    monthReadTime: Long,
    activeDays: Int,
    currentStreak: Int,
    longestStreak: Int,
    bookCount: Int
) {
    val shape = RoundedCornerShape(16.dp)
    val isDarkBackground = MaterialTheme.colorScheme.background.luminance() < 0.18f
    val cardColor = if (isDarkBackground) {
        lerp(
            MaterialTheme.colorScheme.surface,
            MaterialTheme.colorScheme.surfaceVariant,
            0.72f
        )
    } else {
        readRecordSummaryCardContainerColor()
    }
    val border = readRecordCardBorder()
    val secondaryTextColor = readRecordSecondaryTextColor()
    val context = LocalContext.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .shadow(if (isDarkBackground) 0.dp else 8.dp, shape, clip = false),
        shape = shape,
        color = cardColor,
        border = border
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.rr_total_read_achievement),
                style = MaterialTheme.typography.labelSmall,
                color = secondaryTextColor,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(12.dp))

            // ===== 主指标：累计时长是核心成就，大字独占一行，避免长数值在网格中折行 =====
            StatItem(
                label = stringResource(R.string.rr_total_read_time_label),
                value = formatDuration(context, totalReadTime),
                valueStyle = MaterialTheme.typography.headlineMedium
            )

            Spacer(modifier = Modifier.height(12.dp))

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // ===== 六项指标：3 列 × 2 行等距网格，标签/数值字号统一 =====
            val stats = listOf(
                stringResource(R.string.rr_active_days) to stringResource(
                    if (activeDays == 1) R.string.rr_active_days_value_single
                    else R.string.rr_active_days_value, activeDays
                ),
                stringResource(R.string.rr_books_read) to stringResource(
                    if (bookCount == 1) R.string.rr_book_count_value_single
                    else R.string.rr_book_count_value, bookCount
                ),
                stringResource(R.string.rr_current_streak) to stringResource(
                    if (currentStreak == 1) R.string.rr_streak_value_single
                    else R.string.rr_streak_value, currentStreak
                ),
                stringResource(R.string.rr_longest_streak) to stringResource(
                    if (longestStreak == 1) R.string.rr_streak_value_single
                    else R.string.rr_streak_value, longestStreak
                ),
                stringResource(R.string.rr_today_read_time) to formatDuration(context, todayReadTime),
                stringResource(R.string.rr_month_read_time) to formatDuration(context, monthReadTime),
            )
            stats.chunked(3).forEachIndexed { rowIndex, row ->
                if (rowIndex > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { (label, value) ->
                        StatItem(
                            label = label,
                            value = value,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(3 - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = MaterialTheme.typography.titleMedium
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryTextColor = readRecordSecondaryTextColor()

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = secondaryTextColor
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = valueStyle,
            color = primaryColor,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * 时长格式化：统一按「小时」展示，保留一位小数，不再出现分钟。
 * 如 3.5小时 / 21.1小时 / 1541.4小时；整数小时不带小数（3小时）。
 * 累计阅读时长同样不折算成天，保持与今日/本月同一口径。
 */
private fun formatDuration(context: android.content.Context, mss: Long): String {
    val hourStr = context.getString(R.string.rr_hours)
    // 取到「十分之一小时」的整数刻度再拼字符串，不依赖 String.format 的 Locale 重载
    val tenths = kotlin.math.round(mss / 3_600_000.0 * 10.0).toLong()
    val intPart = tenths / 10
    val frac = tenths % 10
    val text = if (frac == 0L) intPart.toString() else "$intPart.$frac"
    return "$text$hourStr"
}
