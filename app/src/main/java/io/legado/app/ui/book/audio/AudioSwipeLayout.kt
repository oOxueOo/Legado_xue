package io.legado.app.ui.book.audio

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.constraintlayout.widget.ConstraintLayout
import io.legado.app.R
import kotlin.math.abs

/**
 * 播放页的右滑手势层（§153）。
 *
 * 目录只有一份——原来的整页目录 `TocActivity`。这里不画任何面板、也不做页面位移，
 * 只负责识别「右滑」这一个动作，然后回调给 Activity 去打开那个目录页；点章节名那一行走的同一条路径。
 *
 * 拖进度条时不能触发：进度条那一行的横拖是在调进度，按下点落在该区域时直接不接管。
 */
class AudioSwipeLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ConstraintLayout(context, attrs) {

    /** 右滑触发（Activity 挂到「打开目录」上）；为 null 时本类完全不拦事件 */
    var onSwipeRight: (() -> Unit)? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    /** 判定成右滑需要的最小横向位移 */
    private val swipeThreshold = 60f * resources.displayMetrics.density

    /** 挡住横向拖拽的区域（进度条），从这里按下时不识别手势 */
    private var blockedDragArea: View? = null

    private var downX = 0f
    private var lastX = 0f
    private var downY = 0f
    private var tracking = false

    override fun onFinishInflate() {
        super.onFinishInflate()
        blockedDragArea = findViewById(R.id.ll_player_progress)
    }

    private fun isInBlockedArea(x: Float, y: Float): Boolean {
        val area = blockedDragArea ?: return false
        if (area.visibility != View.VISIBLE) return false
        val loc = IntArray(2)
        area.getLocationInWindow(loc)
        val self = IntArray(2)
        getLocationInWindow(self)
        val px = loc[0] - self[0]
        val py = loc[1] - self[1]
        return x >= px && x <= px + area.width && y >= py && y <= py + area.height
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (onSwipeRight == null) return super.onInterceptTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                lastX = ev.x
                downY = ev.y
                tracking = false
            }

            MotionEvent.ACTION_MOVE -> {
                lastX = ev.x
                if (!tracking) {
                    val dx = lastX - downX
                    val dy = ev.y - downY
                    // 只认「往右、横向为主」的滑动；纵向滚动、往左都不接管
                    if (dx > swipeThreshold * 0.35f
                        && abs(dx) > abs(dy) * 1.5f
                        && !isInBlockedArea(downX, downY)
                    ) {
                        tracking = true
                        return true
                    }
                } else {
                    return true
                }
            }

            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> {
                tracking = false
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 从 onInterceptTouchEvent 接管时 DOWN 已经发过一次，这里兜一层
                downX = ev.x
                lastX = ev.x
                downY = ev.y
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                lastX = ev.x
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val fired = tracking && lastX - downX > swipeThreshold
                tracking = false
                if (fired) onSwipeRight?.invoke()
                return true
            }
        }
        return true
    }
}