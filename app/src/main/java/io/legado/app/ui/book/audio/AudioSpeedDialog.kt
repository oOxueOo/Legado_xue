package io.legado.app.ui.book.audio

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.SeekBar
import io.legado.app.R
import io.legado.app.databinding.DialogAudioSpeedBinding
import io.legado.app.model.AudioPlay
import io.legado.app.service.AudioPlayService
import io.legado.app.ui.widget.seekbar.SeekBarChangeListener
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 倍速弹窗：套听书X 的居中对话框（标题 + 当前倍速文字 + 滑块），
 * 半透明底、按背景明暗自动取字色；范围 0.5~3.0，步进 0.05，拖动即时生效。
 */
class AudioSpeedDialog(private val context: Context) {

    companion object {
        private const val BG = 0xE61C1814.toInt()
        private const val MIN_SPEED = 0.5f
        private const val MAX_SPEED = 3.0f
        private const val STEP = 0.05f
        private const val SEEK_OFFSET = 50 // SeekBar 0..250 对应 0.50..3.00
    }

    private var dialog: Dialog? = null

    val isShowing: Boolean
        get() = dialog?.isShowing == true

    fun show() {
        if (isShowing) return
        val act = context as? android.app.Activity
        if (act != null && (act.isFinishing || act.isDestroyed)) return
        val binding = DialogAudioSpeedBinding.inflate(LayoutInflater.from(context))
        val textColor = 0xFFF7F2E8.toInt()
        val accent = 0xFFDDA96E.toInt()
        binding.tvSpeedTitle.setTextColor(textColor)
        binding.tvSpeedValue.setTextColor(textColor)

        val current = AudioPlayService.playSpeed.coerceIn(MIN_SPEED, MAX_SPEED)
        val seek = binding.seekBar
        seek.max = ((MAX_SPEED - MIN_SPEED) * 100).roundToInt()
        seek.progress = ((current * 100).roundToInt() - SEEK_OFFSET).coerceIn(0, seek.max)
        seek.progressTintList = ColorStateList.valueOf(accent)
        seek.thumbTintList = ColorStateList.valueOf(accent)
        seek.progressBackgroundTintList = ColorStateList.valueOf(0x33FFFFFF)

        fun updateValue(speed: Float) {
            val title = context.getString(R.string.audio_speed_title)
            binding.tvSpeedValue.text = String.format(Locale.ROOT, "%s: %.2f x", title, speed)
        }
        updateValue(current)

        seek.setOnSeekBarChangeListener(object : SeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                val raw = MIN_SPEED + progress / 100f
                val snapped = ((raw / STEP).roundToInt() * STEP)
                    .coerceIn(MIN_SPEED, MAX_SPEED)
                updateValue(snapped)
                if (fromUser) {
                    AudioPlay.setSpeed(snapped)
                }
            }
        })

        val d = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar)
        d.setContentView(binding.root)
        d.setCanceledOnTouchOutside(true)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
            setDimAmount(0.45f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        binding.root.setOnClickListener { d.dismiss() }
        binding.llSpeedCard.setOnClickListener { }
        d.setOnDismissListener { if (dialog === d) dialog = null }
        dialog = d
        d.show()
    }

    fun dismiss() {
        runCatching { dialog?.dismiss() }
        dialog = null
    }
}
