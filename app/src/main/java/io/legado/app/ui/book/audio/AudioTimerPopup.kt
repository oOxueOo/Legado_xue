package io.legado.app.ui.book.audio

import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import io.legado.app.R
import io.legado.app.databinding.DialogAudioTimerCustomBinding
import io.legado.app.databinding.PopupAudioTimerBinding
import io.legado.app.model.AudioPlay
import io.legado.app.service.AudioPlayService

/**
 * 音频播放页「定时关闭」：一行纯文字选项（关 / 15 / 20 / 30 / 60 / 自定义）
 * 固定深棕暗色，不跟随主题
 */
class AudioTimerPopup(private val context: Context) :
    PopupWindow(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) {

    companion object {
        private const val COLOR_ACTIVE = 0xFFDDA96E.toInt()
        private const val COLOR_NORMAL = 0xFFF2EBDD.toInt()
        private const val MAX_MINUTE = 180
    }

    private val binding = PopupAudioTimerBinding.inflate(LayoutInflater.from(context))

    init {
        contentView = binding.root
        isTouchable = true
        isOutsideTouchable = true
        isFocusable = true
        binding.tvTimerOff.setOnClickListener { apply(0) }
        binding.tvTimer15.setOnClickListener { apply(15) }
        binding.tvTimer20.setOnClickListener { apply(20) }
        binding.tvTimer30.setOnClickListener { apply(30) }
        binding.tvTimer60.setOnClickListener { apply(60) }
        binding.tvTimerCustom.setOnClickListener { showCustom() }
        refresh()
    }

    /**
     * 显示在 [upper] 与 [lower] 之间的空隙正中（上下居中、左右居中）
     * [host] 传 Activity 的根视图，用来取可用宽度做一次测量
     */
    fun showBetween(upper: View, lower: View, host: View) {
        val width = if (host.width > 0) host.width else context.resources.displayMetrics.widthPixels
        contentView.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val cardTopPadding = contentView.paddingTop
        // 卡片本身高度（扣掉弹窗根布局的上下内边距）
        val cardHeight = contentView.measuredHeight - cardTopPadding - contentView.paddingBottom
        val loc = IntArray(2)
        upper.getLocationInWindow(loc)
        val upperLeft = loc[0]
        val upperViewBottom = loc[1] + upper.height
        // 上界取「15 秒按钮文字」的真实下沿：整行底边再扣掉行内 paddingBottom
        val upperTextBottom = upperViewBottom - upper.paddingBottom
        lower.getLocationInWindow(loc)
        // 下界取「曲名文字」的真实上沿
        val lowerTextTop = loc[1] + lower.paddingTop
        // 让「卡片上边 → 按钮文字」与「卡片下边 → 曲名文字」两段间距相等
        val cardTop = (upperTextBottom + lowerTextTop - cardHeight) / 2
        // 用「上方视图」做锚点：横向拉到窗口左边缘保证整行铺满、卡片自身居中
        refresh()
        showAsDropDown(upper, -upperLeft, cardTop - cardTopPadding - upperViewBottom)
    }

    override fun showAsDropDown(anchor: View?, xoff: Int, yoff: Int, gravity: Int) {
        refresh()
        super.showAsDropDown(anchor, xoff, yoff, gravity)
    }

    override fun showAtLocation(parent: View?, gravity: Int, x: Int, y: Int) {
        refresh()
        super.showAtLocation(parent, gravity, x, y)
    }

    private fun apply(minute: Int) {
        AudioPlay.setTimer(minute)
        refresh()
        dismiss()
    }

    private fun refresh() {
        val minute = AudioPlayService.timeMinute
        binding.tvTimerValue.text = if (minute <= 0) {
            context.getString(R.string.timer_off)
        } else {
            context.getString(R.string.timer_m, minute)
        }
        val items = listOf(
            binding.tvTimerOff to 0,
            binding.tvTimer15 to 15,
            binding.tvTimer20 to 20,
            binding.tvTimer30 to 30,
            binding.tvTimer60 to 60
        )
        items.forEach { item ->
            val (tv, value) = item
            tv.setTextColor(if (minute == value) COLOR_ACTIVE else COLOR_NORMAL)
        }
        // 非预设值（自定义分钟数）时不高亮任何预设项
        binding.tvTimerCustom.setTextColor(COLOR_NORMAL)
    }

    private fun showCustom() {
        dismiss()
        val cb = DialogAudioTimerCustomBinding.inflate(LayoutInflater.from(context))
        val popup = PopupWindow(
            cb.root,
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        popup.isFocusable = true
        popup.isOutsideTouchable = false
        // 卡片距顶约 28% 屏高
        (cb.llCustomCard.layoutParams as? FrameLayout.LayoutParams)?.let {
            it.topMargin = (context.resources.displayMetrics.heightPixels * 0.28f).toInt()
        }
        cb.flCustomRoot.setOnClickListener { popup.dismiss() }
        cb.llCustomCard.setOnClickListener { }
        cb.tvCancel.setOnClickListener { popup.dismiss() }
        cb.tvOk.setOnClickListener {
            val minute = cb.etMinute.text.toString().trim().toIntOrNull()
            if (minute == null || minute <= 0 || minute > MAX_MINUTE) {
                Toast.makeText(context, R.string.timer_range_tip, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            AudioPlay.setTimer(minute)
            popup.dismiss()
        }
        cb.etMinute.setText("")
        val anchorView = (context as? android.app.Activity)?.window?.decorView ?: binding.root
        popup.showAtLocation(anchorView, Gravity.TOP, 0, 0)
        cb.etMinute.requestFocus()
        cb.etMinute.post {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(cb.etMinute, InputMethodManager.SHOW_IMPLICIT)
        }
    }

}
