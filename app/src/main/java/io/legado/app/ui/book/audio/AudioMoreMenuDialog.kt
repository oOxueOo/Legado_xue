package io.legado.app.ui.book.audio

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.core.content.ContextCompat
import io.legado.app.R

/**
 * 音频播放页「更多」菜单：自己用 Dialog 承载深棕圆角面板与原生 TextView / AppCompatCheckBox。
 *
 * 不用系统 PopupMenu 的窗口底板：在部分 ROM 上 PopupWindow 的窗口背景会被系统的浅色
 * 弹窗底色覆盖，导致深棕样式不生效；这里把底板直接画在内容根布局上，并在弹出前把
 * Dialog 窗口背景设为透明，保证颜色、圆角和复选框都由应用自己控制。
 *
 * 动画：从屏幕右侧外滑入 + 淡入，关闭时沿原路向右滑出 + 淡出；时长参考当前主题
 * dialogTheme（即「跳过片头片尾」DialogFragment 使用的那套窗口动画）。
 */
class AudioMoreMenuDialog(
    private val activity: Activity,
    private val anchor: View,
    private val items: List<Item>,
    private val onItemClick: (Int) -> Unit,
) {

    data class Item(
        val id: Int,
        val title: String,
        val checkable: Boolean = false,
        val checked: Boolean = false,
    )

    private var dialog: MenuDialog? = null
    private var animator: ValueAnimator? = null
    private var closing = false
    private var menuScreenWidth = 0

    val isShowing: Boolean
        get() = dialog?.isShowing == true

    private inner class MenuDialog(activity: Activity) :
        Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar) {

        override fun dismiss() {
            requestClose()
        }

        fun dismissNow() {
            super.dismiss()
        }
    }

    fun show() {
        if (isShowing || activity.isFinishing || activity.isDestroyed) return
        stopAnimator()
        closing = false

        val inflater = LayoutInflater.from(activity)
        val root = inflater.inflate(R.layout.dialog_audio_more_menu, null) as LinearLayout
        var maxTitleWidth = 0f
        var hasCheckable = false
        items.forEach { item ->
            val row = inflater.inflate(R.layout.item_audio_more_menu, root, false)
            val titleView = row.findViewById<TextView>(R.id.tv_more_menu_title)
            titleView.text = item.title
            maxTitleWidth = maxOf(maxTitleWidth, titleView.paint.measureText(item.title))
            val checkBox = row.findViewById<AppCompatCheckBox>(R.id.cb_more_menu_check)
            if (item.checkable) {
                hasCheckable = true
                checkBox.visibility = View.VISIBLE
                checkBox.buttonTintList =
                    ContextCompat.getColorStateList(activity, R.color.audio_more_menu_check)
                checkBox.isChecked = item.checked
            } else {
                checkBox.visibility = View.GONE
            }
            row.setOnClickListener {
                dismiss { onItemClick(item.id) }
            }
            root.addView(row)
        }

        val density = activity.resources.displayMetrics.density
        val edgeMargin = (8 * density).toInt()
        val screenWidth = activity.resources.displayMetrics.widthPixels
        menuScreenWidth = screenWidth
        // 常规字号下保持 212dp 宽度；系统大字号时按最长菜单文字撑开，但不超出屏幕
        val minMenuWidth = (212 * density).toInt()
        val rowPadding = (16 + 4) * density
        // 复选框保留原生 48dp 触摸区，避免强制缩小把方块裁掉
        val checkReserve = if (hasCheckable) (48 + 4) * density else 0f
        val desiredWidth = (maxTitleWidth + rowPadding + checkReserve + 4 * density).toInt()
        val menuWidth = minOf(maxOf(minMenuWidth, desiredWidth), screenWidth - edgeMargin * 2)
        val anchorLocation = IntArray(2)
        anchor.getLocationOnScreen(anchorLocation)
        val finalX = screenWidth - menuWidth - edgeMargin
        val menuDialog = MenuDialog(activity)
        menuDialog.setContentView(root)
        menuDialog.setCanceledOnTouchOutside(true)
        menuDialog.setOnDismissListener {
            if (dialog === menuDialog) dialog = null
        }
        menuDialog.window?.apply {
            // 窗口自身透明，底板由 root 的 bg_audio_popup_menu 绘制，避免被 ROM 的窗口底色盖住
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            // 允许窗口从屏幕右侧外滑入，不被系统裁在屏幕边界里
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            setWindowAnimations(0)
            setGravity(Gravity.TOP or Gravity.START)
            setLayout(menuWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
            val lp = attributes
            lp.x = screenWidth
            lp.y = anchorLocation[1] + anchor.height + (2 * density).toInt()
            lp.dimAmount = 0f
            lp.alpha = 0f
            attributes = lp
        }
        dialog = menuDialog
        menuDialog.show()

        val (enterDuration, _) = AudioDialogAnim.durations(activity)
        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = enterDuration
            interpolator = DecelerateInterpolator()
            addUpdateListener { animation ->
                val win = dialog?.window ?: return@addUpdateListener
                val lp = win.attributes
                val fraction = animation.animatedFraction
                lp.x = (screenWidth + (finalX - screenWidth) * fraction).toInt()
                lp.alpha = fraction
                win.attributes = lp
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animator !== animation) return
                    animator = null
                    val win = dialog?.window ?: return
                    val lp = win.attributes
                    lp.x = finalX
                    lp.alpha = 1f
                    win.attributes = lp
                }
            })
        }
        animator = anim
        anim.start()
    }

    fun dismiss(after: (() -> Unit)? = null) {
        requestClose(after)
    }

    /** Activity 销毁/立刻复用菜单时用，不播退场动画，避免残留窗口 */
    fun dismissImmediately() {
        stopAnimator()
        finishClose(null)
    }

    private fun requestClose(after: (() -> Unit)? = null) {
        val d = dialog
        if (d == null || !d.isShowing) {
            finishClose(after)
            return
        }
        if (closing) return
        closing = true
        val window = d.window
        val lp = window?.attributes
        if (window == null || lp == null || menuScreenWidth <= 0) {
            finishClose(after)
            return
        }
        stopAnimator()
        val startX = lp.x.toFloat()
        val startAlpha = lp.alpha.coerceIn(0f, 1f)
        val endX = menuScreenWidth.toFloat()
        val (_, exitDuration) = AudioDialogAnim.durations(activity)
        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = exitDuration
            interpolator = AccelerateInterpolator()
            addUpdateListener { animation ->
                val curWindow = dialog?.window ?: return@addUpdateListener
                val curLp = curWindow.attributes
                val fraction = animation.animatedFraction
                curLp.x = (startX + (endX - startX) * fraction).toInt()
                curLp.alpha = startAlpha * (1f - fraction)
                curWindow.attributes = curLp
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animator !== animation) return
                    animator = null
                    finishClose(after)
                }
            })
        }
        animator = anim
        anim.start()
    }

    private fun finishClose(after: (() -> Unit)?) {
        val d = dialog
        dialog = null
        closing = false
        if (d is MenuDialog) {
            runCatching { d.dismissNow() }
        }
        after?.invoke()
    }

    private fun stopAnimator() {
        val anim = animator
        animator = null
        anim?.cancel()
    }
}
