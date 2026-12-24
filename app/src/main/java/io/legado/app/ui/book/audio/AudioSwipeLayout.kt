package io.legado.app.ui.book.audio

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.animation.doOnEnd
import android.animation.ValueAnimator
import io.legado.app.R
import kotlin.math.abs

/**
 * 播放页的左右滑容器：两页横排，左边是目录、右边是播放页。
 *
 * 手指往右划 → 目录从左侧跟着手指推入；在目录页往左划 / 选中章节后 → 滑回播放页。
 * 之所以自己写而不用 ViewPager：播放页的内容（封面、书名块、进度条）原本就在这个 ConstraintLayout
 * 里，包一层 ViewPager 要改一整片约束和全部 binding 引用；这里只加一个容器做位移，风险小得多。
 *
 * 拖进度条时不能触发翻页：进度条那一行会调 `requestDisallowInterceptTouchEvent(true)`，
 * 这里另外再按"按下点是否落在进度条区域"兜一层。
 */
class AudioSwipeLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ConstraintLayout(context, attrs) {

    private var playerPage: View? = null
    private var tocPage: View? = null
    /** 挡住横向拖拽的区域（进度条），点按从这里开始时不翻页 */
    private var blockedDragArea: View? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 2f
    private var velocityTracker: VelocityTracker? = null

    private var downX = 0f
    private var downY = 0f
    /** 本次拖拽开始时的进度（0 或 1），拖拽过程中不随 fraction 变化 */
    private var dragStartFraction = 0f
    private var dragging = false
    private var animator: ValueAnimator? = null

    /** 0 = 播放页完全显示，1 = 目录页完全显示 */
    private var fraction = 0f
    private var pageWidth = 0

    /** 目录打开/关闭后的回调（Activity 用来刷新目录、还原状态栏） */
    var onPanelStateChanged: ((open: Boolean) -> Unit)? = null

    val isPanelOpen: Boolean get() = fraction > 0.5f

    override fun onFinishInflate() {
        super.onFinishInflate()
        playerPage = findViewById(R.id.page_player)
        tocPage = findViewById(R.id.page_toc)
        blockedDragArea = findViewById(R.id.ll_player_progress)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        pageWidth = w
        // 长度变化（首次布局、旋转、分屏）后按当前进度重新摆位，目录页始终贴在屏幕左侧外
        applyFraction()
    }

    private fun applyFraction() {
        val toc = tocPage ?: return
        val player = playerPage
        toc.translationX = -pageWidth + fraction * pageWidth
        player?.translationX = fraction * pageWidth
    }

    private fun setFraction(value: Float, notify: Boolean = false) {
        val old = fraction
        fraction = value.coerceIn(0f, 1f)
        applyFraction()
        if (notify) {
            val wasOpen = old > 0.5f
            val nowOpen = fraction > 0.5f
            if (wasOpen != nowOpen) onPanelStateChanged?.invoke(nowOpen)
        }
    }

    fun openPanel() {
        if (tocPage == null) return
        animateTo(1f)
    }

    fun closePanel() {
        if (fraction == 0f) return
        animateTo(0f)
    }

    private fun animateTo(target: Float) {
        animator?.cancel()
        val from = fraction
        val wasOpen = from > 0.5f
        animator = ValueAnimator.ofFloat(from, target).apply {
            duration = (260 * abs(target - from)).toLong().coerceAtLeast(120)
            addUpdateListener { setFraction(it.animatedValue as Float) }
            doOnEnd {
                val nowOpen = fraction > 0.5f
                if (wasOpen != nowOpen) onPanelStateChanged?.invoke(nowOpen)
            }
            start()
        }
    }

    private fun isInBlockedArea(x: Float, y: Float): Boolean {
        val area = blockedDragArea ?: return false
        if (area.visibility != View.VISIBLE) return false
        val loc = IntArray(2)
        area.getLocationInWindow(loc)
        val px = loc[0] - locationOnScreenX()
        val py = loc[1] - locationOnScreenY()
        return x >= px && x <= px + area.width && y >= py && y <= py + area.height
    }

    private fun locationOnScreenX(): Int {
        val loc = IntArray(2)
        getLocationInWindow(loc)
        return loc[0]
    }

    private fun locationOnScreenY(): Int {
        val loc = IntArray(2)
        getLocationInWindow(loc)
        return loc[1]
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (tocPage == null) return super.onInterceptTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                dragStartFraction = fraction
                dragging = false
                animator?.cancel()
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                if (!dragging) {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.5f) {
                        // 往右划开目录、往左划关目录；其余方向（含纵向滚动目录）不接管
                        val shouldOpen = fraction == 0f && dx > 0 &&
                            !isInBlockedArea(downX, downY)
                        val shouldClose = fraction == 1f && dx < 0
                        if (shouldOpen || shouldClose) {
                            dragging = true
                            return true
                        }
                    }
                } else {
                    return true
                }
            }

            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> {
                velocityTracker?.recycle()
                velocityTracker = null
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (tocPage == null) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 从 onInterceptTouchEvent 接管过来时 DOWN 已经发过，这里兜一次
                downX = ev.x
                downY = ev.y
                dragStartFraction = fraction
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                dragging = true
                if (pageWidth <= 0) return true
                val dx = ev.x - downX
                val next = (dragStartFraction + dx / pageWidth).coerceIn(0f, 1f)
                setFraction(next)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val tracker = velocityTracker
                tracker?.addMovement(ev)
                tracker?.computeCurrentVelocity(1000)
                val velocityX = tracker?.xVelocity ?: 0f
                velocityTracker?.recycle()
                velocityTracker = null
                val target = when {
                    velocityX > minFlingVelocity -> 1f
                    velocityX < -minFlingVelocity -> 0f
                    fraction > 0.35f -> 1f
                    else -> 0f
                }
                animateTo(target)
                dragging = false
                return true
            }
        }
        return true
    }
}