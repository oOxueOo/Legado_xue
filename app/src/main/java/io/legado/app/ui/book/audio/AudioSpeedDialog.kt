package io.legado.app.ui.book.audio

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import io.legado.app.R
import io.legado.app.databinding.DialogAudioSpeedBinding
import io.legado.app.model.AudioPlay
import io.legado.app.service.AudioPlayService
import java.util.Locale

/**
 * 倍速弹窗：加宽居中卡片，固定 7 个档位（0.5~2.0），拖动吸附、点档位即选，
 * 当前档位暖金高亮，选择后立即生效。
 */
class AudioSpeedDialog(private val context: Context) {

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
        private const val MIN_SPEED = 0.5f
        private const val MAX_SPEED = 2.0f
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
        binding.tvSpeedTitle.setTextColor(textColor)
        binding.tvSpeedValue.setTextColor(textColor)

        val raw = AudioPlayService.playSpeed.coerceIn(MIN_SPEED, MAX_SPEED)
        val current = AudioSpeedView.SPEEDS.minByOrNull { kotlin.math.abs(it - raw) } ?: 1.0f
        if (kotlin.math.abs(raw - current) > 0.001f) {
            AudioPlay.setSpeed(current)
        }

        fun updateValue(speed: Float) {
            val title = context.getString(R.string.audio_speed_title)
            binding.tvSpeedValue.text = String.format(
                Locale.ROOT,
                "%s: %s x",
                title,
                AudioSpeedView.formatSpeedValue(speed),
            )
        }
        updateValue(current)
        binding.speedView.setSpeed(current)
        binding.speedView.onSpeedChangeListener = { speed ->
            updateValue(speed)
            AudioPlay.setSpeed(speed)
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
            setGravity(Gravity.CENTER)
            setDimAmount(0.45f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            // 关闭系统窗口动画，避免动画结束回到最终布局时再弹一下
            setWindowAnimations(0)
        }
        binding.root.setOnClickListener { d.dismiss() }
        binding.llSpeedCard.setOnClickListener { }
        d.setOnDismissListener {
            if (dialog === d) {
                dialog = null
                currentRoot = null
            }
        }
        dialog = d
        d.show()
        AudioDialogAnim.fadeInContent(binding.root, context)
    }

    fun dismiss() {
        requestClose()
    }
}
