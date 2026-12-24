package io.legado.app.ui.book.audio

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import android.widget.SeekBar
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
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
import io.legado.app.utils.setTintMutate
import io.legado.app.utils.gone
import io.legado.app.utils.invisible
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.sendToClip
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
    /** 封面高宽比（高/宽）；0 表示当前新封面还没测到，不先用 4:3 占位避免跳一下 */
    private var coverRatio = 0f
    private var rawTitleText: String = ""
    private var rawSubTitleText: String = ""
    private var lastTitleWrapWidth = -1
    private var lastSubTitleWrapWidth = -1
    private var playMode = AudioPlay.PlayMode.LIST_END_STOP
    private var lyricOn = false
    private var oldLyric: String? = null
    private var menuCustomBtn: MenuItem? = null
    private var optionsMenu: Menu? = null
    private var playModeBubble: PopupWindow? = null
    private var moreMenu: AudioMoreMenuDialog? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var bubbleDismissTask: Runnable? = null
    private var lastDurTimeProgress = Int.MIN_VALUE
    private var lastSecondaryProgress = -1
    private var lastLoadingShown: Boolean? = null

    /** 遮罩实际颜色（封面主色 @56%，取不到时黑 @56%） */
    private var playerMaskColor = 0x8F000000.toInt()
    /** 压在遮罩上的前景色（书名/图标等），按遮罩明暗自动取白或深色 */
    private var playerFgColor = 0xFFFFFFFF.toInt()
    private var playerFgSecondColor = 0xB3FFFFFF.toInt()
    /** 目录数据（左滑面板用），只有竖屏新布局才有 */
    private var tocChapters: List<BookChapter> = emptyList()
    private var tocLoadedBookUrl: String? = null
    private val tocAdapter by lazy {
        AudioTocAdapter { index -> onTocItemClick(index) }
    }
    /** 竖横屏共用同一个根容器；横屏没有目录页时滑动逻辑自动失效 */
    private val swipeRoot: AudioSwipeLayout?
        get() = binding.root as? AudioSwipeLayout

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
        // 封面区为弹性边界，布局尺寸变化后按原图比例重新收放并居中
        binding.flCoverBox?.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) {
                applyCoverFrame(coverRatio)
                applyCoverMatrix()
            }
        }
        (binding.ivCover as? View)?.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) {
                applyCoverMatrix()
            }
        }
        binding.tvAudioTitle?.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ ->
            if (r - l != or - ol) applyTitleText()
        }
        binding.tvSubTitle.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ ->
            if (r - l != or - ol) applySubTitleText()
        }
        AudioPlay.register(this)
        viewModel.titleData.observe(this) { name ->
            setRawTitleText(name.orEmpty())
            val lyric = AudioPlay.durChapter?.getVariable("lyric")?.takeIf { it.isNotBlank() }
            upLyric(lyric ?: AudioPlay.durLyric)
            binding.root.post { if (coverRatio > 0f) applyCoverFrame(coverRatio) }
        }
        viewModel.coverData.observe(this) {
            upCover(it)
        }
        viewModel.customBtnListData.observe(this) { menuCustomBtn?.isVisible = it }
        viewModel.initData(intent) {
            initListener()
        }
        setupSwipePanel()
        initView()
        applyPlayerPalette(null, animate = false)
        binding.root.post {
            if (coverRatio > 0f) applyCoverFrame(coverRatio)
            applyCoverMatrix()
            applyTitleText()
            applySubTitleText()
        }
    }

    /** 竖屏书名 15sp、最多两行居中，不跑马灯；横屏旧布局不变 */
    private fun setupTitleBar() {
        // 三点更多菜单由 showMoreMenu() 用独立深棕面板弹出
        setSupportActionBar(binding.titleBar.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.titleBar.refreshTopBarContentColor()
        binding.tvAudioTitle?.apply {
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            ellipsize = TextUtils.TruncateAt.END
            isSelected = false
        }
    }

    private fun isPortrait(): Boolean =
        resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    private fun setRawTitleText(value: String) {
        rawTitleText = value
        val titleView = binding.tvAudioTitle
        if (titleView == null) {
            binding.titleBar.title = value
            return
        }
        lastTitleWrapWidth = -1
        applyTitleText()
    }

    private fun applyTitleText() {
        val titleView = binding.tvAudioTitle ?: return
        if (!isPortrait()) {
            titleView.text = rawTitleText
            return
        }
        val maxWidth = titleView.width - titleView.paddingLeft - titleView.paddingRight
        if (maxWidth <= 0) {
            titleView.text = rawTitleText
            return
        }
        if (maxWidth == lastTitleWrapWidth) return
        lastTitleWrapWidth = maxWidth
        titleView.text = AudioPlayTextBalancer.balanceTwoLines(
            rawTitleText,
            titleView.paint,
            maxWidth.toFloat(),
        )
    }

    private fun setRawSubTitleText(value: String) {
        rawSubTitleText = value
        lastSubTitleWrapWidth = -1
        applySubTitleText()
    }

    private fun applySubTitleText() {
        val titleView = binding.tvSubTitle
        if (!isPortrait()) {
            titleView.text = rawSubTitleText
            return
        }
        val maxWidth = titleView.width - titleView.paddingLeft - titleView.paddingRight
        if (maxWidth <= 0) {
            titleView.text = rawSubTitleText
            return
        }
        if (maxWidth == lastSubTitleWrapWidth) return
        lastSubTitleWrapWidth = maxWidth
        titleView.text = AudioPlayTextBalancer.balanceTwoLines(
            rawSubTitleText,
            titleView.paint,
            maxWidth.toFloat(),
        )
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
        // 顶栏压在封面+遮罩上，图标颜色跟书名一起按遮罩明暗自动反色
        val color = playerFgColor
        menu.findItem(R.id.menu_play_mode)?.let {
            it.setIcon(playMode.iconRes)
            it.icon?.setTintMutate(color)
        }
        listOf(
            R.id.menu_custom_btn,
            R.id.menu_timer,
            R.id.menu_play_mode,
            R.id.menu_speed,
            R.id.menu_more
        ).forEach { id ->
            menu.findItem(id)?.icon?.setTintMutate(color)
        }
        return super.onMenuOpened(featureId, menu)
    }

    private fun shouldShowLoginMenu(): Boolean =
        AudioPlay.bookSource?.let { !it.loginUrl.isNullOrBlank() || it.isLoginUiV2() } ?: false

    /**
     * 播放页「更多」菜单：固定深棕圆角面板 + 原生 TextView / AppCompatCheckBox，
     * 菜单项顺序由 audio_play_more.xml 固定；底板画在内容布局上，避免系统弹窗窗口底色覆盖。
     */
    private fun showMoreMenu() {
        val toolbar = binding.titleBar.toolbar
        val anchor = toolbar.findViewById<View>(R.id.menu_more) ?: return
        dismissMoreMenu(immediate = true)
        val items = mutableListOf<AudioMoreMenuDialog.Item>()
        // 顶栏收敛后，换源/下载改为这里的文字项（换源第一、下载第二）
        if (AudioPlay.book != null) {
            items.add(AudioMoreMenuDialog.Item(R.id.menu_change_source, getString(R.string.change_origin)))
        }
        items.add(AudioMoreMenuDialog.Item(R.id.menu_audio_cache, getString(R.string.action_download)))
        if (shouldShowLoginMenu()) {
            items.add(AudioMoreMenuDialog.Item(R.id.menu_login, getString(R.string.login)))
        }
        items.add(AudioMoreMenuDialog.Item(R.id.menu_log, getString(R.string.log)))
        items.add(AudioMoreMenuDialog.Item(R.id.menu_edit_source, getString(R.string.edit_book_source)))
        items.add(AudioMoreMenuDialog.Item(R.id.menu_skip_credits, getString(R.string.skip_book_credits)))
        items.add(AudioMoreMenuDialog.Item(R.id.menu_copy_audio_url, getString(R.string.copy_play_url)))
        items.add(
            AudioMoreMenuDialog.Item(
                R.id.menu_audio_play_cache,
                getString(R.string.audio_play_cache),
                checkable = true,
                checked = AppConfig.audioPlayCacheEnabled,
            )
        )
        items.add(
            AudioMoreMenuDialog.Item(
                R.id.menu_wake_lock,
                getString(R.string.audio_play_wake_lock),
                checkable = true,
                checked = AppConfig.audioPlayUseWakeLock,
            )
        )
        val menu = AudioMoreMenuDialog(this, anchor, items) { itemId ->
            handleMenuAction(itemId)
        }
        moreMenu = menu
        menu.show()
    }

    private fun dismissMoreMenu(immediate: Boolean = false) {
        runCatching {
            if (immediate) moreMenu?.dismissImmediately() else moreMenu?.dismiss()
        }
        moreMenu = null
    }

    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        if (handleMenuAction(item.itemId)) return true
        return super.onCompatOptionsItemSelected(item)
    }

    /** 顶栏动作与「更多」菜单共用的动作分发；返回 true 表示已处理 */
    private fun handleMenuAction(itemId: Int): Boolean {
        when (itemId) {
            R.id.menu_more -> showMoreMenu()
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
            else -> return false
        }
        return true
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
                updateDurTimeText(progress)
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

    /**
     * 竖屏新布局：目录就在播放页左边一页，点一下滑出来；横屏旧布局仍走单独的目录页面。
     */
    private fun openToc() {
        val book = AudioPlay.book ?: return
        val swipe = swipeRoot
        if (swipe != null && binding.pageToc != null) {
            loadToc(book)
            swipe.openPanel()
        } else {
            tocActivityResult.launch(book.bookUrl)
        }
    }

    /** 左滑面板：初始化拖拽容器、目录列表与进度条免翻页 */
    private fun setupSwipePanel() {
        val swipe = swipeRoot ?: return
        swipe.onPanelStateChanged = { open ->
            if (open) {
                swipeRoot?.requestFocus()
            } else {
                dismissMoreMenu()
            }
        }
        binding.rvAudioToc?.apply {
            layoutManager = LinearLayoutManager(this@AudioPlayActivity)
            adapter = tocAdapter
            itemAnimator = null
        }
        // 拖进度条时禁止翻页（滑动条自己在拖）
        binding.llPlayerProgress?.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                    view.parent?.requestDisallowInterceptTouchEvent(true)

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
    }

    private fun loadToc(book: Book) {
        if (tocLoadedBookUrl == book.bookUrl && tocChapters.isNotEmpty()) {
            tocAdapter.submit(tocChapters, AudioPlay.durChapterIndex)
            scrollTocToCurrent()
            return
        }
        lifecycleScope.launch {
            val list = withContext(IO) {
                runCatching { appDb.bookChapterDao.getChapterList(book.bookUrl) }.getOrDefault(emptyList())
            }
            tocChapters = list
            tocLoadedBookUrl = book.bookUrl
            tocAdapter.submit(list, AudioPlay.durChapterIndex)
            scrollTocToCurrent()
        }
    }

    private fun scrollTocToCurrent() {
        val index = AudioPlay.durChapterIndex
        if (index < 0 || index >= tocChapters.size) return
        binding.rvAudioToc?.post {
            (binding.rvAudioToc?.layoutManager as? LinearLayoutManager)
                ?.scrollToPositionWithOffset(index, binding.rvAudioToc?.height?.div(3) ?: 0)
        }
    }

    private fun onTocItemClick(index: Int) {
        if (index != AudioPlay.durChapterIndex) {
            AudioPlay.skipTo(index)
        }
        tocAdapter.updateCurrent(index)
        swipeRoot?.closePanel()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val swipe = swipeRoot
        if (swipe != null && swipe.isPanelOpen) {
            swipe.closePanel()
            return
        }
        super.onBackPressed()
    }


    // ---------- 背景遮罩与前景自动反色（§150）----------

    /** 封面主色偏艳会把整页压成一块色板，取色后收敛彩度与明度 */
    private fun clampSeedForPlayer(seed: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(seed, hsv)
        hsv[1] = hsv[1].coerceIn(0.08f, 0.42f)
        hsv[2] = hsv[2].coerceIn(0.32f, 0.72f)
        return Color.HSVToColor(hsv)
    }

    /** 取图片主色：缩小到 24x24 逐像素平均，透明像素跳过；不改原图的 bounds */
    private fun seedColorOf(drawable: Drawable?): Int? {
        if (drawable == null) return null
        return runCatching {
            val size = 24
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val oldBounds = drawable.copyBounds()
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(bmp))
            drawable.bounds = oldBounds
            var r = 0
            var g = 0
            var b = 0
            var count = 0
            for (x in 0 until size) {
                for (y in 0 until size) {
                    val c = bmp.getPixel(x, y)
                    if (Color.alpha(c) < 16) continue
                    r += Color.red(c)
                    g += Color.green(c)
                    b += Color.blue(c)
                    count++
                }
            }
            bmp.recycle()
            if (count == 0) null else Color.rgb(r / count, g / count, b / count)
        }.getOrNull()
    }

    /**
     * 遮罩 = 封面主色 @56%（取不到色时黑 @56%）；
     * 书名、章节名、时间、进度条、播放键、顶栏图标统一按遮罩明暗自动反色（浅遮罩走深字，深遮罩走白字）。
     */
    private fun applyPlayerPalette(seed: Int?, animate: Boolean = true) {
        if (!isPortrait()) return
        val base = seed?.let { clampSeedForPlayer(it) } ?: Color.BLACK
        val mask = ColorUtils.setAlphaComponent(base, (0.56f * 255).toInt())
        playerMaskColor = mask
        val luminance = ColorUtils.calculateLuminance(base)
        // 0.42~0.58 之间线性过渡，避免临界色突然跳成另一套文字色
        val t = ((luminance - 0.42f) / 0.16f).coerceIn(0f, 1f)
        val fg = ColorUtils.blendARGB(0xFFFFFFFF.toInt(), 0xFF141414.toInt(), t)
        val fgSecond = ColorUtils.setAlphaComponent(fg, 0xBF)
        playerFgColor = fg
        playerFgSecondColor = fgSecond
        binding.vwBg?.apply {
            setBackgroundColor(mask)
            if (animate) {
                alpha = 0.72f
                animate().alpha(1f).setDuration(160).start()
            } else {
                alpha = 1f
            }
        }
        binding.tvAudioTitle?.setTextColor(fg)
        binding.tvSubTitle.setTextColor(fgSecond)
        binding.tvDurTime.setTextColor(fgSecond)
        binding.tvAllTime.setTextColor(fgSecond)
        listOf<View?>(
            binding.ivSkipPrevious,
            binding.ivSkipBack,
            binding.ivSkipFwd,
            binding.ivSkipNext,
            binding.fabPlayStop,
        ).forEach { view -> (view as? ImageView)?.imageTintList = ColorStateList.valueOf(fg) }
        binding.progressLoading?.indeterminateTintList = ColorStateList.valueOf(fg)
        binding.titleBar.setColorFilter(fg)
        binding.titleBar.setTitleTextColor(fg)
        binding.playerProgress.apply {
            progressTintList = ColorStateList.valueOf(fg)
            thumbTintList = ColorStateList.valueOf(fg)
            progressBackgroundTintList = ColorStateList.valueOf(
                ColorUtils.setAlphaComponent(fg, 0x3D)
            )
        }
        optionsMenu?.let { menu ->
            listOf(
                R.id.menu_custom_btn,
                R.id.menu_timer,
                R.id.menu_play_mode,
                R.id.menu_speed,
                R.id.menu_more
            ).forEach { id -> menu.findItem(id)?.icon?.setTintMutate(fg) }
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
        val coverView = binding.ivCover as ImageView
        if (!isPortrait()) {
            // 横屏旧布局保持原样：圆形封面 centerCrop，不走边界/矩阵/淡入
            BookCover.load(this, path, sourceOrigin = sourceOrigin, centerCrop = false) {
                BookCover.loadBlur(this, path, sourceOrigin = sourceOrigin)
                    .into(binding.ivBg)
            }.into(coverView)
            return
        }
        val cachedRatio = AudioCoverAspect.get(path)
        // 先用已知比例/默认 2:3 撑开封面框：wrap 若保持 0x0，Glide 的 ViewTarget 会一直等
        // 控件完成布局，请求不结束、onResourceReady 永远不回调，封面和模糊背景就都出不来
        coverRatio = cachedRatio ?: DEFAULT_COVER_RATIO
        applyCoverFrame(coverRatio)
        binding.root.post {
            if (lastCoverPath == path) applyCoverFrame(coverRatio)
        }
        coverView.animate().cancel()
        // 封面始终可见：Glide 自带默认占位/失败图，绝不再把 alpha 置 0 等布局回调，
        // 否则回调链路一断封面就彻底消失
        coverView.alpha = 1f
        val request = BookCover.load(this, path, sourceOrigin = sourceOrigin, centerCrop = false) {
            BookCover.loadBlur(this, path, sourceOrigin = sourceOrigin)
                .into(binding.ivBg)
        }
        // 必须用 addListener 追加：listener() 会清掉 BookCover.load 内部注册的 onLoadFinish，
        // 导致上面的模糊背景回调永远不执行、页面只剩灰底
        request.addListener(object : RequestListener<Drawable> {
            override fun onLoadFailed(
                e: GlideException?,
                model: Any?,
                target: Target<Drawable>,
                isFirstResource: Boolean,
            ): Boolean {
                applyPlayerPalette(null)
                if (lastCoverPath == path) {
                    val fallback = cachedRatio ?: DEFAULT_COVER_RATIO
                    coverRatio = fallback
                    binding.root.post {
                        if (lastCoverPath == path) {
                            showCoverAtFrame(fallback)
                        }
                    }
                }
                return false
            }

            override fun onResourceReady(
                resource: Drawable,
                model: Any,
                target: Target<Drawable>?,
                dataSource: DataSource,
                isFirstResource: Boolean,
            ): Boolean {
                applyPlayerPalette(seedColorOf(resource))
                if (lastCoverPath == path) {
                    val ratio = cachedRatio
                        ?: runCatching {
                            resource.intrinsicHeight.toFloat() / resource.intrinsicWidth
                        }.getOrNull()?.takeIf { it > 0f && it.isFinite() }
                        ?: DEFAULT_COVER_RATIO
                    coverRatio = ratio
                    AudioCoverAspect.put(path, ratio)
                    binding.root.post {
                        if (lastCoverPath != path) return@post
                        showCoverAtFrame(ratio)
                    }
                }
                return false
            }
        }).into(coverView)
    }

    private fun showCoverAtFrame(ratio: Float) {
        applyCoverFrame(ratio)
        // 新比例立刻尝试摆矩阵；再 post 一次兜底，确保 wrap/ivCover 完成新尺寸布局后矩阵已更新
        applyCoverMatrix()
        binding.ivCover.post { applyCoverMatrix() }
    }

    /**
     * 竖屏封面边界（左右 16dp、上下各距书名/章节名 18dp）内按真实高宽比居中：
     * - 比例不超过 2:3（高/宽 1.5）的封面完整显示、不裁切；
     * - 超过 2:3 的超长竖图只铺满 2:3 框，由 [applyCoverMatrix] 保留上半、裁掉底部。
     */
    private fun applyCoverFrame(ratio: Float): Boolean {
        if (ratio <= 0f) return false
        val box = binding.flCoverBox ?: return false
        val wrap = binding.clCoverWrap ?: return false
        val boundW = box.width
        val boundH = box.height
        if (boundW <= 0 || boundH <= 0) return false
        val wrapLp = wrap.layoutParams as? FrameLayout.LayoutParams ?: return false
        val frameRatio = ratio.coerceAtMost(MAX_COVER_RATIO)
        val byWidth = boundW * frameRatio
        val coverW: Int
        val coverH: Int
        if (byWidth <= boundH) {
            coverW = boundW
            coverH = byWidth.toInt()
        } else {
            coverH = boundH
            coverW = (boundH / frameRatio).toInt()
        }
        if (coverW <= 0 || coverH <= 0) return false
        val changed = wrapLp.width != coverW || wrapLp.height != coverH
        if (changed) {
            wrapLp.width = coverW
            wrapLp.height = coverH
            wrapLp.gravity = Gravity.CENTER
            wrap.layoutParams = wrapLp
            updateBadgeMargins(coverW, coverH)
        }
        return changed
    }

    /** 超长竖图大于 2:3：按 2:3 框铺满，缩放后 dy=0 保留上半，水平居中裁底部 */
    private fun applyCoverMatrix() {
        if (!isPortrait()) return
        val coverView = binding.ivCover as? ImageView ?: return
        val drawable = coverView.drawable ?: return
        val viewW = coverView.width.toFloat()
        val viewH = coverView.height.toFloat()
        val bmpW = drawable.intrinsicWidth.toFloat()
        val bmpH = drawable.intrinsicHeight.toFloat()
        if (viewW <= 0f || viewH <= 0f || bmpW <= 0f || bmpH <= 0f) return
        if (coverRatio > MAX_COVER_RATIO + 0.001f) {
            coverView.scaleType = ImageView.ScaleType.MATRIX
            val scale = maxOf(viewW / bmpW, viewH / bmpH)
            val dx = (viewW - bmpW * scale) / 2f
            val matrix = Matrix()
            matrix.setScale(scale, scale)
            matrix.postTranslate(dx, 0f)
            coverView.imageMatrix = matrix
        } else {
            if (coverView.scaleType != ImageView.ScaleType.FIT_CENTER) {
                coverView.scaleType = ImageView.ScaleType.FIT_CENTER
            }
            coverView.imageMatrix = Matrix()
        }
    }

    /** 倍速/定时胶囊随封面短边自适应边距：常规 10dp，短边约 4%，下限 6dp（横版/小屏收紧） */
    private fun updateBadgeMargins(coverW: Int, coverH: Int) {
        val shortEdge = minOf(coverW, coverH).toFloat()
        val inset = maxOf(6f.dpToPx(), minOf(10f.dpToPx(), shortEdge * 0.04f)).toInt()
        binding.tvSpeedBadge?.let { view ->
            val lp = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return@let
            if (lp.marginStart != inset || lp.topMargin != inset) {
                lp.marginStart = inset
                lp.leftMargin = inset
                lp.topMargin = inset
                view.layoutParams = lp
            }
        }
        binding.tvTimerBadge?.let { view ->
            val lp = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return@let
            if (lp.marginEnd != inset || lp.topMargin != inset) {
                lp.marginEnd = inset
                lp.rightMargin = inset
                lp.topMargin = inset
                view.layoutParams = lp
            }
        }
    }

    companion object {
        /** 详情/兜底时没有真实比例才用 2:3（高/宽 1.5） */
        private const val DEFAULT_COVER_RATIO = 3f / 2f
        /** 竖屏封面比例上限：高/宽 ≤ 2:3（1.5），超过的只保留上半裁底部 */
        private const val MAX_COVER_RATIO = 3f / 2f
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
        // 先摘掉可能持有弹窗/Activity 引用的延时任务，再分别收尾，避免前一项异常导致后面的泄漏
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { dismissPlayModeBubble() }
        runCatching { dismissMoreMenu(immediate = true) }
        runCatching { audioTimerDialog.dismiss() }
        runCatching { speedControlDialog.dismiss() }
        if (AudioPlay.status != Status.PLAY) {
            AudioPlay.stop()
        }
        AudioPlay.unregister(this)
    }

    private fun updateDurTimeText(progress: Int) {
        if (progress == lastDurTimeProgress) return
        lastDurTimeProgress = progress
        binding.tvDurTime.text = progress.toDurationTime()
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
            val portrait = isPortrait()
            if (it == Status.PLAY) {
                binding.fabPlayStop.setImageResource(
                    if (portrait) R.drawable.ic_pause_round else R.drawable.ic_pause_36dp
                )
            } else {
                binding.fabPlayStop.setImageResource(
                    if (portrait) R.drawable.ic_play_round else R.drawable.ic_play_36dp
                )
            }
        }
        observeEventSticky<String>(EventBus.AUDIO_SUB_TITLE) {
            setRawSubTitleText(it)
            // 首/末集仍保持可点：点击由 AudioPlay 判边界并 Toast 提示，不能先置灰导致点不到
            binding.ivSkipPrevious.isEnabled = true
            binding.ivSkipNext.isEnabled = true
        }
        observeEventSticky<Int>(EventBus.AUDIO_SIZE) {
            if (binding.playerProgress.max != it) binding.playerProgress.max = it
            binding.tvAllTime.text = it.toDurationTime()
        }
        observeEventSticky<Int>(EventBus.AUDIO_PROGRESS) {
            // 服务每 0.5s 派发一次：同一秒内不重复格式化/刷新文本，进度值未变也不重复 setProgress
            if (!adjustProgress && binding.playerProgress.progress != it) {
                binding.playerProgress.progress = it
            }
            updateDurTimeText(it)
        }
        observeEventSticky<Int>(EventBus.AUDIO_BUFFER_PROGRESS) {
            if (lastSecondaryProgress != it) {
                lastSecondaryProgress = it
                binding.playerProgress.secondaryProgress = it
            }
        }
        observeEventSticky<Float>(EventBus.AUDIO_SPEED) {
            val badge = binding.tvSpeedBadge
            if (it == 1f) {
                badge?.gone()
            } else {
                badge?.text = AudioSpeedView.formatSpeedBadge(it)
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
            if (lastLoadingShown == loading) return@runOnUiThread
            lastLoadingShown = loading
            binding.progressLoading.visible(loading)
        }
    }
}
