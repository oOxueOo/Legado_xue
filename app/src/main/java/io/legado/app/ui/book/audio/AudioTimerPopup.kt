package io.legado.app.ui.book.audio

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.Rect
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.ViewTreeObserver
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import io.legado.app.R
import io.legado.app.databinding.DialogAudioTimerCustomBinding
import io.legado.app.databinding.PopupAudioTimerBinding
import io.legado.app.model.AudioPlay
import io.legado.app.service.AudioPlayService

/**
 * 音频播放页「定时关闭」：一行纯文字选项（关 / 15 / 20 / 30 / 60 / 自定义）
 * 固定深棕暗色，不跟随主题
 */
class AudioTimerPopup(private val context: Context) :
    PopupWindow(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) {

    companion object {
        private const val COLOR_ACTIVE = 0xFFDDA96E.toInt()
        private const val COLOR_NORMAL = 0xFFF2EBDD.toInt()
        private const val MAX_MINUTE = 180
    }

    private val binding = PopupAudioTimerBinding.inflate(LayoutInflater.from(context))

    /** 上次 showBetween 传进来的上下两行，自定义弹窗复用同一套定位算法 */
    private var lastUpper: View? = null
    private var lastLower: View? = null

    init {
        contentView = binding.root
        isTouchable = true
        // 刚弹出时先不吃「点空白关闭」，否则同一次触摸的抬手会被判成 outside，弹窗一闪就没了。
        // showBetween 里显示完成后再延迟打开。
        isOutsideTouchable = false
        isFocusable = true
        binding.tvTimerOff.setOnClickListener { apply(0) }
        binding.tvTimer15.setOnClickListener { apply(15) }
        binding.tvTimer20.setOnClickListener { apply(20) }
        binding.tvTimer30.setOnClickListener { apply(30) }
        binding.tvTimer60.setOnClickListener { apply(60) }
        binding.tvTimerCustom.setOnClickListener { showCustom() }
        refresh()
    }

    /**
     * 显示在 [upper] 与 [lower] 之间的空隙正中（上下居中、左右居中）
     * [host] 传 Activity 的根视图，用来取可用宽度做一次测量
     */
    fun showBetween(upper: View, lower: View, host: View) {
        // 已经开着就关掉再重开，避免重复 show 被系统忽略（表现就是「点了没反应」）
        if (isShowing) dismiss()
        isOutsideTouchable = false
        lastUpper = upper
        lastLower = lower
        // 播放中界面每秒都在刷新，点击正好落在一次 layout 里时直接 show 会被 WindowManager 吞掉，
        // 排到下一帧再显示，才能稳定打开。
        host.post {
            if (isShowing) return@post
            if (host.isAttachedToWindow) {
                showNow(upper, lower, host)
            } else {
                // 极少见：页面刚创建、窗口还没挂上，再等一拍
                host.postDelayed({
                    if (!isShowing && host.isAttachedToWindow) showNow(upper, lower, host)
                }, 120)
            }
        }
    }

    /** 真正执行测量、定位、显示 */
    private fun showNow(upper: View, lower: View, host: View) {
        refresh()
        val width = if (host.width > 0) host.width else context.resources.displayMetrics.widthPixels
        contentView.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val framePaddingTop = contentView.paddingTop
        val cardHeight = contentView.measuredHeight - framePaddingTop - contentView.paddingBottom
        val cardTop = centerTop(textBottomInWindow(upper), textTopInWindow(lower), cardHeight)
        // 不再用 showAsDropDown 锚点偏移：锚点语义随 gravity/宽度变化，实测会整体窜到锚点上方。
        // 这里直接按窗口坐标绝对定位，坐标和 getLocationInWindow 同体系。
        runCatching {
            showAtLocation(host, Gravity.TOP or Gravity.START, 0, cardTop - framePaddingTop)
        }
        // 显示稳定后才允许「点空白关闭」
        contentView.postDelayed({ if (isShowing) isOutsideTouchable = true }, 260)
        contentView.post {
            if (!isShowing || contentView.height <= 0) return@post
            val h = contentView.height - contentView.paddingTop - contentView.paddingBottom
            val top = centerTop(textBottomInWindow(upper), textTopInWindow(lower), h)
            val wantedY = top - contentView.paddingTop
            // 兜底自校正：把「期望的屏幕 y」和「实际显示的屏幕 y」对一下，
            // 万一弹窗窗口和 Activity 窗口的原点差了状态栏/Insets，这里一次性补回来。
            val cvLoc = IntArray(2).also { contentView.getLocationOnScreen(it) }
            val hostLoc = IntArray(2).also { host.getLocationOnScreen(it) }
            val delta = hostLoc[1] + wantedY - cvLoc[1]
            val correctedY = if (delta in -2..2) wantedY else wantedY + delta
            update(0, correctedY, -1, -1)
        }
    }

    /** 两段空隙等距的卡片顶边，并保证不压到上下两行文字 */
    private fun centerTop(upperBottom: Int, lowerTop: Int, cardHeight: Int): Int {
        val gap = lowerTop - upperBottom
        if (gap <= cardHeight + 16) return upperBottom + 8
        val top = (gap - cardHeight) / 2 + upperBottom
        return top.coerceIn(upperBottom + 8, lowerTop - cardHeight - 8)
    }

    /** 容器里文字的底边（窗口坐标），拿不到文字时退回视图底边 */
    private fun textBottomInWindow(container: View): Int {
        val pos = IntArray(2)
        container.getLocationInWindow(pos)
        // 传进来的本身就是那段文字时，getLocationInWindow 已经给出它在窗口里的位置；
        // 再加它相对父容器的 top 就会把坐标算成两段之和（曲名在页面底部时能差出半屏）。
        if (container is TextView) {
            val layout = container.layout ?: return pos[1] + container.height
            return pos[1] + container.totalPaddingTop + layout.getLineBottom(layout.lineCount - 1)
        }
        val tv = findTextView(container) ?: return pos[1] + container.height
        val layout = tv.layout ?: return pos[1] + container.height
        return pos[1] + tv.top + tv.totalPaddingTop + layout.getLineBottom(layout.lineCount - 1)
    }

    /** 容器里文字的顶边（窗口坐标） */
    private fun textTopInWindow(container: View): Int {
        val pos = IntArray(2)
        container.getLocationInWindow(pos)
        if (container is TextView) {
            val layout = container.layout ?: return pos[1]
            return pos[1] + container.totalPaddingTop + layout.getLineTop(0)
        }
        val tv = findTextView(container) ?: return pos[1]
        val layout = tv.layout ?: return pos[1]
        return pos[1] + tv.top + tv.totalPaddingTop + layout.getLineTop(0)
    }

    private fun findTextView(v: View): TextView? {
        if (v is TextView) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                findTextView(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    override fun showAsDropDown(anchor: View?, xoff: Int, yoff: Int, gravity: Int) {
        if (isShowing) dismiss()
        isOutsideTouchable = false
        refresh()
        super.showAsDropDown(anchor, xoff, yoff, gravity)
        contentView.postDelayed({ if (isShowing) isOutsideTouchable = true }, 260)
    }

    override fun showAtLocation(parent: View?, gravity: Int, x: Int, y: Int) {
        refresh()
        super.showAtLocation(parent, gravity, x, y)
    }

    private fun apply(minute: Int) {
        AudioPlay.setTimer(minute)
        refresh()
        dismiss()
    }

    private fun refresh() {
        val minute = AudioPlayService.timeMinute
        binding.tvTimerValue.text = if (minute <= 0) {
            context.getString(R.string.timer_off)
        } else {
            context.getString(R.string.timer_m, minute)
        }
        val items = listOf(
            binding.tvTimerOff to 0,
            binding.tvTimer15 to 15,
            binding.tvTimer20 to 20,
            binding.tvTimer30 to 30,
            binding.tvTimer60 to 60
        )
        items.forEach { item ->
            val (tv, value) = item
            tv.setTextColor(if (minute == value) COLOR_ACTIVE else COLOR_NORMAL)
        }
        // 非预设值（自定义分钟数）时不高亮任何预设项
        binding.tvTimerCustom.setTextColor(COLOR_NORMAL)
    }

    private fun showCustom() {
        dismiss()
        // 页面正在退出时不再挂对话框，避免 WindowManager 抛异常
        val act = context as? android.app.Activity
        if (act != null && (act.isFinishing || act.isDestroyed)) return
        val cb = DialogAudioTimerCustomBinding.inflate(LayoutInflater.from(context))
        // 用 Dialog 承载：它是独立窗口，键盘弹起时系统会把窗口收缩到键盘上方，
        // 卡片跟着在可见区内重新落位，不会被输入法整个盖住（PopupWindow 在部分机型上不收缩）。
        val dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.setContentView(
            cb.root,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setDimAmount(0f)
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(false)
        cb.flCustomRoot.setOnClickListener { dialog.dismiss() }
        cb.llCustomCard.setOnClickListener { }
        cb.tvCancel.setOnClickListener { dialog.dismiss() }
        cb.tvOk.setOnClickListener {
            val minute = cb.etMinute.text.toString().trim().toIntOrNull()
            if (minute == null || minute <= 0 || minute > MAX_MINUTE) {
                Toast.makeText(context, R.string.timer_range_tip, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            AudioPlay.setTimer(minute)
            dialog.dismiss()
        }
        cb.etMinute.setText("")

        // 与定时卡片同一位置：落在「15 秒」行与曲名之间空隙的正中；
        // 键盘弹起后不再贴着曲名，而是整体挪到键盘上方可见区的正中，保证整张卡片都看得见。
        val anchorView = (context as? android.app.Activity)?.window?.decorView ?: binding.root
        val lp = cb.llCustomCard.layoutParams as FrameLayout.LayoutParams
        val pad = (12 * context.resources.displayMetrics.density).toInt()
        val screenH = context.resources.displayMetrics.heightPixels
        fun placeCard() {
            val cardH = cb.llCustomCard.height
            val rootH = cb.flCustomRoot.height
            if (cardH <= 0 || rootH <= 0) return
            val rootLoc = IntArray(2).also { cb.flCustomRoot.getLocationOnScreen(it) }
            val ancLoc = IntArray(2).also { anchorView.getLocationOnScreen(it) }
            // 可见区（已扣掉输入法、导航栏）在 root 坐标系里的高度
            val frame = Rect().also { cb.flCustomRoot.getWindowVisibleDisplayFrame(it) }
            val visibleInRoot = (frame.bottom - rootLoc[1]).coerceIn(0, rootH)
            // 键盘弹起有三种表现：窗口被系统压缩（rootH 变小）、窗口没缩但可见区变矮，
            // 或者两者都测不出来（个别机型的 getWindowVisibleDisplayFrame 不含输入法）；
            // 输入框一获得焦点键盘就会出来，所以拿焦点兜底，宁可偏上也别被键盘盖住。
            val keyboardUp = rootH < screenH * 0.72f ||
                (visibleInRoot in 1 until (rootH * 0.72f).toInt()) ||
                cb.etMinute.hasFocus()
            val avail = when {
                keyboardUp && rootH < screenH * 0.72f -> rootH          // 窗口已压缩，root 自身就是键盘上方
                keyboardUp -> visibleInRoot                             // 窗口没缩，按可见区高度算
                visibleInRoot > 0 -> visibleInRoot
                else -> rootH
            }
            val wanted = if (keyboardUp) {
                // 固定落在屏幕上部（约 1/6 屏高）：键盘占下半屏，这里一定在键盘上方，
                // 又不会压到中下部的曲名。
                (screenH * 0.16f).toInt()
            } else {
                // 弹窗窗口原点与宿主窗口原点对齐补偿（正常为 0）
                val off = rootLoc[1] - ancLoc[1]
                (targetCardTop(cardH) ?: (avail * 0.28f).toInt()) - off
            }
            val limit = if (keyboardUp) minOf(avail, (screenH * 0.52f).toInt()) else avail
            val top = wanted.coerceIn(pad, maxOf(pad, limit - cardH - pad))
            if (lp.topMargin != top) {
                lp.topMargin = top
                cb.llCustomCard.requestLayout()
            }
            if (cb.llCustomCard.visibility != View.VISIBLE) {
                cb.llCustomCard.visibility = View.VISIBLE
            }
        }

        cb.llCustomCard.visibility = View.INVISIBLE
        dialog.show()
        cb.llCustomCard.post { placeCard() }
        // 输入法弹出/收起的动画与窗口压缩不是一帧完成，多补几次落位
        for (delay in longArrayOf(120, 300, 600, 900)) {
            cb.llCustomCard.postDelayed({ if (dialog.isShowing) placeCard() }, delay)
        }
        val vto = cb.flCustomRoot.viewTreeObserver
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            if (dialog.isShowing) placeCard()
        }
        vto.addOnGlobalLayoutListener(listener)
        dialog.setOnDismissListener {
            if (vto.isAlive) vto.removeOnGlobalLayoutListener(listener)
        }
        cb.etMinute.requestFocus()
        cb.etMinute.post {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(cb.etMinute, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    /** 定时卡片的目标顶边（窗口坐标），拿不到上下行时返回 null */
    private fun targetCardTop(cardHeight: Int): Int? {
        val up = lastUpper ?: return null
        val low = lastLower ?: return null
        if (up.height <= 0 || low.height <= 0) return null
        return centerTop(textBottomInWindow(up), textTopInWindow(low), cardHeight)
    }

}
