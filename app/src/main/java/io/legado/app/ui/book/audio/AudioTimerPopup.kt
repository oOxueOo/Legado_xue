package io.legado.app.ui.book.audio

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.legado.app.R
import io.legado.app.databinding.DialogAudioTimerInputBinding
import io.legado.app.databinding.SheetAudioTimerBinding
import io.legado.app.model.AudioPlay
import io.legado.app.service.AudioPlayService
import io.legado.app.utils.toastOnUi

/**
 * 音频播放页「定时关闭」：套听书X 的底部面板样式，半透明底 + 按背景明暗自动取字色。
 * 选项：关 / 5 / 15 / 30 / 60 分钟 / 自定义（1~180 分钟）。
 * 阅读X 服务端只有分钟定时，不做「章节结束时」。
 */
class AudioTimerPopup(private val context: Context) {

    private var closing = false
    private var currentRoot: View? = null

    private inner class AnimatedDialog(context: Context) :
        Dialog(context, android.R.style.Theme_Translucent_NoTitleBar) {
        override fun dismiss() {
            requestClose()
        }
        fun dismissNow() {
            super.dismiss()
        }
    }

    private fun requestClose(after: (() -> Unit)? = null) {
        val d = dialog
        if (d == null || !d.isShowing || closing) {
            after?.invoke()
            return
        }
        closing = true
        val root = currentRoot
        if (root == null || !root.isAttachedToWindow) {
            dialog = null
            currentRoot = null
            closing = false
            runCatching { (d as? AnimatedDialog)?.dismissNow() ?: d.dismiss() }
            after?.invoke()
            return
        }
        AudioDialogAnim.fadeOutContent(root, context) {
            if (dialog === d) {
                dialog = null
                currentRoot = null
            }
            closing = false
            runCatching { (d as? AnimatedDialog)?.dismissNow() ?: d.dismiss() }
            after?.invoke()
        }
    }

    companion object {
        private const val MAX_MINUTE = 180
        private const val SHEET_BG = 0xE61C1814.toInt()
        private const val ACCENT_LIGHT = 0xFFDDA96E.toInt()
        private const val ACCENT_DARK = 0xFF8A5A1E.toInt()
    }

    private var dialog: Dialog? = null

    val isShowing: Boolean
        get() = dialog?.isShowing == true

    fun show() {
        if (isShowing) return
        val act = context as? android.app.Activity
        if (act != null && (act.isFinishing || act.isDestroyed)) return
        val binding = SheetAudioTimerBinding.inflate(LayoutInflater.from(context))
        val normalColor = contrastTextColor(SHEET_BG)
        val subColor = withAlpha(normalColor, 0.62f)
        val accent = if (isLight(normalColor)) ACCENT_DARK else ACCENT_LIGHT

        // 导航栏底部 padding 提前算好再显示，避免弹出后 insets 回调改高度造成抖动
        val initialBottomPadding = binding.llSheet.paddingBottom
        val navBarHeight = act?.let {
            ViewCompat.getRootWindowInsets(it.window.decorView)
                ?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom
        } ?: 0
        if (navBarHeight > 0) {
            binding.llSheet.setPadding(
                binding.llSheet.paddingLeft,
                binding.llSheet.paddingTop,
                binding.llSheet.paddingRight,
                initialBottomPadding + navBarHeight
            )
        }
        binding.tvTimerSheetTitle.setTextColor(normalColor)
        binding.tvTimerSheetCurrent.setTextColor(accent)

        val current = AudioPlayService.timeMinute
        binding.tvTimerSheetCurrent.text = if (current > 0) {
            context.getString(R.string.timer_minutes, current)
        } else {
            context.getString(R.string.timer_off)
        }

        val five = context.getString(R.string.timer_minutes, 5)
        val fifteen = context.getString(R.string.timer_minutes, 15)
        val thirty = context.getString(R.string.timer_minutes, 30)
        val sixty = context.getString(R.string.timer_minutes, 60)
        binding.tvTimer5.text = five
        binding.tvTimer15.text = fifteen
        binding.tvTimer30.text = thirty
        binding.tvTimer60.text = sixty

        val options = listOf(
            binding.tvTimerOff to 0,
            binding.tvTimer5 to 5,
            binding.tvTimer15 to 15,
            binding.tvTimer30 to 30,
            binding.tvTimer60 to 60
        )
        options.forEach { (tv, value) ->
            tv.setTextColor(if (current == value) accent else normalColor)
            if (current == value) {
                tv.text = "${tv.text}  ✓"
            }
            tv.setOnClickListener {
                AudioPlay.setTimer(value)
                dismiss()
            }
        }
        binding.tvTimerCustom.setTextColor(
            if (current > 0 && current !in listOf(5, 15, 30, 60)) accent else normalColor
        )
        binding.tvTimerCustom.setOnClickListener {
            requestClose { showCustomInput() }
        }

        closing = false
        currentRoot = binding.root
        val d = AnimatedDialog(context)
        d.setContentView(binding.root)
        d.setCanceledOnTouchOutside(true)
        binding.root.alpha = 0f
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setDimAmount(0.45f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            // 关闭系统窗口动画，避免动画结束回到最终布局时再弹一下
            setWindowAnimations(0)
        }
        binding.root.setOnClickListener { dismiss() }
        binding.llSheet.setOnClickListener { }
        d.setOnDismissListener { if (dialog === d) dialog = null }
        dialog = d
        d.show()
        AudioDialogAnim.fadeInContent(binding.root, context)
    }

