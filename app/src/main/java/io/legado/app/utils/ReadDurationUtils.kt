package io.legado.app.utils

import android.content.Context
import io.legado.app.R

/**
 * 格式化阅读时长为可读字符串。
 *
 * 全站统一按「小时」展示，保留一位小数，不再出现「x小时x分钟」：
 * 如 3.5小时 / 21.1小时 / 1541.4小时，整数小时不带小数（3小时）。
 *
 * 不足 0.1 小时（6 分钟）时按分钟显示，避免短时长变成没有意义的「0.0小时」。
 *
 * @param mss 毫秒
 * @param context 用于获取字符串资源
 */
fun formatReadDuration(context: Context, mss: Long): String {
    val minuteStrAll = context.getString(R.string.rr_minutes)
    // 空数据直接给 0 分钟，避免落到下面的「至少 1 分钟」
    if (mss <= 0L) return "0$minuteStrAll"
    // 满 0.1 小时（6 分钟）才用小时刻度，否则按分钟，避免 3 分钟被四舍五入成 0.1 小时
    if (mss >= 360_000L) {
        val tenths = kotlin.math.round(mss / 3_600_000.0 * 10.0).toLong()
        val intPart = tenths / 10
        val frac = tenths % 10
        val text = if (frac == 0L) intPart.toString() else "$intPart.$frac"
        return text + context.getString(R.string.rr_hours)
    }
    val minutes = kotlin.math.max(1L, kotlin.math.round(mss / 60_000.0).toLong())
    val minuteStr = context.getString(if (minutes == 1L) R.string.rr_minute else R.string.rr_minutes)
    return "$minutes$minuteStr"
}
