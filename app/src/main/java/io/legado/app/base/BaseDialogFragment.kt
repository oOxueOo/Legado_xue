package io.legado.app.base

import android.content.Context
import android.content.DialogInterface
import android.content.DialogInterface.OnDismissListener
import android.os.Build
import android.graphics.Outline
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowManager
import androidx.annotation.LayoutRes
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputLayout
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.help.config.AppConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.lib.theme.UiCorner
import io.legado.app.lib.theme.dialogPanelBackground
import io.legado.app.lib.theme.dialogPanelColor
import io.legado.app.utils.applyBottomSheetPanel
import io.legado.app.utils.dpToPx
import io.legado.app.utils.setBackgroundKeepPadding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.CoroutineContext

abstract class BaseDialogFragment(
    @LayoutRes layoutID: Int,
    private val adaptationSoftKeyboard: Boolean = false,
) : DialogFragment(layoutID) {

    private var onDismissListener: OnDismissListener? = null

    fun setOnDismissListener(onDismissListener: OnDismissListener?) {
        this.onDismissListener = onDismissListener
    }

    override fun onStart() {
        super.onStart()
        // 全应用 DialogFragment 统一弹窗动效时长（对齐下载弹窗）
        dialog?.window?.setWindowAnimations(R.style.DialogMotion)
        if (adaptationSoftKeyboard) {
            dialog?.window?.setBackgroundDrawableResource(R.color.transparent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            // 不加这个android 5.0对话框顶部会有空白
            setStyle(STYLE_NO_TITLE, 0)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val context = requireContext()
        if (adaptationSoftKeyboard) {
            val panel = view.findViewById<View>(R.id.vw_bg)
            panel?.setOnClickListener(null)
            view.setOnClickListener { dismiss() }
            if (panel != null) {
                applyDialogPanel(panel, null, dialogPanelColor(context))
            } else {
                // 少数 adaptation 弹窗是「全屏 CoordinatorLayout + sheet_container」结构
                view.post {
                    view.findViewById<View>(R.id.sheet_container)?.applyBottomSheetPanel(
                        context,
                        null,
                        dialogPanelColor(context),
                    )
                }
            }
        } else {
            view.setBackgroundColor(ThemeStore.backgroundColor())
            // 等子类 onStart 完成 setLayout/gravity 后再判断：
            // 居中浮层套 24dp 弹窗外壳；底部面板套顶部 24dp 圆角外壳；全宽/全高面板保持原样
            view.post {
                val window = dialog?.window ?: return@post
                val attrs = window.attributes
                val dm = view.resources.displayMetrics
                val fullWidth = attrs.width == ViewGroup.LayoutParams.MATCH_PARENT ||
                    attrs.width >= dm.widthPixels
                val fullHeight = attrs.height == ViewGroup.LayoutParams.MATCH_PARENT ||
                    attrs.height >= dm.heightPixels
                val isBottom = (attrs.gravity and Gravity.BOTTOM) == Gravity.BOTTOM
                when {
                    // P3：底部面板统一成顶部 24dp 圆角 + dialogPanelColor；全高面板仍留给沉浸页自行处理
                    isBottom && !fullHeight -> {
                        val color = dialogPanelColor(context)
                        view.applyBottomSheetPanel(context, window, color)
                        view.findViewById<View>(R.id.sheet_container)
                            ?.applyBottomSheetPanel(context, null, color)
                    }
                    !fullWidth && !fullHeight && !isBottom -> {
                        applyDialogPanel(view, window, dialogPanelColor(context))
                    }
                }
            }
        }
        onFragmentCreated(view, savedInstanceState)
        observeLiveBus() // 模板方法：子类覆写 observeLiveBus() 注册事件订阅，自动在 onViewCreated 中调用
    }

    /** 允许固定配色弹窗（如听书深棕弹窗）保留自己的底色，但外壳仍走统一 24dp 圆角 */
    protected open fun dialogPanelColor(context: Context): Int = context.dialogPanelColor

    private fun applyDialogPanel(view: View, window: Window?, color: Int) {
        val context = view.context
        view.background = dialogPanelBackground(context, color)
        window?.setBackgroundDrawable(dialogPanelBackground(context, color))
        val radius = UiCorner.dialogRadius(context)
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                if (v.width > 0 && v.height > 0) {
                    outline.setRoundRect(0, 0, v.width, v.height, radius)
                }
            }
        }
        view.clipToOutline = true
    }

    abstract fun onFragmentCreated(view: View, savedInstanceState: Bundle?)

    override fun show(manager: FragmentManager, tag: String?) {
        kotlin.runCatching {
            // 在每个add事务前增加一个remove事务，防止连续的add
            manager.beginTransaction().remove(this).commit()
            super.show(manager, tag)
        }.onFailure {
            AppLog.put("显示对话框失败 tag:$tag", it)
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        onDismissListener?.onDismiss(dialog)
    }

    fun <T> execute(
        scope: CoroutineScope = lifecycleScope,
        context: CoroutineContext = Dispatchers.IO,
        block: suspend CoroutineScope.() -> T,
    ) = Coroutine.async(scope, context) { block() }

    /**
     * 事件订阅入口（模板方法）
     *
     * 子类覆写此方法，调用 observeEvent() / observeEventSticky() 注册感兴趣的事件。
     * 由 BaseDialogFragment.onViewCreated() 自动调用，无需手动触发。
     * 观察者与 Fragment 生命周期绑定，销毁时自动移除，无需手动注销。
     */
    open fun observeLiveBus() {
    }

    fun findParentTextInputLayout(view: View): TextInputLayout? {
        var parent = view.parent
        while (parent != null && parent !is TextInputLayout) {
            parent = parent.parent
        }
        return parent
    }
}
