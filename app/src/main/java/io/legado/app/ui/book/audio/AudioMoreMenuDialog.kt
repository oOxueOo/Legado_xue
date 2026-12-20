package io.legado.app.ui.book.audio

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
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

    private var dialog: Dialog? = null

    val isShowing: Boolean
        get() = dialog?.isShowing == true

    fun show() {
        if (isShowing || activity.isFinishing || activity.isDestroyed) return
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
                dismiss()
                onItemClick(item.id)
            }
            root.addView(row)
        }

        val density = activity.resources.displayMetrics.density
        val edgeMargin = (8 * density).toInt()
        val screenWidth = activity.resources.displayMetrics.widthPixels
        // 常规字号下保持 212dp 宽度；系统大字号时按最长菜单文字撑开，但不超出屏幕
        val minMenuWidth = (212 * density).toInt()
        val rowPadding = (16 + 4) * density
        // 复选框保留原生 48dp 触摸区，避免强制缩小把方块裁掉
        val checkReserve = if (hasCheckable) (48 + 4) * density else 0f
        val desiredWidth = (maxTitleWidth + rowPadding + checkReserve + 4 * density).toInt()
        val menuWidth = minOf(maxOf(minMenuWidth, desiredWidth), screenWidth - edgeMargin * 2)
        val anchorLocation = IntArray(2)
        anchor.getLocationOnScreen(anchorLocation)
        val menuDialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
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
            setGravity(Gravity.TOP or Gravity.START)
            setLayout(menuWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
            val lp = attributes
            lp.x = screenWidth - menuWidth - edgeMargin
            lp.y = anchorLocation[1] + anchor.height + (2 * density).toInt()
            lp.dimAmount = 0f
            attributes = lp
        }
        dialog = menuDialog
        menuDialog.show()
    }

    fun dismiss() {
        runCatching { dialog?.dismiss() }
        dialog = null
    }
}
