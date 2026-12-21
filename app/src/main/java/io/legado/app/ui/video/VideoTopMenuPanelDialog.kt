package io.legado.app.ui.video

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.legado.app.ui.book.audio.AudioDialogAnim
import io.legado.app.ui.theme.LegadoTheme

/**
 * 视频播放页顶栏右上角三点菜单：动画/位置/尺寸与音频更多菜单对齐，
 * 底色/文字颜色沿用视频设置侧边面板的主题色逻辑（不改成深棕固定色）。
 */
class VideoTopMenuPanelDialog(
    private val activity: Activity,
    private val anchor: View,
    private val items: List<Item>,
    private val onItemClick: (Int) -> Unit,
) {
    data class Item(val id: Int, val title: String)

    private var dialog: PanelDialog? = null
    private var animator: ValueAnimator? = null
    private var closing = false
    private var screenWidth = 0

    val isShowing: Boolean
        get() = dialog?.isShowing == true

    private inner class PanelDialog(activity: Activity) :
        Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar) {
        override fun dismiss() {
            requestClose()
        }

        fun dismissNow() {
            super.dismiss()
        }
    }

    fun show() {
        if (isShowing || activity.isFinishing || activity.isDestroyed) return
        stopAnimator()
        closing = false

        val dm = activity.resources.displayMetrics
        val density = dm.density
        val edgeMargin = (8 * density).toInt()
        screenWidth = dm.widthPixels
        val minWidth = (212 * density).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f, dm)
        }
        val maxTitleWidth = items.maxOfOrNull { paint.measureText(it.title) } ?: 0f
        val desiredWidth = (maxTitleWidth + 32 * density).toInt()
        val panelWidth = minOf(maxOf(minWidth, desiredWidth), screenWidth - edgeMargin * 2)

        val anchorLocation = IntArray(2)
        anchor.getLocationOnScreen(anchorLocation)
        val topY = (anchorLocation[1] + anchor.height + 2 * density).toInt().coerceAtLeast(0)
        val finalX = screenWidth - panelWidth - edgeMargin
        val maxHeightPx = (dm.heightPixels - topY - edgeMargin)
            .coerceAtLeast((160 * density).toInt())
        val maxHeightDp = (maxHeightPx / density).dp

        val lifecycleOwner = anchor.findViewTreeLifecycleOwner()
            ?: activity as? androidx.lifecycle.LifecycleOwner
        val viewModelStoreOwner = anchor.findViewTreeViewModelStoreOwner()
            ?: activity as? androidx.lifecycle.ViewModelStoreOwner
        val savedStateOwner = anchor.findViewTreeSavedStateRegistryOwner()
            ?: activity as? androidx.savedstate.SavedStateRegistryOwner

        val composeView = ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            lifecycleOwner?.let { setViewTreeLifecycleOwner(it) }
            viewModelStoreOwner?.let { setViewTreeViewModelStoreOwner(it) }
            savedStateOwner?.let { setViewTreeSavedStateRegistryOwner(it) }
            setContent {
                LegadoTheme {
                    VideoTopMenuPanel(
                        items = items,
                        maxHeightDp = maxHeightDp,
                        onClick = { id -> requestClose { onItemClick(id) } },
                    )
                }
            }
        }

        val panelDialog = PanelDialog(activity)
        panelDialog.setContentView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        panelDialog.setCanceledOnTouchOutside(true)
        panelDialog.setOnDismissListener {
            if (dialog === panelDialog) dialog = null
        }
        panelDialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            setWindowAnimations(0)
            setGravity(Gravity.TOP or Gravity.START)
            setLayout(panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
            val lp = attributes
            lp.x = screenWidth
            lp.y = topY
            lp.dimAmount = 0f
            lp.alpha = 0f
            attributes = lp
        }
        dialog = panelDialog
        panelDialog.show()

        val (enterDuration, _) = AudioDialogAnim.durations(activity)
        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = enterDuration
            interpolator = DecelerateInterpolator()
            addUpdateListener { animation ->
                val win = dialog?.window ?: return@addUpdateListener
                val lp = win.attributes
                val fraction = animation.animatedFraction
                lp.x = (screenWidth + (finalX - screenWidth) * fraction).toInt()
                lp.alpha = fraction
                win.attributes = lp
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animator !== animation) return
                    animator = null
                    val win = dialog?.window ?: return
                    val lp = win.attributes
                    lp.x = finalX
                    lp.alpha = 1f
                    win.attributes = lp
                }
            })
        }
        animator = anim
        anim.start()
    }

    fun dismiss() {
        requestClose()
    }

    fun dismissImmediately() {
        stopAnimator()
        finishClose()
    }

    private fun requestClose(after: (() -> Unit)? = null) {
        val d = dialog
        if (d == null || !d.isShowing) {
            finishClose()
            after?.invoke()
            return
        }
        if (closing) return
        closing = true
        val window = d.window
        val lp = window?.attributes
        if (window == null || lp == null || screenWidth <= 0) {
            finishClose()
            after?.invoke()
            return
        }
        stopAnimator()
        val startX = lp.x.toFloat()
        val startAlpha = lp.alpha.coerceIn(0f, 1f)
        val endX = screenWidth.toFloat()
        val (_, exitDuration) = AudioDialogAnim.durations(activity)
        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = exitDuration
            interpolator = AccelerateInterpolator()
            addUpdateListener { animation ->
                val curWindow = dialog?.window ?: return@addUpdateListener
                val curLp = curWindow.attributes
                val fraction = animation.animatedFraction
                curLp.x = (startX + (endX - startX) * fraction).toInt()
                curLp.alpha = startAlpha * (1f - fraction)
                curWindow.attributes = curLp
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animator !== animation) return
                    animator = null
                    finishClose()
                    after?.invoke()
                }
            })
        }
        animator = anim
        anim.start()
    }

    private fun finishClose() {
        val d = dialog
        dialog = null
        closing = false
        if (d is PanelDialog) {
            runCatching { d.dismissNow() }
        }
    }

    private fun stopAnimator() {
        val anim = animator
        animator = null
        anim?.cancel()
    }
}

@Composable
private fun VideoTopMenuPanel(
    items: List<VideoTopMenuPanelDialog.Item>,
    maxHeightDp: Dp,
    onClick: (Int) -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(1.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 0.dp,
            shadowElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeightDp)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp, bottom = 8.dp),
            ) {
                items.forEach { item ->
                    Text(
                        text = item.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onClick(item.id) }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                    )
                }
            }
        }
    }
}