    fun dismiss() {
        requestClose()
    }

    private fun showCustomInput() {
        val act = context as? android.app.Activity
        if (act != null && (act.isFinishing || act.isDestroyed)) return
        val binding = DialogAudioTimerInputBinding.inflate(LayoutInflater.from(context))
        val textColor = contrastTextColor(SHEET_BG)
        val accent = if (isLight(textColor)) ACCENT_DARK else ACCENT_LIGHT
        binding.tvCustomTitle.setTextColor(textColor)
        binding.etMinute.setTextColor(textColor)
        binding.etMinute.setHintTextColor(withAlpha(textColor, 0.4f))
        binding.tvMinuteUnit.setTextColor(withAlpha(textColor, 0.6f))
        binding.tvCancel.setTextColor(withAlpha(textColor, 0.66f))
        binding.tvOk.setTextColor(accent)
        binding.etMinute.inputType = InputType.TYPE_CLASS_NUMBER

        val current = AudioPlayService.timeMinute
        if (current in 1..MAX_MINUTE) {
            binding.etMinute.setText(current.toString())
            binding.etMinute.setSelection(binding.etMinute.text.length)
        }

        closing = false
        currentRoot = binding.root
        binding.root.alpha = 0f
        val d = AnimatedDialog(context)
        d.setContentView(binding.root)
        d.setCanceledOnTouchOutside(true)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
            setDimAmount(0.45f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            setWindowAnimations(0)
        }
        binding.tvCancel.setOnClickListener { d.dismiss() }
        binding.tvOk.setOnClickListener {
            val minute = binding.etMinute.text.toString().trim().toIntOrNull()
            if (minute == null || minute <= 0 || minute > MAX_MINUTE) {
                Toast.makeText(context, R.string.timer_range_tip, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            AudioPlay.setTimer(minute)
            d.dismiss()
        }
        dialog = d
        d.setOnDismissListener {
            if (dialog === d) {
                dialog = null
                currentRoot = null
            }
        }
        dialog = d
        d.show()
        AudioDialogAnim.fadeInContent(binding.root, context)
        binding.etMinute.requestFocus()
    }

    /** 按背景实际亮度（透明度叠在黑底上估算）选浅色或深色字 */
    private fun contrastTextColor(bg: Int): Int {
        return if (isLight(bg)) 0xFF1B1712.toInt() else 0xFFF7F2E8.toInt()
    }

    private fun isLight(color: Int): Boolean {
        val a = Color.alpha(color) / 255f
        val r = Color.red(color) * a
        val g = Color.green(color) * a
        val b = Color.blue(color) * a
        val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        return lum > 0.55f
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        return Color.argb(
            (alpha * 255).toInt().coerceIn(0, 255),
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        )
    }
}
