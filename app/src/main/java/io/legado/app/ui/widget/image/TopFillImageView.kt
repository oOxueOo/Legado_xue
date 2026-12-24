package io.legado.app.ui.widget.image

import android.content.Context
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView

/**
 * §183 详情页背景图：**按宽度铺满、顶部对齐**，不裁左右。
 *
 * centerCrop 是按「长边」放大再居中裁，宽高比小于容器的图（如 16:9 封面放到 1080×1392 里）
 * 会把左右各裁掉近一半。用户要的是「顶上到头、左右铺满、图在里边等比放大，扁图不管」，
 * 等价于 scale = 容器宽 / 图宽、translationY = 0：
 * - 竖长图：宽填满 → 高度溢出，只裁底部；
 * - 扁图：宽填满 → 高度不足，底部露出底色（由色膜/渐隐盖住，不做拉伸）。
 *
 * ScaleType.MATRIX 下 ImageView 不再自己算 drawMatrix，直接用我们设的 imageMatrix。
 * 尺寸/图层变化都要重算，统一走 [applyMatrix]。
 */
class TopFillImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : AppCompatImageView(context, attrs, defStyleAttr) {

    init {
        scaleType = ScaleType.MATRIX
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        applyMatrix()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyMatrix()
    }

    override fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        super.setPadding(left, top, right, bottom)
        applyMatrix()
    }

    private fun applyMatrix() {
        val d = drawable ?: return
        val iw = d.intrinsicWidth
        val ih = d.intrinsicHeight
        val vw = width - paddingLeft - paddingRight
        if (iw <= 0 || ih <= 0 || vw <= 0) return
        val scale = vw.toFloat() / iw
        imageMatrix = Matrix().apply {
            setScale(scale, scale)
            // 顶部对齐：容器顶部不额外留白，padding 由 ImageView 自己处理
            postTranslate(paddingLeft.toFloat(), paddingTop.toFloat())
        }
    }
}