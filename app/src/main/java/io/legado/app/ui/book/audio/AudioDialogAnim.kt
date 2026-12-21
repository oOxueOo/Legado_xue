package io.legado.app.ui.book.audio

import android.app.Dialog
import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.animation.AnimationUtils
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import io.legado.app.ui.widget.components.dialog.DialogMotion

/**
 * 三个音频弹窗（定时、倍速、更多）统一参考「跳过片头片尾」DialogFragment 的窗口动画：
 * 从当前 Activity 主题的 dialogTheme 解析 windowAnimationStyle，并读取其入场/退场时长。
 */
internal object AudioDialogAnim {
    private const val DEFAULT_ENTER_MS = DialogMotion.ENTER_MS
    private const val DEFAULT_EXIT_MS = DialogMotion.EXIT_MS

    fun resolveWindowAnimations(context: Context): Int {
        // 用默认 Dialog 解析 dialogTheme（与 DialogFragment 默认主题走同一条路径）
        val dialog = Dialog(context)
        val tv = TypedValue()
        val resolved = dialog.context.theme.resolveAttribute(
            android.R.attr.windowAnimationStyle,
            tv,
            true
        )
        return if (resolved) tv.resourceId else 0
    }

    fun durations(context: Context): Pair<Long, Long> {
        val style = resolveWindowAnimations(context)
        if (style == 0) return DEFAULT_ENTER_MS to DEFAULT_EXIT_MS
        val ta = context.obtainStyledAttributes(
            style,
            intArrayOf(
                android.R.attr.windowEnterAnimation,
                android.R.attr.windowExitAnimation
            )
        )
        val enterRes = ta.getResourceId(0, 0)
        val exitRes = ta.getResourceId(1, 0)
        ta.recycle()
        return loadDuration(context, enterRes, DEFAULT_ENTER_MS) to
            loadDuration(context, exitRes, DEFAULT_EXIT_MS)
    }

    private fun loadDuration(context: Context, resId: Int, fallback: Long): Long {
        if (resId == 0) return fallback
        return runCatching { AnimationUtils.loadAnimation(context, resId).duration.toLong() }
            .getOrNull()
            ?.takeIf { it > 0 }
            ?: fallback
    }

    /** 关闭系统窗口动画后，内容层用与原 dialogTheme 入场时长一致的纯淡入。 */
    fun fadeInContent(view: View, context: Context) {
        val (enterDuration, _) = durations(context)
        view.animate().cancel()
        view.animate()
            .alpha(1f)
            .setDuration(enterDuration)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    /** 退出时与原 dialogTheme 退场时长一致的纯淡出，结束后再真正关闭窗口。 */
    fun fadeOutContent(view: View, context: Context, onEnd: () -> Unit) {
        val (_, exitDuration) = durations(context)
        view.animate().cancel()
        view.animate()
            .alpha(0f)
            .setDuration(exitDuration)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction(onEnd)
            .start()
    }
}
