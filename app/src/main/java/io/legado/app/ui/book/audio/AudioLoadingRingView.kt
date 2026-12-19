package io.legado.app.ui.book.audio

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import io.legado.app.utils.dpToPx

/**
 * 播放按钮加载圆环：72dp 直径、3dp 线宽，颜色跟随播放图标（深色），
 * 覆盖在 80dp 白色播放圆钮之上；显隐由外部 upLoading 控制。
 */
class AudioLoadingRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val strokeWidth = 3f.dpToPx()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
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
        animator = null
        super.onDetachedFromWindow()
    }

    private fun updateAnimation() {
        if (isShown) {
            if (animator == null) {
                animator = ValueAnimator.ofFloat(0f, 360f).apply {
                    duration = 900
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = LinearInterpolator()
                    addUpdateListener {
                        rotation = -90f + (it.animatedValue as Float)
                        invalidate()
                    }
                    start()
                }
            } else if (animator?.isStarted != true) {
                animator?.start()
            }
        } else {
            animator?.cancel()
            animator = null
            rotation = -90f
        }
    }
}
