package io.legado.app.ui.book.audio

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import io.legado.app.utils.dpToPx
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 倍速档位条：固定 7 档 (0.5/0.75/1.0/1.25/1.5/1.75/2.0)，
 * 档位数值在圆点上方，拖动自动吸附，当前档位暖金高亮。
 */
class AudioSpeedView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    companion object {
        val SPEEDS = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

        /** 倍速统一格式：整数/一位小数值保留 1 位（1.0/1.5/2.0），0.75/1.25/1.75 保留 2 位 */
        fun formatSpeedValue(speed: Float): String {
            val rounded = kotlin.math.round(speed * 100f) / 100f
            val tenths = kotlin.math.round(rounded * 10f)
            return if (abs(rounded * 10f - tenths) < 0.001f) {
                String.format(Locale.ROOT, "%.1f", rounded)
            } else {
                String.format(Locale.ROOT, "%.2f", rounded)
            }
        }

        /** 封面倍速胶囊文案：0.75X / 1.0X */
        fun formatSpeedBadge(speed: Float): String = formatSpeedValue(speed) + "X"

        val LABELS = Array(SPEEDS.size) { formatSpeedValue(SPEEDS[it]) }
        private const val TRACK_INSET_DP = 14f
        private const val TRACK_Y_DP = 30f
        private const val LABEL_BASELINE_DP = 12f
        private const val VIEW_HEIGHT_DP = 48f
    }

    var onSpeedChangeListener: ((Float) -> Unit)? = null

    private var selectedIndex = 2
    var speed: Float = SPEEDS[selectedIndex]
        private set

    private val accent = 0xFFDDA96E.toInt()
    private val normalColor = 0x99F7F2E8.toInt()
    private val trackColor = 0x33FFFFFF

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = trackColor
        strokeWidth = 3f.dpToPx()
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        strokeWidth = 3f.dpToPx()
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE6D9C4.toInt()
        style = Paint.Style.FILL
    }
    private val selectedDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12f.dpToPx()
        textAlign = Paint.Align.CENTER
    }

    init {
        isClickable = true
        isFocusable = true
    }

    fun setSpeed(newSpeed: Float, notify: Boolean = false) {
        val idx = nearestIndex(newSpeed)
        val changed = idx != selectedIndex
        selectedIndex = idx
        speed = SPEEDS[idx]
        contentDescription = formatSpeedValue(speed)
        invalidate()
        if (changed && notify) onSpeedChangeListener?.invoke(speed)
    }

    private fun nearestIndex(value: Float): Int {
        var best = 0
        var bestDiff = Float.MAX_VALUE
        SPEEDS.forEachIndexed { index, item ->
            val diff = abs(item - value)
            if (diff < bestDiff) {
                bestDiff = diff
                best = index
            }
        }
        return best
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = VIEW_HEIGHT_DP.dpToPx().toInt()
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    private fun startX(): Float = paddingLeft + TRACK_INSET_DP.dpToPx()
    private fun endX(): Float = width - paddingRight - TRACK_INSET_DP.dpToPx()
    private fun pointX(index: Int): Float {
        val start = startX()
        val end = endX()
        return if (SPEEDS.size <= 1) start else start + (end - start) * index / (SPEEDS.size - 1)
    }
    private fun trackY(): Float = paddingTop + TRACK_Y_DP.dpToPx()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val start = startX()
        val end = endX()
        val y = trackY()
        val selectedX = pointX(selectedIndex)
        canvas.drawLine(start, y, end, y, trackPaint)
        canvas.drawLine(start, y, selectedX, y, activePaint)
        val dotRadius = 5f.dpToPx()
        val selectedRadius = 7f.dpToPx()
        val baseline = paddingTop + LABEL_BASELINE_DP.dpToPx()
        for (i in SPEEDS.indices) {
            val x = pointX(i)
            val isSelected = i == selectedIndex
            labelPaint.color = if (isSelected) accent else normalColor
            labelPaint.typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            canvas.drawText(LABELS[i], x, baseline, labelPaint)
            canvas.drawCircle(x, y, if (isSelected) selectedRadius else dotRadius,
                if (isSelected) selectedDotPaint else dotPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                updateByX(event.x)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                updateByX(event.x)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    performClick()
                    onSpeedChangeListener?.invoke(speed)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun updateByX(x: Float) {
        val start = startX()
        val end = endX()
        if (end <= start) return
        val fraction = ((x - start) / (end - start)).coerceIn(0f, 1f)
        val idx = (fraction * (SPEEDS.size - 1)).roundToInt().coerceIn(0, SPEEDS.size - 1)
        if (idx != selectedIndex) {
            selectedIndex = idx
            speed = SPEEDS[idx]
            contentDescription = formatSpeedValue(speed)
            invalidate()
            onSpeedChangeListener?.invoke(speed)
        }
    }
}
