package io.legado.app.ui.book.audio

import android.annotation.SuppressLint
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import android.widget.SeekBar
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.viewModels
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.lifecycle.lifecycleScope
import com.dirror.lyricviewx.OnPlayClickListener
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.Status
import io.legado.app.constant.Theme
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.databinding.ActivityAudioPlayBinding
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.ThemeStore.Companion.accentColor
import io.legado.app.model.AudioPlay
import io.legado.app.model.BookCover
import io.legado.app.model.CacheBook
import io.legado.app.model.SourceCallBack
import io.legado.app.model.login.isLoginUiV2
import io.legado.app.service.AudioPlayService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.audio.config.AudioSkipCredits
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.widget.refreshTopBarContentColor
import io.legado.app.ui.widget.seekbar.SeekBarChangeListener
import io.legado.app.ui.widget.topBarContentColor
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.applyNavigationBarPadding
import io.legado.app.utils.dpToPx
import io.legado.app.utils.gone
import io.legado.app.utils.invisible
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setTintMutate
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toDurationTime
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import io.legado.app.utils.visible
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

/**
 * 音频播放
 */
@SuppressLint("ObsoleteSdkInt")
class AudioPlayActivity :
    VMBaseActivity<ActivityAudioPlayBinding, AudioPlayViewModel>(toolBarTheme = Theme.Dark),
    ChangeBookSourceDialog.CallBack,
    AudioPlay.CallBack {

    override val binding by viewBinding(ActivityAudioPlayBinding::inflate)
    override val viewModel by viewModels<AudioPlayViewModel>()
    private val audioTimerDialog by lazy { AudioTimerPopup(this) }
    private val speedControlDialog by lazy { AudioSpeedDialog(this) }
    private var adjustProgress = false
    private var lastTimerClickAt = 0L
    private var lastSeekTime = 0L
    private var lastCoverPath: String? = null
    private var coverInited = false
    private var coverRatio = DEFAULT_COVER_RATIO
    private var playMode = AudioPlay.PlayMode.LIST_END_STOP
    private var lyricOn = false
    private var oldLyric: String? = null
    private var menuCustomBtn: MenuItem? = null
    private var optionsMenu: Menu? = null
    private var playModeBubble: PopupWindow? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var bubbleDismissTask: Runnable? = null

    private val tocActivityResult = registerForActivityResult(TocActivityResult()) {
        it?.let {
            if (it[0] != AudioPlay.book?.durChapterIndex
                || it[1] == 0
            ) {
                AudioPlay.skipTo(it[0] as Int)
            }
        }
    }
    private val sourceEditResult =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upSource()
            }
        }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        binding.titleBar.setBackgroundResource(R.color.transparent)
        // 顶栏改成透明后重算前景色，避免标题沿用"不透明底"时的旧配色而与图标不同色（同书籍详情页）
        binding.titleBar.refreshTopBarContentColor()
        setupTitleBar()
        AudioPlay.register(this)
        viewModel.titleData.observe(this) { name ->
            val titleView = binding.tvAudioTitle
            if (titleView != null) {
                titleView.text = name
                titleView.isSelected = true
            } else {
                binding.titleBar.title = name
            }
            val lyric = AudioPlay.durChapter?.getVariable("lyric")?.takeIf { it.isNotBlank() }
            upLyric(lyric ?: AudioPlay.durLyric)
            binding.root.post { applyCoverFrame(coverRatio) }
        }
        viewModel.coverData.observe(this) {
            upCover(it)
        }
        viewModel.customBtnListData.observe(this) { menuCustomBtn?.isVisible = it }
        viewModel.initData(intent) {
            initListener()
        }
        initView()
        // 首帧布局完成后再按封面真实比例收放封面框（参考听书X CoverRow）
        binding.root.post { applyCoverFrame(coverRatio) }
    }

    /** 书名单独一行放在顶栏下方，用小一号的 15sp，跑马灯滚动 */
    private fun setupTitleBar() {
        binding.titleBar.toolbar.popupTheme = R.style.AudioPlayPopupTheme
        binding.tvAudioTitle?.apply {
            textSize = 15f
            ellipsize = TextUtils.TruncateAt.MARQUEE
            marqueeRepeatLimit = -1
            isSelected = true
        }
    }

    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.audio_play, menu)
        optionsMenu = menu
        menuCustomBtn = menu.findItem(R.id.menu_custom_btn)?.also {
            it.isVisible = viewModel.customBtnListData.value == true
        }
        /* 低于安卓6不显示调速按钮 */
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            menu.findItem(R.id.menu_speed)?.isVisible = false
        }
        updatePlayModeIcon()
        return super.onCompatCreateOptionsMenu(menu)
    }

    override fun onMenuOpened(featureId: Int, menu: Menu): Boolean {
        menu.findItem(R.id.menu_login)?.isVisible =
            AudioPlay.bookSource?.let { !it.loginUrl.isNullOrBlank() || it.isLoginUiV2() } ?: false
        menu.findItem(R.id.menu_wake_lock)?.isChecked = AppConfig.audioPlayUseWakeLock
        menu.findItem(R.id.menu_audio_play_cache)?.isChecked = AppConfig.audioPlayCacheEnabled
        val color = binding.titleBar.topBarContentColor()
        menu.findItem(R.id.menu_play_mode)?.setIcon(playMode.iconRes)
        listOf(
            R.id.menu_custom_btn,
            R.id.menu_change_source,
            R.id.menu_timer,
            R.id.menu_play_mode,
            R.id.menu_speed,
            R.id.menu_audio_cache
        ).forEach { id ->
            menu.findItem(id)?.icon?.setTintMutate(color)
        }
        return super.onMenuOpened(featureId, menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_custom_btn -> {
                AudioPlay.bookSource?.let { source ->
                    AudioPlay.book?.let { book ->
                        SourceCallBack.callBackBtn(
                            this,
                            SourceCallBack.CLICK_CUSTOM_BUTTON,
                            source,
                            book,
                            AudioPlay.durChapter,
                            BookType.audio
                        )
                    }
                }
            }
            R.id.menu_change_source -> AudioPlay.book?.let {
                showDialogFragment(ChangeBookSourceDialog(it.name, it.author))
            }
            R.id.menu_timer -> showTimerDialog()
            R.id.menu_speed -> speedControlDialog.show()
            R.id.menu_play_mode -> onPlayModeButtonClick()

            R.id.menu_login -> AudioPlay.bookSource?.let {
                startActivity<SourceLoginActivity> {
                    putExtra("bookType", BookType.audio)
                }
            }

            R.id.menu_wake_lock -> AppConfig.audioPlayUseWakeLock = !AppConfig.audioPlayUseWakeLock
            R.id.menu_audio_play_cache ->
                AppConfig.audioPlayCacheEnabled = !AppConfig.audioPlayCacheEnabled

            R.id.menu_audio_cache -> showAudioCacheRangeDialog()
            R.id.menu_copy_audio_url -> {
                AudioPlay.book?.let {
                    val url = AudioPlayService.url
                    SourceCallBack.callBackBtn(
                        this,
                        SourceCallBack.CLICK_COPY_PLAY_URL,
                        AudioPlay.bookSource,
                        it,
                        AudioPlay.durChapter,
                        BookType.audio,
                        url
                    ) {
                        sendToClip(url)
                    }
                }
            }
            R.id.menu_edit_source -> AudioPlay.bookSource?.let {
                sourceEditResult.launch {
                    putExtra("sourceUrl", it.bookSourceUrl)
                }
            }

            /* 跳过片头片尾设定按钮 */
            R.id.menu_skip_credits -> AudioPlay.book?.let {
                showDialogFragment(AudioSkipCredits.newInstance(it))
            }

            R.id.menu_log -> showDialogFragment<AppLogDialog>()
        }
        return super.onCompatOptionsItemSelected(item)
    }

    private fun showTimerDialog() {
        // 防连点
        val now = SystemClock.elapsedRealtime()
        if (now - lastTimerClickAt < 300) return
        lastTimerClickAt = now
        if (audioTimerDialog.isShowing) {
            audioTimerDialog.dismiss()
        } else {
            audioTimerDialog.show()
        }
    }

    /**
     * 章节缓存弹窗：弹窗只负责选范围，确认后立刻消失，
     * 所以实际动作放在 Activity 的作用域里做（弹窗自己的协程会被一起取消）。
     */
    private fun showAudioCacheRangeDialog() {
        val book = AudioPlay.book ?: return
        showDialogFragment(AudioCacheRangeDialog { start, end ->
            //CacheBook 按 bookUrl 取书，书还没入库（例如没放入书架）时缓存不成立，先查一次目录避免静默失败
            lifecycleScope.launch(IO) {
                val chapters = appDb.bookChapterDao.getChapterList(book.bookUrl, start - 1, end - 1)
                if (chapters.isEmpty()) {
                    toastOnUi(R.string.chapter_list_empty)
                } else {
                    CacheBook.start(this@AudioPlayActivity, book, start - 1, end - 1)
                    toastOnUi(R.string.download_start)
                }
            }
        })
    }

    private fun initView() {
        observeEventSticky<AudioPlay.PlayMode>(EventBus.PLAY_MODE_CHANGED) {
            playMode = it
            updatePlayModeIcon()
        }
        binding.playerProgress.setOnSeekBarChangeListener(object : SeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                binding.tvDurTime.text = progress.toDurationTime()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
                adjustProgress = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                adjustProgress = false
                //时长未知（max 为 0）时没有可定位的位置，别把已保存的播放进度打成 0
                if (seekBar.max <= 0) return
                AudioPlay.adjustProgress(seekBar.progress)
            }
        })
        /* 横屏旧布局保留的控件也接上新弹窗，避免点了没反应 */
        binding.ivTimer?.setOnClickListener { showTimerDialog() }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            binding.ivSpeedControl?.invisible()
        }
        binding.ivSpeedControl?.setOnClickListener {
            speedControlDialog.show()
        }
        binding.llPlayMenu.applyNavigationBarPadding()
    }

    private fun initListener() {
        binding.ivPlayMode?.setOnClickListener {
            onPlayModeButtonClick()
        }
        binding.fabPlayStop.setOnClickListener {
            playButton()
        }
        binding.ivSkipNext.setOnClickListener {
            // 换集按钮：无视播放模式，单集循环下也是"下一集"
            AudioPlay.nextChapter()
        }
        binding.ivSkipPrevious.setOnClickListener {
            AudioPlay.prevChapter()
        }
        binding.ivSkipBack?.setOnClickListener { seekBy(-15_000) }
        binding.ivSkipFwd?.setOnClickListener { seekBy(15_000) }
        // 横屏旧布局的文字快退快进
        binding.tvSkipBack?.setOnClickListener { seekBy(-15_000) }
        binding.tvSkipFwd?.setOnClickListener { seekBy(15_000) }
        // 竖屏：章节名 + 下拉箭头在同一居中组里，整组可点；横屏旧布局仍点文本
        binding.llChapterTitle?.setOnClickListener { openToc() }
        binding.tvSubTitle.setOnClickListener { openToc() }
        binding.ivChapterArrow?.setOnClickListener { openToc() }
        binding.ivChapter?.setOnClickListener { openToc() }
    }

    private fun openToc() {
        AudioPlay.book?.let {
            tocActivityResult.launch(it.bookUrl)
        }
    }

    private fun updatePlayModeIcon() {
        optionsMenu?.findItem(R.id.menu_play_mode)?.let { item ->
            item.setIcon(playMode.iconRes)
            item.icon?.setTintMutate(binding.titleBar.topBarContentColor())
        }
        binding.ivPlayMode?.setImageResource(playMode.iconRes)
    }

    private fun playModeLabelRes(mode: AudioPlay.PlayMode): Int {
        return when (mode) {
            AudioPlay.PlayMode.LIST_END_STOP -> R.string.play_mode_sequential
            AudioPlay.PlayMode.SINGLE_LOOP -> R.string.play_mode_single_loop
            AudioPlay.PlayMode.RANDOM -> R.string.play_mode_random
            AudioPlay.PlayMode.LIST_LOOP -> R.string.play_mode_list_loop
        }
    }


    private fun findPlayModeAnchor(): View? {
        val toolbar = binding.titleBar.toolbar
        toolbar.findViewById<View>(R.id.menu_play_mode)?.let { return it }
        val label = getString(R.string.play_mode)
        for (i in 0 until toolbar.childCount) {
            val child = toolbar.getChildAt(i)
            if (child is ViewGroup) {
                for (j in 0 until child.childCount) {
                    val v = child.getChildAt(j)
                    if (v.contentDescription?.toString() == label) return v
                }
            }
        }
        return binding.ivPlayMode
    }

    /** 只有用户主动点播放模式按钮才弹一次文字提示，切书/恢复状态不弹 */
    private fun onPlayModeButtonClick() {
        AudioPlay.changePlayMode()
        playMode = AudioPlay.playMode
        updatePlayModeIcon()
        showPlayModeBubble(playMode)
    }

    /** 播放模式切换后在按钮正下方浮出胶囊提示，约 1.5 秒淡出 */
    private fun showPlayModeBubble(mode: AudioPlay.PlayMode) {
        dismissPlayModeBubble()
        val anchor = findPlayModeAnchor() ?: return
        val tv = TextView(this).apply {
            text = getString(playModeLabelRes(mode))
            textSize = 15f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(16.dpToPx(), 8.dpToPx(), 16.dpToPx(), 8.dpToPx())
            setBackgroundResource(R.drawable.bg_play_mode_bubble)
            includeFontPadding = false
        }
        tv.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val popup = PopupWindow(
            tv,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isOutsideTouchable = false
            isFocusable = false
            elevation = 4.dpToPx().toFloat()
        }
        val xoff = ((anchor.width - tv.measuredWidth) / 2f).toInt()
        val yoff = 4.dpToPx()
        runCatching { popup.showAsDropDown(anchor, xoff, yoff, Gravity.START) }
        playModeBubble = popup
        val task = Runnable {
            if (popup.isShowing) {
                tv.animate()
                    .alpha(0f)
                    .setDuration(220)
                    .withEndAction { runCatching { popup.dismiss() } }
                    .start()
            }
        }
        bubbleDismissTask = task
        mainHandler.postDelayed(task, 1500)
    }

    private fun dismissPlayModeBubble() {
        bubbleDismissTask?.let { mainHandler.removeCallbacks(it) }
        bubbleDismissTask = null
        runCatching { playModeBubble?.dismiss() }
        playModeBubble = null
    }

    /**
     * 在原进度上前后跳转指定毫秒，超出范围时贴边
     * 连点做 120ms 节流，避免反复写库与重复下发 seek
     */
    private fun seekBy(offset: Int) {
        val now = System.currentTimeMillis()
        if (now - lastSeekTime < 120) return
        lastSeekTime = now
        val max = binding.playerProgress.max
        val target = AudioPlay.durChapterPos + offset
        val bounded = when {
            target < 0 -> 0
            max > 0 && target > max -> max
            else -> target
        }
        if (bounded == AudioPlay.durChapterPos) return
        AudioPlay.adjustProgress(bounded)
    }

    private fun upCover(path: String?) {
        // 同一本书切集时封面不变，跳过模糊背景重算，避免每次切集都跑一遍高斯模糊
        if (coverInited && path == lastCoverPath) return
        coverInited = true
        lastCoverPath = path
        val sourceOrigin = AudioPlay.bookSource?.bookSourceUrl
        // 先取缓存比例占位（没有就按竖版 4:3），测到真实比例后再校正
        coverRatio = AudioCoverAspect.get(path) ?: DEFAULT_COVER_RATIO
        binding.root.post { applyCoverFrame(coverRatio) }
        // 横竖屏封面控件类型不同（ShapeableImageView / CircleImageView），
        // ViewBinding 合并后 ivCover 的类型是 View，这里显式按 ImageView 使用
        val coverView = binding.ivCover as ImageView
        BookCover.load(this, path, sourceOrigin = sourceOrigin, centerCrop = false) {
            BookCover.loadBlur(this, path, sourceOrigin = sourceOrigin)
                .into(binding.ivBg)
        }.into(coverView)
        BookCover.loadAspectRatio(this, path, sourceOrigin = sourceOrigin) { ratio ->
            if (ratio != null && lastCoverPath == path) {
                AudioCoverAspect.put(path, ratio)
                if (abs(ratio - coverRatio) > RATIO_TOLERANCE) {
                    coverRatio = ratio
                    binding.root.post { applyCoverFrame(ratio) }
                }
            }
        }
    }

    /**
     * 参考听书X：先划一块统一封面边界（最大 300×420dp，居中），
     * 封面按原图真实高宽比 fit 进边界并水平+垂直居中，不裁切、不变形。
     * 竖版常见 3:4 约占 300×400dp，横版 16:9 约占 300×169dp，超长竖版触高后缩宽居中。
     */
    private fun applyCoverFrame(ratio: Float) {
        if (ratio <= 0f) return
        val root = binding.root
        val title = binding.tvAudioTitle ?: return
        val chapterRow = binding.llChapterRow ?: return
        val box = binding.flCoverBox ?: return
        val wrap = binding.clCoverWrap ?: return
        if (root.width <= 0 || title.height <= 0) return
        val boxLp = box.layoutParams as? ConstraintLayout.LayoutParams ?: return
        val wrapLp = wrap.layoutParams as? FrameLayout.LayoutParams ?: return
        val titleLp = title.layoutParams as? ConstraintLayout.LayoutParams
        val availW = root.width - 60.dpToPx()
        if (availW <= 0) return
        val gapTitle = titleLp?.bottomMargin ?: 0
        val gapChapter = boxLp.bottomMargin
        val availH = chapterRow.top - binding.titleBar.bottom -
            title.height - gapTitle - gapChapter
        if (availH <= 0) return
        val maxW = 300.dpToPx()
        val maxH = 420.dpToPx()
        var boundW = minOf(maxW, availW)
        var boundH = minOf(maxH, availH, (boundW.toFloat() * maxH / maxW).toInt())
        boundW = minOf(boundW, (boundH.toFloat() * maxW / maxH).toInt())
        if (boundW <= 0 || boundH <= 0) return
        if (boxLp.width != boundW || boxLp.height != boundH) {
            boxLp.width = boundW
            boxLp.height = boundH
            boxLp.horizontalBias = 0.5f
            box.layoutParams = boxLp
        }
        val byWidth = boundW * ratio
        val coverW: Int
        val coverH: Int
        if (byWidth <= boundH) {
            coverW = boundW
            coverH = byWidth.toInt()
        } else {
            coverH = boundH
            coverW = (boundH / ratio).toInt()
        }
        if (coverW <= 0 || coverH <= 0) return
        if (wrapLp.width != coverW || wrapLp.height != coverH) {
            wrapLp.width = coverW
            wrapLp.height = coverH
            wrapLp.gravity = Gravity.CENTER
            wrap.layoutParams = wrapLp
        }
    }

    companion object {
        /** 未测到比例前先按竖版 4:3（高/宽）占位，同听书X */
        private const val DEFAULT_COVER_RATIO = 4f / 3f
        private const val RATIO_TOLERANCE = 0.01f
    }

    override fun upLyric(lyric: String?) {
        if (oldLyric == lyric) return
        oldLyric = lyric
        val view = binding.lyricViewX
        if (lyric.isNullOrBlank() || view == null) {
            view?.gone()
            return
        }
        view.loadLyric(lyric)
        view.visible()
        if (lyricOn) {
            upLyricP(AudioPlay.durChapterPos)
        } else {
            lyricOn = true
            view.apply {
                setNormalTextSize(50F)
                setCurrentTextSize(60F)
                setTimelineTextColor(accentColor)
                setDraggable(true, object : OnPlayClickListener {
                    override fun onPlayClick(time: Long): Boolean {
                        AudioPlay.adjustProgress(time.toInt())
                        playButton(false)
                        return true
                    }
                })
            }
            view.postDelayed({
                upLyricP(AudioPlay.durChapterPos)
            }, 100)
        }
    }

    override fun upLyricP(position: Int) {
        binding.lyricViewX?.updateTime(position.toLong(), false)
    }

    private fun playButton(noLyr: Boolean = true) {
        val status = AudioPlay.status
        when (status) {
            Status.PLAY if noLyr -> {
                AudioPlay.pause(this)
            }
            Status.PAUSE -> {
                AudioPlay.resume(this)
            }
            else -> {
                AudioPlay.loadOrUpPlayUrl()
            }
        }
    }

    override val oldBook: Book?
        get() = AudioPlay.book

    override fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>) {
        if (book.isAudio) {
            viewModel.changeTo(source, book, toc)
        } else {
            AudioPlay.stop()
            lifecycleScope.launch {
                withContext(IO) {
                    AudioPlay.book?.migrateTo(book, toc)
                    book.removeType(BookType.updateError)
                    AudioPlay.book?.delete()
                    appDb.bookDao.insert(book)
                }
                startActivityForBook(book)
                finish()
            }
        }
    }

    override fun finish() {
        val book = AudioPlay.book ?: return super.finish()
        if (AudioPlay.inBookshelf) {
            callBackBookEnd()
            return super.finish()
        }
        if (!AppConfig.showAddToShelfAlert) {
            callBackBookEnd()
            viewModel.removeFromBookshelf { super.finish() }
        } else {
            alert(title = getString(R.string.add_to_bookshelf)) {
                setMessage(getString(R.string.check_add_bookshelf, book.name))
                okButton {
                    AudioPlay.book?.removeType(BookType.notShelf)
                    AudioPlay.book?.save()
                    SourceCallBack.callBackBook(SourceCallBack.ADD_BOOK_SHELF, AudioPlay.bookSource, AudioPlay.book)
                    AudioPlay.inBookshelf = true
                    setResult(RESULT_OK)
                }
                noButton {
                    callBackBookEnd()
                    viewModel.removeFromBookshelf { super.finish() }
                }
            }
        }
    }

    private fun callBackBookEnd() {
        SourceCallBack.callBackBook(SourceCallBack.END_READ, AudioPlay.bookSource, AudioPlay.book, AudioPlay.durChapter)
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching {
            audioTimerDialog.dismiss()
            speedControlDialog.dismiss()
            dismissPlayModeBubble()
        }
        if (AudioPlay.status != Status.PLAY) {
            AudioPlay.stop()
        }
        AudioPlay.unregister(this)
    }

    @SuppressLint("SetTextI18n")
    override fun observeLiveBus() {
        observeEvent<Boolean>(EventBus.MEDIA_BUTTON) {
            if (it) {
                playButton()
            }
        }
        observeEventSticky<Int>(EventBus.AUDIO_STATE) {
            AudioPlay.status = it
            if (it == Status.PLAY) {
                binding.fabPlayStop.setImageResource(R.drawable.ic_pause_24dp)
            } else {
                binding.fabPlayStop.setImageResource(R.drawable.ic_play_24dp)
            }
        }
        observeEventSticky<String>(EventBus.AUDIO_SUB_TITLE) {
            binding.tvSubTitle.text = it
            binding.ivSkipPrevious.isEnabled = AudioPlay.durChapterIndex > 0
            binding.ivSkipNext.isEnabled =
                AudioPlay.durChapterIndex < AudioPlay.simulatedChapterSize - 1
        }
        observeEventSticky<Int>(EventBus.AUDIO_SIZE) {
            binding.playerProgress.max = it
            binding.tvAllTime.text = it.toDurationTime()
        }
        observeEventSticky<Int>(EventBus.AUDIO_PROGRESS) {
            if (!adjustProgress) binding.playerProgress.progress = it
            binding.tvDurTime.text = it.toDurationTime()
        }
        observeEventSticky<Int>(EventBus.AUDIO_BUFFER_PROGRESS) {
            binding.playerProgress.secondaryProgress = it
        }
        observeEventSticky<Float>(EventBus.AUDIO_SPEED) {
            val badge = binding.tvSpeedBadge
            if (it == 1f) {
                badge?.gone()
            } else {
                badge?.text = String.format(Locale.ROOT, "%.1fX", it)
                badge?.visible()
            }
        }
        observeEventSticky<Int>(EventBus.AUDIO_DS) {
            val badge = binding.tvTimerBadge
            if (it > 0) {
                badge?.text = "${it}m"
                badge?.visible()
            } else {
                badge?.gone()
            }
        }
    }

    override fun upLoading(loading: Boolean) {
        runOnUiThread {
            binding.progressLoading.visible(loading)
        }
    }
}
