package io.legado.app.ui.book.audio

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.legado.app.model.AudioPlay
import io.legado.app.ui.widget.components.dialog.AppCacheRangeContent
import io.legado.app.ui.widget.components.dialog.BaseComposeDialogFragment

/**
 * 音频章节缓存范围弹窗（Compose）。
 *
 * 默认从当前播放章节缓存到最后一章，可手动改起止章节。
 * 真正的缓存动作交给调用方（Activity）执行：弹窗一确认就会 dismiss，
 * 在弹窗自己的生命周期里发协程会被立刻取消。
 */
class AudioCacheRangeDialog(
    private val onConfirmRange: (start: Int, end: Int) -> Unit
) : BaseComposeDialogFragment() {

    private val fixedDarkColors = darkColorScheme().copy(
        primary = Color(0xFFDDA96E),
        onPrimary = Color(0xFF1C1814),
        surface = Color(0xFF1C1814),
        surfaceContainerHigh = Color(0xFF1C1814),
        onSurface = Color(0xFFF7F2E8),
        onSurfaceVariant = Color(0xFFE6D9C4),
        outline = Color(0xB3E6D9C4),
        outlineVariant = Color(0x66E6D9C4),
        error = Color(0xFFE8A58C),
        onError = Color(0xFF1C1814),
    )

    @Composable
    override fun DialogContent() {
        val book = AudioPlay.book ?: return
        // 缓存走真实章节表，不用模拟章节数
        val total = AudioPlay.chapterSize.takeIf { it > 0 } ?: book.totalChapterNum
        MaterialTheme(colorScheme = fixedDarkColors) {
            AppCacheRangeContent(
                bookName = book.name,
                totalChapterNum = total,
                defaultStart = (AudioPlay.durChapterIndex + 1).coerceAtLeast(1),
                onDismiss = { dismiss() },
                onConfirm = { start, end ->
                    dismiss()
                    onConfirmRange(start, end)
                },
                cancelTextColor = Color(0xFFE6D9C4),
                confirmTextColor = Color(0xFFDDA96E),
            )
        }
    }
}
