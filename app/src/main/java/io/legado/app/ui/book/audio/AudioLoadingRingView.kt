package io.legado.app.ui.book.audio

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import io.legado.app.R
import io.legado.app.utils.dpToPx

/**
 * 播放按钮加载圆环：细环（2dp 线宽）沿控件外沿绘制，外沿与白色播放按钮对齐，
 * 颜色固定为半透明浅灰黑，不随主题强调色变化；显隐由外部 upLoading 控制。
 */
class AudioLoadingRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val strokeWidth = 2f.dpToPx()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.audio_play_loading_ring)
        style = Paint.Style.STROKE
        strokeWidth = this@AudioLoadingRingView.strokeWidth
        strokeCap = Paint.Cap.ROUND
    }
    private val oval = RectF()
    private var rotation = -90f
    private var animator: ValueAnimator? = null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height)
        if (size <= 0) return
        // 描边外沿贴住控件边界，控件尺寸等于白色播放按钮直径
        val inset = strokeWidth / 2f
        val left = (width - size) / 2f + inset
        val top = (height - size) / 2f + inset
        oval.set(left, top, left + size - strokeWidth, top + size - strokeWidth)
        canvas.save()
        canvas.rotate(rotation, width / 2f, height / 2f)
        canvas.drawArc(oval, 0f, 270f, false, paint)
        canvas.restore()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        post { updateAnimation() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    private fun updateAnimation() {
        if (isShown) {
            // 复用同一个 ValueAnimator，避免每次显示/隐藏都重新创建动画对象
            val running = animator ?: ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 900
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    rotation = -90f + (it.animatedValue as Float)
                    invalidate()
                }
            }.also { animator = it }
            if (running.isStarted != true) {
                running.start()
            }
        } else {
            animator?.cancel()
            rotation = -90f
            invalidate()
        }
    }
}