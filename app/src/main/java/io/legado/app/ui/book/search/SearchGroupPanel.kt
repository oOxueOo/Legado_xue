package io.legado.app.ui.book.search

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.appcompat.widget.AppCompatRadioButton
import io.legado.app.R
import android.content.Context
import io.legado.app.utils.dpToPx
import kotlin.math.min

/**
 * §181 搜索页「搜索范围」面板（自绘 Popup，不再塞进顶栏溢出菜单）。
 *
 * 为什这么改：系统溢出菜单点任意一项必然 dismiss，做不到「即点即生效、点空白才关」，
 * 也需要把「全部书源」从方框改成圆点、分组做成可连续多选。所以整个范围选择换成自绘面板：
 * - 「全部书源」圆点单选，点它 = 清空所有分组选择；
 * - 每个已启用分组一个方块，多选，点一次就生效；
 * - 没有确定按钮，点面板外的空白关掉；
 * - 高度随条目数走，超过 70% 屏高就内部滚动，「全部书源」固定在第一行。
 *
 * 「自定义书源(N)」不进这个面板（仍是溢出菜单里那一行，选完书源才出现），
 * 面板底部留一个「选择书源…」入口去打开原来的多书源选择弹窗。
 */
class SearchGroupPanel(
    private val context: Context,
    private val searchScope: SearchScope,
    private val bgColor: Int,
    private val textColor: Int,
    private val onPickSources: () -> Unit,
) {

    private var popup: PopupWindow? = null
    private lateinit var rowBox: LinearLayout
    private var panelWidth = 0
    private var maxHeight = 0

    fun show(anchor: View, groups: List<String>) {
        val dm = context.resources.displayMetrics
        panelWidth = min((dm.widthPixels * 0.74f).toInt(), 360.dpToPx())
        maxHeight = (dm.heightPixels * 0.7f).toInt()

        rowBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 6.dpToPx(), 0, 6.dpToPx())
        }
        val scroll = ScrollView(context).apply {
            isFillViewport = false
            setBackgroundColor(bgColor)
            addView(rowBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        scroll.background = GradientDrawable().apply {
            cornerRadius = 12f.dpToPx()
            setColor(bgColor)
        }
        buildRows(groups)

        val widthSpec = View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST)
        scroll.measure(widthSpec, heightSpec)

        popup = PopupWindow(scroll, panelWidth, scroll.measuredHeight, true).apply {
            isOutsideTouchable = true
            isFocusable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = 8f.dpToPx()
        }
        // 面板从顶栏右侧往下弹（锚点用顶栏，不依赖具体某个菜单项）
        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val x = dm.widthPixels - panelWidth - 8.dpToPx()
        val y = loc[1] + anchor.height - 4.dpToPx()
        popup?.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y.coerceAtLeast(0))
    }

    fun dismiss() {
        popup?.dismiss()
        popup = null
    }

    private fun buildRows(groups: List<String>) {
        rowBox.removeAllViews()
        // 全部书源：圆点单选
        rowBox.addView(
            row(context.getString(R.string.all_source), searchScope.isAll(), radio = true) {
                searchScope.update("")
                buildRows(groups)
            },
        )
        groups.forEach { name ->
            val checked = !searchScope.isSource() && searchScope.displayNames.contains(name)
            rowBox.addView(
                row(name, checked, radio = false) {
                    toggleGroup(name)
                    buildRows(groups)
                },
            )
        }
        // 分隔线 + 选择书源入口
        rowBox.addView(
            View(context).apply { setBackgroundColor(withAlpha(textColor, 0.16f)) },
            LinearLayout.LayoutParams(MATCH_PARENT, 1.dpToPx()).apply {
                topMargin = 6.dpToPx()
                bottomMargin = 2.dpToPx()
            },
        )
        rowBox.addView(
            TextView(context).apply {
                text = context.getString(R.string.pick_book_source)
                setTextColor(textColor)
                textSize = 14f
                gravity = Gravity.CENTER_VERTICAL
                setPadding(18.dpToPx(), 0, 18.dpToPx(), 0)
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 46.dpToPx())
                setOnClickListener {
                    dismiss()
                    onPickSources()
                }
            },
        )
    }

    /** 一个可选行：全部书源用圆点，分组用方块；点一次就生效，面板不关 */
    private fun row(label: String, checked: Boolean, radio: Boolean, onClick: () -> Unit): View {
        val item: View = if (radio) {
            AppCompatRadioButton(context).apply {
                text = label
                isChecked = checked
                isClickable = false
            }
        } else {
            AppCompatCheckBox(context).apply {
                text = label
                isChecked = checked
                isClickable = false
            }
        }
        (item as TextView).apply {
            setTextColor(textColor)
            textSize = 14f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10.dpToPx(), 0, 14.dpToPx(), 0)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 46.dpToPx())
        }
        item.setOnClickListener { onClick() }
        return item
    }

    private fun toggleGroup(name: String) {
        if (searchScope.isSource()) {
            // 从「多书源」模式切回分组：直接以点到的分组重新开始
            searchScope.update(name)
            return
        }
        val current = searchScope.displayNames
        val next = if (current.contains(name)) current - name else current + name
        // 空列表会落到 "全部书源"，与第一行的语义一致
        searchScope.update(next)
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb(
            (alpha * 255).toInt().coerceIn(0, 255),
            Color.red(color),
            Color.green(color),
            Color.blue(color),
        )
}