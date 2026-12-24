package io.legado.app.ui.widget

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.viewpager.widget.ViewPager

/**
 * 禁止左右滑动切页的 ViewPager（只禁自己，不影响子 View）。
 *
 * 主页用它替换最外层的 `view_pager_main`：书架分组、发现页内部还会横向滑动，
 * 外层跟着一起滑会导致「滑分组却切了整个页面」。所以只把外层的横向手势拦掉，
 * 内层列表/分组的滑动照旧。
 *
 * 实现上必须让 `onInterceptTouchEvent` 与 `onTouchEvent` 都返回 false：
 * 只覆写其中一个，另一个仍会把 DOWN 之后的 MOVE 当成切页处理；
 * 也不用 `setOnTouchListener`，那会吞掉子 View 的点击。
 */
class NonSwipeViewPager @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewPager(context, attrs) {

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = false

    override fun onTouchEvent(ev: MotionEvent?): Boolean = false
}