package io.legado.app.ui.book.audio

import android.graphics.Paint
import kotlin.math.abs

/**
 * 播放页书名 / 章节名的两行断行：
 * - 中文按字、英文数字按词可断；
 * - 避头尾：句读/闭括号不落行首，开括号不留行尾；
 * - 两行能放下时按宽度中点平衡，超过两行时第二行末尾加省略号。
 */
object AudioPlayTextBalancer {
    private const val ELLIPSIS = "…"

    private val noLineStart = setOf(
        '，', '。', '！', '？', '、', '；', '：', '）', '】', '》', '」', '』', '”', '’', '…',
        ',', '.', '!', '?', ';', ':', '%', ')', ']', '}'
    )
    private val noLineEnd = setOf(
        '（', '【', '《', '「', '『', '“', '‘', '(', '[', '{'
    )

    private data class Candidate(
        val first: String,
        val second: String,
        val firstWidth: Float,
        val secondWidth: Float,
        val truncated: Boolean,
    )

    fun balanceTwoLines(text: String, paint: Paint, maxWidth: Float): CharSequence {
        val normalized = text.trim().replace(Regex("\\s+"), " ")
        if (normalized.isEmpty() || maxWidth <= 0f) return normalized
        if (paint.measureText(normalized) <= maxWidth) return normalized

        val breaks = findBreakPositions(normalized)
        var bestFit: Candidate? = null
        var bestTruncated: Candidate? = null
        val ellipsisWidth = paint.measureText(ELLIPSIS)
        for (index in breaks) {
            val first = normalized.substring(0, index).trimEnd()
            val rest = normalized.substring(index).trimStart()
            if (first.isEmpty() || rest.isEmpty()) continue
            val firstWidth = paint.measureText(first)
            if (firstWidth > maxWidth) continue
            val restWidth = paint.measureText(rest)
            if (restWidth <= maxWidth) {
                val candidate = Candidate(first, rest, firstWidth, restWidth, truncated = false)
                if (bestFit == null || betterBalance(candidate, bestFit)) {
                    bestFit = candidate
                }
            } else {
                val truncated = truncateSecond(first, rest, paint, maxWidth, ellipsisWidth, firstWidth)
                val currentBest = bestTruncated
                if (currentBest == null || betterBalance(truncated, currentBest)) {
                    bestTruncated = truncated
                }
            }
        }
        val chosen = bestFit ?: bestTruncated
        if (chosen != null) {
            return "${chosen.first}\n${chosen.second}"
        }
        // 极端情况（单个非法英文长词比整行还宽）：仍保证最多两行且第二行带省略号
        return truncateWhole(normalized, paint, maxWidth, ellipsisWidth)
    }

    private fun truncateSecond(
        first: String,
        rest: String,
        paint: Paint,
        maxWidth: Float,
        ellipsisWidth: Float,
        firstWidth: Float,
    ): Candidate {
        val limit = (maxWidth - ellipsisWidth).coerceAtLeast(0f)
        var end = rest.length
        while (end > 0 && paint.measureText(rest, 0, end) > limit) {
            end--
        }
        var keep = rest.substring(0, end).trimEnd()
        // 避免把英文单词/数字从中间截断：能退到词边界就退一个词
        if (end < rest.length && end > 0) {
            var boundary = end
            while (boundary > 0 && isAsciiWordChar(rest[boundary - 1]) &&
                boundary < rest.length && isAsciiWordChar(rest[boundary])
            ) {
                boundary--
            }
            if (boundary > 0) keep = rest.substring(0, boundary).trimEnd()
        }
        val second = if (keep.isEmpty()) ELLIPSIS else keep + ELLIPSIS
        return Candidate(first, second, firstWidth, paint.measureText(second), truncated = true)
    }

    private fun truncateWhole(
        text: String,
        paint: Paint,
        maxWidth: Float,
        ellipsisWidth: Float,
    ): CharSequence {
        if (paint.measureText(text) <= maxWidth) return text
        val limit = (maxWidth - ellipsisWidth).coerceAtLeast(0f)
        var end = text.length
        while (end > 0 && paint.measureText(text, 0, end) > limit) {
            end--
        }
        if (end <= 0) return ELLIPSIS
        // 单行超长时也按“第一行最大、第二行省略”处理，避免第一行整段消失
        val split = text.length / 2
        val first = text.substring(0, split).trimEnd()
        val rest = text.substring(split).trimStart()
        if (first.isNotEmpty() && paint.measureText(first) <= maxWidth) {
            return "$first\n${truncateSecond(first, rest, paint, maxWidth, ellipsisWidth, paint.measureText(first)).second}"
        }
        return text.substring(0, end).trimEnd() + ELLIPSIS
    }

    private fun betterBalance(a: Candidate, b: Candidate): Boolean {
        val diffA = abs(a.firstWidth - a.secondWidth)
        val diffB = abs(b.firstWidth - b.secondWidth)
        if (abs(diffA - diffB) > 0.5f) return diffA < diffB
        // 一样平衡时优先不截断，再让第一行略长一点更稳
        if (a.truncated != b.truncated) return !a.truncated
        return a.firstWidth >= b.firstWidth
    }

    private fun findBreakPositions(text: String): List<Int> {
        val result = ArrayList<Int>()
        for (i in 1 until text.length) {
            val prev = text[i - 1]
            val cur = text[i]
            if (prev.isWhitespace() || cur.isWhitespace()) {
                result.add(i)
                continue
            }
            if (isAsciiWordChar(prev) && isAsciiWordChar(cur)) continue
            if (cur in noLineStart || prev in noLineEnd) continue
            result.add(i)
        }
        return result
    }

    private fun isAsciiWordChar(ch: Char): Boolean {
        return (ch in 'a'..'z') || (ch in 'A'..'Z') || (ch in '0'..'9') ||
            ch == '\'' || ch == '_' || ch == '-'
    }
}
