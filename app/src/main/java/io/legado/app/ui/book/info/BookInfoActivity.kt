package io.legado.app.ui.book.info

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.Spannable
import android.text.style.ForegroundColorSpan
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import io.legado.app.ui.widget.text.ScrollTextView
import android.view.textclassifier.TextClassifier
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.Theme
import io.legado.app.data.appDb
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.repository.ReadRecordRepository
import io.legado.app.databinding.ActivityBookInfoBinding
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.AppWebDav
import io.legado.app.help.GlideImageGetter
import io.legado.app.help.TextViewTagHandler
import io.legado.app.help.WebCacheManager
import io.legado.app.help.book.ShelfCoverStore
import io.legado.app.help.book.addType
import io.legado.app.help.book.getRemoteUrl
import io.legado.app.lib.theme.EInkRender
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isLocalTxt
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.isWebFile
import io.legado.app.help.book.removeType
import io.legado.app.help.book.BookTagHelper
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.Scope
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebJsExtensions.Companion.buildUseWebInjection
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebJsExtensions.Companion.nameSource
import io.legado.app.help.webView.WebJsExtensions.Companion.wrapUseWebHtml
import io.legado.app.help.webView.WebViewPool
import io.legado.app.help.webView.WebViewPool.installInlineContentRefitOnTouch
import io.legado.app.help.webView.WebViewPool.prepareForInlineContent
import io.legado.app.help.webView.WebViewPool.scheduleInlineContentFit
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.model.BookCover
import io.legado.app.model.remote.RemoteBookWebDav
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.audio.AudioPlayActivity
import io.legado.app.ui.book.changecover.ChangeCoverDialog
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.group.GroupSelectDialog
import io.legado.app.ui.book.info.edit.BookInfoEditActivity
import io.legado.app.ui.book.manga.ReadMangaActivity
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.ReadBookActivity.Companion.RESULT_DELETED
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.search.SearchAdapter
import io.legado.app.domain.model.BookShelfState
import io.legado.app.model.SourceCallBack
import io.legado.app.model.login.isLoginUiV2
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.readRecord.BookReadRecordActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.dialog.VariableDialog
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.applyNavigationBarPadding
import io.legado.app.utils.dpToPx
import io.legado.app.utils.gone
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.longToastOnUi
import io.legado.app.utils.observeEvent
import io.legado.app.utils.openFileUri
import io.legado.app.utils.openUrl
import io.legado.app.utils.postEvent
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setHtml
import io.legado.app.utils.setMarkdown
import io.legado.app.utils.setEdgeEffectColor
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import splitties.systemservices.clipboardManager
import io.legado.app.utils.visible
import io.legado.app.help.InnerBrowserLinkResolver
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import kotlinx.coroutines.Dispatchers.IO
import java.lang.ref.WeakReference
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.BookBottomSheet
import io.legado.app.ui.widget.refreshTopBarContentColor

class BookInfoActivity :
    VMBaseActivity<ActivityBookInfoBinding, BookInfoViewModel>(toolBarTheme = Theme.Dark, showOpenMenuIcon = false),
    GroupSelectDialog.CallBack,
    ChangeBookSourceDialog.CallBack,
    ChangeCoverDialog.CallBack,
    VariableDialog.Callback,
    BookTagSelectDialog.Callback,
    SearchAdapter.CallBack {

    companion object {
        /** 取不到封面亮度时的兜底值：按深底处理（白色前景），深色/浅色封面都不至于全看不清 */
        private const val BACKDROP_LUMINANCE_UNKNOWN = 0.2f

        /**
         * 详情页堆叠深度上限：内部跳转（作者其他作品、底部弹窗查看详情）超过该层数时，
         * 淘汰最底层（最旧）实例再入栈，形成滑动窗口，避免深度浏览时任务栈无限增长
         */
        private const val MAX_STACK_DEPTH = 3

        /** 存活实例注册表（弱引用，按创建顺序排列），用于统计当前堆叠深度 */
        private val liveInstances = ArrayList<WeakReference<BookInfoActivity>>()

        private fun register(instance: BookInfoActivity) {
            liveInstances.removeAll { it.get() == null || it.get() === instance }
            liveInstances.add(WeakReference(instance))
        }

        private fun unregister(instance: BookInfoActivity) {
            liveInstances.removeAll { it.get() == null || it.get() === instance }
        }

        /** 当前有效实例（排除已销毁、正在退出、正在重建的），同时顺带清理失效引用 */
        private fun aliveInstances(): List<BookInfoActivity> {
            liveInstances.removeAll { it.get() == null || it.get()!!.isDestroyed }
            return liveInstances.mapNotNull { ref ->
                ref.get()?.takeUnless { it.isFinishing || it.isChangingConfigurations }
            }
        }

        /**
         * 详情页内部跳转到另一本书的详情页。
         * 堆叠深度达到 [MAX_STACK_DEPTH] 时先 finish 最底层（最旧）实例再入栈新实例，
         * 栈内最多保留最近浏览的 [MAX_STACK_DEPTH] 本书。
         */
        fun jumpToBookInfo(context: Context, configIntent: Intent.() -> Unit) {
            val instances = aliveInstances()
            if (instances.size >= MAX_STACK_DEPTH) {
                instances.firstOrNull()?.finish()
            }
            context.startActivity<BookInfoActivity>(configIntent)
        }
    }

    private val tocActivityResult = registerForActivityResult(TocActivityResult()) {
        it?.let {
            viewModel.getBook(false)?.let { book ->
                lifecycleScope.launch {
                    withContext(IO) {
                        val durChapterIndex = it[0] as Int
                        val durChapterPos = it[1] as Int
                        val durVolumeIndex = it[3] as Int
                        val chapterInVolumeIndex = it[4] as Int
                        book.durChapterIndex = durChapterIndex
                        book.durChapterPos = durChapterPos
                        chapterChanged = it[2] as Boolean
                        book.durVolumeIndex = durVolumeIndex
                        book.chapterInVolumeIndex = chapterInVolumeIndex
                        appDb.bookDao.update(book)
                    }
                    startReadActivity(book)
                }
            }
        } ?: let {
            if (!viewModel.inBookshelf) {
                viewModel.delBook(clearSearchBooks = false) // 进目录会保存book，此时退出目录触发的book删除，保留搜索记录以便再次进入
            }
        }
    }
    private val localBookTreeSelect = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { treeUri ->
            AppConfig.defaultBookTreeUri = treeUri.toString()
        }
    }
    private val readBookResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.upBook(intent)
        when (it.resultCode) {
            RESULT_OK -> {
                viewModel.inBookshelf = true
                upTvBookshelf()
            }

            RESULT_DELETED -> {
                setResult(RESULT_OK)
                finish()
            }
        }
    }
    private val infoEditResult = registerForActivityResult(
        StartActivityContract(BookInfoEditActivity::class.java),
    ) {
        if (it.resultCode == RESULT_OK) {
            viewModel.upEditBook()
        }
    }
    private val editSourceResult = registerForActivityResult(
        StartActivityContract(BookSourceEditActivity::class.java),
    ) {
        if (it.resultCode == RESULT_CANCELED) {
            return@registerForActivityResult
        }
        book?.let { book ->
            // 书源 URL 可能已变更（含迁移关联书籍），重新从数据库加载书籍以获取最新 origin，
            // 否则用内存缓存的旧 origin 查源会查不到（旧 URL 的源已被删除），导致详情页显示“没有源”
            val freshBook = appDb.bookDao.getBook(book.bookUrl) ?: book
            viewModel.bookSource =
                appDb.bookSourceDao.getBookSource(freshBook.origin)?.also { source ->
                    viewModel.hasCustomBtn = source.customButton
                }
            viewModel.refreshBook(freshBook)
        }
    }
    private var chapterChanged = false
    private val waitDialog by lazy { WaitDialog(this) }
    private var editMenuItem: MenuItem? = null
    private var menuCustomBtn: MenuItem? = null
    private var authorOtherWorksRawBooks = emptyList<SearchBook>()

    /** 书籍底部弹窗状态 */
    private var showBookSheet by mutableStateOf(false)
    private var selectedBook by mutableStateOf<SearchBook?>(null)
    private var selectedBookShelfState by mutableStateOf(BookShelfState.NOT_IN_SHELF)
    private var bookSheetComposeView: ComposeView? = null
    private val book get() = viewModel.getBook(false)
    private var readRecordJob: Job? = null

    override val binding by viewBinding(ActivityBookInfoBinding::inflate)
    override val viewModel by viewModels<BookInfoViewModel>()
    private var initIntroView = false
    private val introTextView by lazy {
        initIntroView = true
        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.view_book_intro, binding.tvIntroContainer, false) as ScrollTextView
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            view.revealOnFocusHint = false
        }
        view
    }

    private var pooledWebView: PooledWebView? = null

    private val imgAvailableWidth by lazy {
        val textView = introTextView
        textView.width - textView.paddingLeft - textView.paddingRight - 8.dpToPx() // 8是为了文字对齐额外的右边距
    }
    private var initGetter = false
    private val glideImageGetter by lazy {
        initGetter = true
        GlideImageGetter(
            this,
            introTextView,
            lifecycle,
            imgAvailableWidth,
            viewModel.bookSource?.bookSourceUrl,
        )
    }

    private val textViewTagHandler by lazy {
        TextViewTagHandler(object : TextViewTagHandler.OnButtonClickListener {
            override fun onButtonClick(name: String, click: String) {
                viewModel.onButtonClick(this@BookInfoActivity, "info button $name", click)
            }
        })
    }

    private val authorOtherWorksAdapter by lazy {
        SearchAdapter(this, this)
    }

    /** 正文底色（主题背景混少量封面色膜色），由 [applyBackdropTint] 计算后共用 */
    private var contentBgColor: Int = android.graphics.Color.TRANSPARENT

    /** 封面背景平均亮度（0~1），用于决定顶栏/状态栏图标与文字取深色还是浅色 */
    private var backdropLuminance = 0.2f

    /** 最近一次取到的封面主色；昼夜切换重算底色时沿用，不要退回强调色 */
    private var backdropSeedColor = 0

    /** 正文底色：未算出来前退回主题背景色 */
    private fun contentBackground(): Int =
        if (contentBgColor != android.graphics.Color.TRANSPARENT) contentBgColor else backgroundColor

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // 昼夜切换不重建本页（manifest 里已声明 configChanges=uiMode）：重建会在部分 ROM 上
        // 把详情页弹掉（返回后闪一屏纯背景色，然后跳回书架）。这里改成就地按新主题刷一遍颜色。
        refreshThemeColors()
    }

    /** 主题（昼夜）变化后就地刷新所有主题相关颜色，不重建页面 */
    private fun refreshThemeColors() = binding.run {
        val primary = androidx.core.content.ContextCompat
            .getColor(this@BookInfoActivity, R.color.primaryText)
        val summary = androidx.core.content.ContextCompat
            .getColor(this@BookInfoActivity, R.color.tv_text_summary)
        titleBar.setBackgroundResource(R.color.transparent)
        titleBar.refreshTopBarContentColor()
        // §155：顶栏不要标题（删掉 app:title 后会回落成 Activity label，这里显式清空）
        titleBar.title = ""
        refreshLayout?.setColorSchemeColors(accentColor)
        arcView?.setBgColor(android.graphics.Color.TRANSPARENT)
        applyBackdropTint(backdropSeedColor.takeIf { it != 0 } ?: accentColor)
        llInfo.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        tvName.setTextColor(primary)
        tvAuthor.setTextColor(primary)
        tvOrigin.setTextColor(summary)
        tvWordCount?.setTextColor(summary)
        tvToc.setTextColor(primary)
        tvLasted.setTextColor(summary)
        tvTag?.setTextColor(summary)
        tvReadRecord?.setTextColor(summary)
        // 竖屏四张卡是 TextView，横屏同名控件是 AccentBgTextView（ViewBinding 合并后类型退化为 View），
        // 所以这里逐个判断类型，只给竖屏的卡改底色与文字色
        binding.tvGroup?.setTextColor(summary)
        actionCardViews().forEach { card ->
            val tv = card as? TextView ?: return@forEach
            tv.setTextColor(primary)
        }
        applyActionCardStyle()
        setUpActionCardIcons()
        if (resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_PORTRAIT
        ) {
            ivCoverC.setCardBackgroundColor(android.graphics.Color.TRANSPARENT)
        } else {
            ivCoverC.setCardBackgroundColor(backgroundColor)
        }
        flAction.setBackgroundColor(bottomBackground)
        tvShelf.setTextColor(getPrimaryTextColor(ColorUtils.isColorLight(bottomBackground)))
        llAuthorOtherWorks?.setBackgroundColor(contentBackground())
        vSpacerBottom?.setBackgroundColor(contentBackground())
        normalizeIntroForegroundSpans(introTextView)
        applyTopBarContrast()
    }

    @SuppressLint("PrivateResource")
    override fun onActivityCreated(savedInstanceState: Bundle?) {
        register(this)
        binding.titleBar.setBackgroundResource(R.color.transparent)
        binding.titleBar.title = ""
        // 顶栏被改成透明（露出封面底图）后必须重算前景色：applyTopBarConfig 是按"不透明底"
        // 算的内容色，不重算会让标题停在旧配色上，与随后重算的图标不同色、也可能与底图撞色
        binding.titleBar.refreshTopBarContentColor()
        binding.refreshLayout?.setColorSchemeColors(accentColor)
        // 详情页背景改成「色膜 + 渐隐」两层（抄阅己），弧线层不再铺实色挡住底图
        binding.arcView?.setBgColor(android.graphics.Color.TRANSPARENT)
        applyBackdropTint(accentColor)
        binding.llInfo.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        binding.llAuthorOtherWorks?.setBackgroundColor(contentBackground())
        binding.vSpacerBottom?.setBackgroundColor(contentBackground())
        val portraitCover = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
        if (portraitCover) {
            // 详情页动态封面：外层固定框透明，内部按真实封面比例收缩，不铺黑底黑框
            binding.flCoverBox?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            binding.ivCoverC.setCardBackgroundColor(android.graphics.Color.TRANSPARENT)
            binding.ivCover.setDynamicCoverMode(true)
        } else {
            binding.ivCoverC.setCardBackgroundColor(backgroundColor)
        }
        if (!AppConfig.bookCoverShadow) {
            binding.ivCoverC.cardElevation = 0f
            binding.ivCoverC.setCardBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        binding.flAction.setBackgroundColor(bottomBackground)
        binding.flAction.applyNavigationBarPadding(withInitialPadding = true)
        binding.tvShelf.setTextColor(getPrimaryTextColor(ColorUtils.isColorLight(bottomBackground)))
        binding.tvToc.text = getString(R.string.reading_chapter_s, getString(R.string.loading))
        initAuthorOtherWorksView()
        viewModel.bookData.observe(this) { showBook(it) }
        viewModel.chapterListData.observe(this) { upLoading(false, it) }
        viewModel.authorOtherWorksData.observe(this) {
            showAuthorOtherWorks(it)
        }
        viewModel.waitDialogData.observe(this) { upWaitDialogStatus(it) }
        setUpActionCardIcons()
        viewModel.initData(intent)
        initViewEvent()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.initData(intent)
    }

    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.book_info, menu)
        editMenuItem = menu.findItem(R.id.menu_edit)
        menuCustomBtn = menu.findItem(R.id.menu_custom_btn).also {
            it.isVisible = viewModel.hasCustomBtn
        }
        return super.onCompatCreateOptionsMenu(menu)
    }

    override fun onMenuOpened(featureId: Int, menu: Menu): Boolean {
        menu.findItem(R.id.menu_can_update)?.isChecked =
            viewModel.bookData.value?.canUpdate ?: true
        menu.findItem(R.id.menu_split_long_chapter)?.isChecked =
            viewModel.bookData.value?.getSplitLongChapter() ?: true
        menu.findItem(R.id.menu_login)?.isVisible =
            viewModel.bookSource?.let { !it.loginUrl.isNullOrBlank() || it.isLoginUiV2() } ?: false
        menu.findItem(R.id.menu_set_source_variable)?.isVisible =
            viewModel.bookSource != null
        menu.findItem(R.id.menu_set_book_variable)?.isVisible =
            viewModel.bookSource != null
        menu.findItem(R.id.menu_can_update)?.isVisible =
            viewModel.bookSource != null
        menu.findItem(R.id.menu_split_long_chapter)?.isVisible =
            viewModel.bookData.value?.isLocalTxt ?: false
        menu.findItem(R.id.menu_upload)?.isVisible =
            viewModel.bookData.value?.isLocal ?: false
        menu.findItem(R.id.menu_delete_alert)?.isChecked =
            LocalConfig.bookInfoDeleteAlert
        menu.findItem(R.id.menu_show_read_record)?.isChecked =
            AppConfig.bookInfoShowReadRecord
        menu.findItem(R.id.menu_show_author_other_works)?.isChecked =
            AppConfig.bookInfoShowAuthorOtherWorks
        menu.findItem(R.id.menu_show_book_tag)?.isChecked =
            AppConfig.bookInfoShowBookTag
        return super.onMenuOpened(featureId, menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_custom_btn -> {
                viewModel.bookSource?.customButton?.let {
                    viewModel.getBook()?.let { book ->
                        SourceCallBack.callBackBtn(
                            this,
                            SourceCallBack.CLICK_CUSTOM_BUTTON,
                            viewModel.bookSource,
                            book,
                            null,
                        )
                    }
                }
            }

            R.id.menu_edit -> {
                viewModel.getBook()?.let {
                    infoEditResult.launch {
                        putExtra("bookUrl", it.bookUrl)
                    }
                }
            }

            R.id.menu_share_it -> {
                viewModel.getBook()?.let {
                    val bookJson = GSON.toJson(it)
                    val shareStr = "${it.bookUrl}#$bookJson"
                    SourceCallBack.callBackBtn(
                        this,
                        SourceCallBack.CLICK_SHARE_BOOK,
                        viewModel.bookSource,
                        it,
                        null,
                        result = shareStr,
                    ) {
                        val intent = Intent(Intent.ACTION_SEND)
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        intent.putExtra(Intent.EXTRA_TEXT, shareStr)
                        intent.type = "text/plain"
                        startActivity(Intent.createChooser(intent, it.name))
                    }
                }
            }

            R.id.menu_refresh -> {
                refreshBook()
            }

            R.id.menu_login -> viewModel.bookSource?.let {
                startActivity<SourceLoginActivity> {
                    putExtra("type", "bookSource")
                    putExtra("key", it.bookSourceUrl)
                    putExtra("bookUrl", book?.bookUrl)
                }
            }

            R.id.menu_top -> viewModel.topBook()
            R.id.menu_set_source_variable -> setSourceVariable()
            R.id.menu_set_book_variable -> setBookVariable()
            R.id.menu_copy_book_url -> viewModel.getBook()?.let {
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_COPY_BOOK_URL,
                    viewModel.bookSource,
                    it,
                    null,
                    result = it.bookUrl,
                ) {
                    sendToClip(it.bookUrl)
                }
            }

            R.id.menu_copy_toc_url -> viewModel.getBook()?.let {
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_COPY_TOC_URL,
                    viewModel.bookSource,
                    it,
                    null,
                    result = it.tocUrl,
                ) {
                    sendToClip(it.tocUrl)
                }
            }

            // 是否禁止更新
            R.id.menu_can_update -> {
                viewModel.getBook()?.let {
                    it.canUpdate = !it.canUpdate
                    if (viewModel.inBookshelf) {
                        if (!it.canUpdate) {
                            it.removeType(BookType.updateError)
                            toastOnUi("已禁止更新，书架刷新时将不再检查此书的新章节")
                        }
                        viewModel.saveBook(it)
                    }
                }
            }

            R.id.menu_clear_cache -> viewModel.getBook()?.let { book ->
                alert(R.string.clear_cache) {
                    setMessage(getString(R.string.sure_clear_cache, book.name))
                    noButton()
                    yesButton {
                        SourceCallBack.callBackBtn(this@BookInfoActivity, SourceCallBack.CLICK_CLEAR_CACHE, viewModel.bookSource, book, null) {
                            viewModel.clearCache(book)
                        }
                    }
                }
            }
            R.id.menu_log -> showDialogFragment<AppLogDialog>()
            R.id.menu_split_long_chapter -> {
                upLoading(true)
                viewModel.getBook()?.let {
                    it.setSplitLongChapter(!item.isChecked)
                    viewModel.loadBookInfo(it, false)
                }
                item.isChecked = !item.isChecked
                if (!item.isChecked) longToastOnUi(R.string.need_more_time_load_content)
            }

            R.id.menu_delete_alert -> LocalConfig.bookInfoDeleteAlert = !item.isChecked
            R.id.menu_show_read_record -> {
                AppConfig.bookInfoShowReadRecord = !item.isChecked
                viewModel.getBook()?.let { upReadRecord(it) }
            }
            R.id.menu_show_author_other_works -> {
                AppConfig.bookInfoShowAuthorOtherWorks = !item.isChecked
                viewModel.getBook()?.let { upAuthorOtherWorksVisibility(it) }
            }
            R.id.menu_show_book_tag -> {
                AppConfig.bookInfoShowBookTag = !item.isChecked
                viewModel.getBook()?.let { upTag(it) }
            }
            R.id.menu_upload -> {
                viewModel.getBook()?.let { book ->
                    book.getRemoteUrl()?.let {
                        alert(R.string.draw, R.string.sure_upload) {
                            okButton {
                                upLoadBook(book)
                            }
                            cancelButton()
                        }
                    } ?: upLoadBook(book)
                }
            }
        }
        return super.onCompatOptionsItemSelected(item)
    }

    override fun observeLiveBus() {
        viewModel.actionLive.observe(this) {
            when (it) {
                "selectBooksDir" -> localBookTreeSelect.launch {
                    title = getString(R.string.select_book_folder)
                }
            }
        }

        observeEvent<Boolean>(EventBus.REFRESH_BOOK_INFO) {
            // 书源js函数触发刷新
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                refreshBook()
            }
        }

        observeEvent<Boolean>(EventBus.REFRESH_BOOK_TOC) {
            // 书源js函数触发刷新
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                refreshToc()
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (initIntroView && ev.action == MotionEvent.ACTION_DOWN) {
            currentFocus?.let {
                if (it === introTextView && introTextView.hasSelection()) {
                    it.clearFocus()
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun refreshBook() {
        upLoading(true)
        viewModel.getBook()?.let {
            viewModel.refreshBook(it)
        }
    }

    private fun refreshToc() {
        upLoading(true)
        viewModel.getBook()?.let {
            viewModel.loadChapter(it, true, isFromBookInfo = true)
        }
    }

    private fun upLoadBook(
        book: Book,
        bookWebDav: RemoteBookWebDav? = AppWebDav.defaultBookWebDav,
    ) {
        lifecycleScope.launch {
            waitDialog.setText("上传中.....")
            waitDialog.show()
            try {
                bookWebDav
                    ?.upload(book)
                    ?: throw NoStackTraceException("未配置webDav")
                // 更新书籍最后更新时间,使之比远程书籍的时间新
                book.lastCheckTime = System.currentTimeMillis()
                viewModel.saveBook(book)
            } catch (e: Exception) {
                toastOnUi(e.localizedMessage)
            } finally {
                waitDialog.dismiss()
            }
        }
    }

    private fun showBook(book: Book) = binding.run {
        AppLog.putReaderDebug(
            "[TOC] showBook回调: name=${book.name}, " +
                "intro.len=${book.intro?.length ?: -1}, intro.prefix='${book.intro?.take(16) ?: "null"}', " +
                "coverUrl='${book.coverUrl?.take(40) ?: "null"}', " +
                "latestChapterTitle='${book.latestChapterTitle}', " +
                "totalChapterNum=${book.totalChapterNum}",
        )
        showCover(book)
        tvName.text = book.name
        applyBookNameSize()
        // 切书时在读章节先退回「加载中…」，不要留着上一本的章节名（§145①）
        tvToc.text = getString(R.string.reading_chapter_s, getString(R.string.loading))
        // 书名下竖排三行：作者 / 来源 / 字数（视频、音频显示集数）
        tvAuthor.text = book.getRealAuthor()
        authorExpanded = false
        applyAuthorExpandState(book)
        tvOrigin.text = buildOriginText(book)
        upWordCount(book)
        tvLasted.text = getString(R.string.lasted_show, book.latestChapterTitle)
        showBookIntro(book)
        upReadRecord(book)
        if (book.isWebFile) {
            llToc.gone()
            tvLasted.text = getString(R.string.lasted_show, "下载中...")
        } else {
            llToc.visible()
        }
        menuCustomBtn?.isVisible = viewModel.hasCustomBtn
        upTvBookshelf()
        upGroup(book.group)
        viewModel.prepareAuthorOtherWorks(book)
        upAuthorOtherWorksVisibility(book)
    }

    /** 视频/音频书的「作者」其实是演员表，过长时单行截断，点行尾三角可展开/收起 */
    private var authorExpanded = false

    /** 三角是否正在显示：只有文字真被截断时才显示，避免「能点却没东西可展开」的假提示 */
    private var authorArrowShown = false

    private fun applyAuthorExpandState(book: Book) {
        val tv = binding.tvAuthor
        val expandable = book.isVideo || book.isAudio
        val expanded = expandable && authorExpanded
        tv.isClickable = true
        tv.maxLines = if (expanded) Int.MAX_VALUE else 1
        tv.ellipsize = if (expanded) null else android.text.TextUtils.TruncateAt.END
        tv.post { updateAuthorArrow(expandable, expanded) }
    }

    /**
     * 作者行末尾的展开/收起三角。
     * 折叠态只有「单行放不下」才画向下三角；展开态画向上三角表示可以收起。
     */
    private fun updateAuthorArrow(expandable: Boolean, expanded: Boolean) {
        val tv = binding.tvAuthor
        val arrow = binding.ivAuthorArrow
        val text = tv.text?.toString().orEmpty()
        if (arrow == null || !expandable || text.isEmpty()) {
            clearAuthorArrow()
            return
        }
        if (!expanded) {
            // 折叠态只有「单行放不下」才画三角。
            // 三角显示时文字列已被挤窄，量宽度要把三角宽度补回来；判定口径统一按「有三角时的可用宽度」。
            val arrowWidth = 26f.dpToPx().toInt()
            val extra = if (arrow.visibility == View.VISIBLE) arrowWidth else 0
            val avail = tv.width + extra - arrowWidth - tv.paddingStart - tv.paddingEnd
            if (avail > 0 && tv.paint.measureText(text) <= avail) {
                clearAuthorArrow()
                return
            }
        }
        arrow.visibility = View.VISIBLE
        arrow.setImageResource(
            if (expanded) R.drawable.ic_arrow_drop_up else R.drawable.ic_arrow_down
        )
        arrow.imageTintList = ColorStateList.valueOf(tv.currentTextColor)
        arrow.contentDescription = getString(if (expanded) R.string.homepage_collapse else R.string.expand)
        authorArrowShown = true
    }

    private fun clearAuthorArrow() {
        binding.ivAuthorArrow?.visibility = View.GONE
        authorArrowShown = false
    }

    /**
     * 书名末尾孤字规避：占两行且最后一行只剩 1 个字时，把字号从 20sp 降到 18sp 重新折行。
     * 只降不升，避免来回抖动。
     */
    private fun applyBookNameSize() {
        val tv = binding.tvName
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20f)
        tv.post {
            val layout = tv.layout ?: return@post
            if (layout.lineCount != 2) return@post
            val lastLineChars = layout.getLineEnd(1) - layout.getLineStart(1)
            if (lastLineChars == 1) {
                tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f)
            }
        }
    }

    /**
     * 来源：本地书显示「本地 EPUB 3.5 M」（格式大写 + 文件体积），在线书源仍显示书源名。
     */
    private fun buildOriginText(book: Book): String {
        if (!book.isLocal) return book.originName
        return listOf("本地", localFileExtension(book), formatFileSize(localFileSize(book)))
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    /** 本地书文件后缀（大写）；取不到时返回「文件」 */
    private fun localFileExtension(book: Book): String {
        val name = runCatching { Uri.parse(book.bookUrl).lastPathSegment }.getOrNull()
            ?: book.bookUrl
        val ext = name.substringAfterLast('.', "").trim()
        return ext.ifBlank { "文件" }.uppercase(java.util.Locale.ROOT)
    }

    /** 本地书文件体积（字节）；取不到返回 0 */
    private fun localFileSize(book: Book): Long {
        return runCatching {
            val url = book.bookUrl
            if (url.startsWith("content://")) {
                androidx.documentfile.provider.DocumentFile
                    .fromSingleUri(this, Uri.parse(url))?.length() ?: 0L
            } else {
                val path = if (url.startsWith("file://")) Uri.parse(url).path ?: url else url
                java.io.File(path).length()
            }
        }.getOrDefault(0L)
    }

    /** 文件体积文案：>=0.1M 显示一位小数的 M，否则显示 K */
    private fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / 1024.0 / 1024.0
        return if (mb >= 0.1) {
            String.format(java.util.Locale.ROOT, "%.1f M", mb)
        } else {
            String.format(java.util.Locale.ROOT, "%.0f K", bytes / 1024.0)
        }
    }

    /** 字数：文字书显示字数；视频/音频不带字数，改显示集数；都为空时整行隐藏 */
    private fun upWordCount(book: Book) {
        val text = when {
            book.isAudio || book.isVideo -> {
                val count = book.totalChapterNum.takeIf { it > 0 }
                    ?: viewModel.chapterListData.value?.size?.takeIf { it > 0 }
                    ?: 0
                if (count > 0) getString(R.string.video_episode_count, count) else ""
            }

            else -> book.wordCount?.trim().orEmpty()
        }
        // 横屏（layout-land）仍用旧版式，这些 id 在那里不存在，取到的是可空引用
        binding.tvWordCount?.apply {
            this.text = text
            visibility = if (text.isBlank()) View.GONE else View.VISIBLE
        }
    }

    private fun upAuthorOtherWorksVisibility(book: Book) {
        if (!AppConfig.bookInfoShowAuthorOtherWorks || book.isLocal || book.getRealAuthor().isBlank()) {
            binding.llAuthorOtherWorks?.gone()
        } else {
            binding.llAuthorOtherWorks?.visible()
        }
    }

    inner class CustomWebViewClient(
        private val source: BaseSource?,
    ) : WebViewClient() {
        private val jsStr = buildUseWebInjection(source)
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?,
        ): Boolean {
            request?.let {
                val uri = it.url
                return when (uri.scheme) {
                    "http", "https" -> false
                    "legado", "yuedu" -> {
                        startActivity<OnLineImportActivity> {
                            data = uri
                        }
                        true
                    }

                    else -> {
                        binding.root.longSnackbar(R.string.jump_to_another_app, R.string.confirm) {
                            openUrl(uri)
                        }
                        true
                    }
                }
            }
            return true
        }
        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            view?.evaluateJavascript(jsStr, null)
        }
        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            view?.let {
                scheduleInlineContentFit(it, afterLayout = {
                    binding.tvIntroContainer.requestLayout()
                })
            }
        }
    }

    /**
     * 简介富文本里的固定字色（源里的 `<font color>`）会被 setHtml/setMarkdown 解析成
     * `ForegroundColorSpan`，直接盖掉主题的次要文字色 —— 夜间深底上就成了深灰字，几乎看不清（§156）。
     *
     * 这里只处理详情页简介：与当前底色亮度差不足 0.35 的前景色 span 换成主题次要文字色，
     * 链接色和其它明显有对比的强调色保持原样。
     */
    private fun normalizeIntroForegroundSpans(tv: TextView) {
        val text = tv.text as? Spannable ?: return
        if (text.isEmpty) return
        val spans = text.getSpans(0, text.length, ForegroundColorSpan::class.java)
        if (spans.isEmpty()) return
        val bgLum = androidx.core.graphics.ColorUtils.calculateLuminance(contentBackground())
        val secondary = androidx.core.content.ContextCompat
            .getColor(this, R.color.secondaryText)
        var changed = false
        spans.forEach { span ->
            val lum = androidx.core.graphics.ColorUtils.calculateLuminance(span.foregroundColor)
            if (Math.abs(lum - bgLum) < 0.35) {
                val start = text.getSpanStart(span)
                val end = text.getSpanEnd(span)
                val flags = text.getSpanFlags(span)
                text.removeSpan(span)
                if (start >= 0 && end > start) {
                    text.setSpan(ForegroundColorSpan(secondary), start, end, flags)
                }
                changed = true
            }
        }
        if (changed) {
            tv.requestLayout()
            tv.invalidate()
        }
    }

    private fun showBookIntro(book: Book) {
        val intro = book.getDisplayIntro()
        if (intro?.startsWith("<useweb>") == true) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 8) {
                introTextView.text = intro
                return
            }
            val rawHtml = intro.substring(8, lastIndex)
            val source = viewModel.bookSource
            // wrapUseWebHtml 会同步拼装 jsLib，URL 未命中缓存时内部 runBlocking 会阻塞主线程
            // 因此先切 IO 拼装，完成后回主线程做 WebView 装配 + loadDataWithBaseURL
            lifecycleScope.launch {
                val html = withContext(IO) { wrapUseWebHtml(rawHtml, source) }
                bindUseWebIntro(html, source)
            }
            return
        }
        if (!initIntroView || pooledWebView != null) {
            destroyWeb()
            binding.tvIntroContainer.removeAllViews()
            binding.tvIntroContainer.addView(introTextView)
        }
        if (intro.isNullOrBlank()) {
            return
        }
        val tvIntro = introTextView
        if (intro.startsWith("<usehtml>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 9) {
                tvIntro.text = intro
                return
            }
            val html = intro.substring(9, lastIndex)
            tvIntro.setHtml(
                html,
                glideImageGetter,
                textViewTagHandler,
                imgOnLongClickListener = {
                    showDialogFragment(PhotoDialog(it, viewModel.bookSource?.bookSourceUrl))
                },
                imgOnClickListener = {
                    viewModel.onButtonClick(this@BookInfoActivity, "info image", it)
                },
            )
            normalizeIntroForegroundSpans(tvIntro)
        } else if (intro.startsWith("<md>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 4) {
                tvIntro.text = intro
                return
            }
            val mark = intro.substring(4, lastIndex)
            lifecycleScope.launch {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    tvIntro.setTextClassifier(TextClassifier.NO_OP)
                }
                val context = this@BookInfoActivity
                val markwon: Markwon
                val markdown = withContext(IO) {
                    markwon = Markwon.builder(context)
                        .usePlugin(object : io.noties.markwon.AbstractMarkwonPlugin() {
                            override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
                                builder.linkResolver(InnerBrowserLinkResolver)
                            }
                        })
                        .usePlugin(
                            GlideImagesPlugin.create(
                                Glide.with(context)
                                    .applyDefaultRequestOptions(
                                        RequestOptions()
                                            .override(imgAvailableWidth)
                                            .encodeQuality(88),
                                    ),
                            ),
                        )
                        .usePlugin(HtmlPlugin.create())
                        .usePlugin(TablePlugin.create(context))
                        .build()
                    markwon.toMarkdown(mark)
                }
                tvIntro.setMarkdown(
                    markwon,
                    markdown,
                    imgOnLongClickListener = { source ->
                        showDialogFragment(PhotoDialog(source, viewModel.bookSource?.bookSourceUrl))
                    },
                )
                normalizeIntroForegroundSpans(tvIntro)
            }
        } else {
            tvIntro.text = intro
        }
    }

    /**
     * 主线程执行 useweb 简介的 WebView 装配与内容加载。
     *
     * 前置假设：html 已经在 IO 线程拼装完成（参考 [showBookIntro] 的 <useweb> 分支），
     * 本方法内不再触碰 SharedJsScope 相关的同步接口，避免主线程重新陷入 runBlocking。
     */
    private fun bindUseWebIntro(html: String, source: BookSource?) {
        val pooledWebView = this.pooledWebView ?: let {
            val pooledWebView = WebViewPool.acquire(this, Scope.INLINE)
            val webView = pooledWebView.realWebView
            webView.onResume()
            prepareForInlineContent(webView)
            installInlineContentRefitOnTouch(webView) {
                binding.tvIntroContainer.requestLayout()
            }
            webView.webViewClient = CustomWebViewClient(source)
            webView.addJavascriptInterface(WebCacheManager, nameCache)
            source?.let {
                webView.addJavascriptInterface(it as BaseSource, nameSource)
                val webJsExtensions = WebJsExtensions(it, this, webView)
                webView.addJavascriptInterface(webJsExtensions, nameJava)
            }
            pooledWebView
        }
        val webView = pooledWebView.realWebView
        prepareForInlineContent(webView)
        installInlineContentRefitOnTouch(webView) {
            binding.tvIntroContainer.requestLayout()
        }
        if (initIntroView || this.pooledWebView == null) {
            initIntroView = false
            this.pooledWebView = pooledWebView
            binding.tvIntroContainer.removeAllViews()
        }
        (webView.parent as? ViewGroup)?.removeView(webView)
        binding.tvIntroContainer.addView(webView)
        val bookUrl = viewModel.getBook()?.bookUrl
            ?.takeIf { it.startsWith("http", true) }
            ?.substringBefore(",")
        webView.loadDataWithBaseURL(bookUrl, html, "text/html", "utf-8", bookUrl)
    }

    // 分类标签（lb_kind）已从详情页版式移除：分类仍保存在 book.kind，
    // 换源、搜索等页面照常可见，详情页不再单独占一行。
    private fun showCover(book: Book) {
        // 墨水屏渲染：整屏封面底图照常加载（此前在墨水屏下直接不加载，详情页看起来是空的），
        // 由 ImageView 的 colorFilter 转灰阶
        binding.bgBook.colorFilter = EInkRender.androidFilterOrNull()
        binding.ivCover.load(book, false) {
            // 书架封面已由 ShelfCoverStore 落盘，优先读本地文件（秒出、不联网）；
            // 详情页此前直接拿 book.coverUrl 原始 URL，所以背景与取色都得走网络
            val display = BookCover.getDisplayCover(book)
            val coverPath = ShelfCoverStore.displayCover(book.bookUrl, display) ?: display
            // 真高斯模糊的封面背景（§154：对齐阅己 BookInfoBackdrop 的 blur(24dp)）
            BookCover.loadBlur(this, coverPath, false, book.origin)
                .into(binding.bgBook)
        }
        loadBackdropSeed(book)
    }

    /** 从封面缩略图取一个种子色；拿不到就退回主题强调色 */
    private fun loadBackdropSeed(book: Book) {
        val display = BookCover.getDisplayCover(book)
        val path = ShelfCoverStore.displayCover(book.bookUrl, display) ?: display
        if (path.isNullOrBlank()) return
        // 主线程建请求（Glide 要求），IO 线程等结果；本地文件优先，在线封面走 Glide 缓存
        val target = Glide.with(this).asBitmap().load(path).submit(64, 64)
        lifecycleScope.launch {
            // seed 与平均亮度一起取：亮度假不了，顶栏/状态栏反色要用它
            val result = withContext(IO) {
                runCatching {
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }
                    val bmp = android.graphics.BitmapFactory.decodeFile(path, opts) ?: target.get()
                    val color = dominantColorOf(bmp, accentColor)
                    val lum = averageLuminanceOf(bmp)
                    bmp.recycle()
                    color to lum
                }.getOrNull()
            }
            runCatching { Glide.with(this@BookInfoActivity).clear(target) }
            backdropLuminance = result?.second ?: BACKDROP_LUMINANCE_UNKNOWN
            applyBackdropTint(result?.first ?: accentColor)
        }
    }

    /**
     * 从封面缩略图取一个种子色：按色相桶统计"有颜色且不太暗"的像素，取最大一桶的平均色。
     * 比系统 getDominantColor 更抗暗图（暗图容易取到近黑色，色膜会发脏）。
     */
    private fun dominantColorOf(bmp: Bitmap, fallback: Int): Int {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return fallback
        val stepX = maxOf(1, w / 32)
        val stepY = maxOf(1, h / 32)
        val hsv = FloatArray(3)
        val buckets = HashMap<Int, LongArray>()
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val color = bmp.getPixel(x, y)
                android.graphics.Color.colorToHSV(color, hsv)
                if (hsv[2] in 0.12f..0.96f && hsv[1] >= 0.12f) {
                    val r = android.graphics.Color.red(color)
                    val g = android.graphics.Color.green(color)
                    val b = android.graphics.Color.blue(color)
                    val key = (r / 32 shl 16) or (g / 32 shl 8) or (b / 32)
                    val acc = buckets.getOrPut(key) { LongArray(4) }
                    acc[0]++
                    acc[1] += r
                    acc[2] += g
                    acc[3] += b
                }
                x += stepX
            }
            y += stepY
        }
        val best = buckets.values.maxByOrNull { it[0] } ?: return fallback
        val count = best[0].coerceAtLeast(1)
        return android.graphics.Color.rgb(
            (best[1] / count).toInt(),
            (best[2] / count).toInt(),
            (best[3] / count).toInt(),
        )
    }

    /**
     * 详情页背景：一层种子色薄膜 + 一层向下渐隐（抄阅己 BookInfoBackdrop 的三层合成分解到 XML 侧）。
     * 亮/暗主题都不写死白色，渐变终点取当前主题背景色，自动适配。
     */
    private fun applyBackdropTint(seed: Int) {
        val bg = backgroundColor
        val clampedSeed = clampSeedForBackdrop(seed)
        backdropSeedColor = clampedSeed
        // 色膜 = lerp(主题背景, seed, 0.42)，整层 alpha 0.30（§154：不用中性灰膜，色膜本身要带封面色）
        val film = ColorUtils.blendColors(bg, clampedSeed, 0.42f)
        val filmColor = ColorUtils.withAlpha(film, 0.30f)
        // 正文底色：主题背景混入色膜色（轻量版）。阅己整页底色由封面 seed 派生，
        // 阅读X 原来正文纯主题背景、只有顶部带色膜，上下半段会断成两截；混一点封面色即可接上。
        // 取色「中档」：整页底色 = lerp(主题背景, 封面主色, 0.14)，比原来的 0.08 明显一档，
        // 目的是让下半页也带封面同色系（原来只有顶部色膜带色，上下会断成两截）
        // §154：取色比例从 0.14 提到 0.38，模糊之后整页仍能明显看出是封面同色系
        val contentBg = ColorUtils.blendColors(bg, clampedSeed, 0.38f)
        contentBgColor = contentBg
        // 渐隐节点对齐阅己：0 → 30% 处 25% → 48% 处 85% → 58% 全实底，终点用掺过封面色后的底色
        val fade = VerticalFadeDrawable(
            intArrayOf(
                ColorUtils.withAlpha(contentBg, 0f),
                ColorUtils.withAlpha(contentBg, 0.25f),
                ColorUtils.withAlpha(contentBg, 0.85f),
                contentBg,
                contentBg,
            ),
            floatArrayOf(0f, 0.30f, 0.48f, 0.58f, 1f),
        )
        binding.vwBg.background = android.graphics.drawable.LayerDrawable(
            arrayOf(android.graphics.drawable.ColorDrawable(filmColor), fade)
        )
        // 底图/亮度一变，顶栏前景与按钮圆底要立刻跟上（loadBackdropSeed 比 onCreate 晚回来）
        applyTopBarContrast()
        // 内容块：顶部透明 → 往下 32% 屏高处转为实底。
        // 用固定像素而不是容器百分比：简介很长时容器会很高，按百分比算会让整屏文字都压在图上
        // 实底距离按阅己 header 的口径：透明段只盖书名+字数行，卡片以下全实底，
        // 滚动时由实底自己顶上来盖住背景（阅己的 header 渐变 42% 屏高就全实）
        val contentFade = ContentFadeDrawable(
            contentBg,
            resources.displayMetrics.heightPixels * 0.11f,
        )
        binding.llContentBg?.background = contentFade
        // 取色回填后（loadBackdropSeed 回来得比 onCreate 晚），同底色块一并跟上
        binding.llAuthorOtherWorks?.setBackgroundColor(contentBg)
        binding.vSpacerBottom?.setBackgroundColor(contentBg)
    }

    /**
     * 封面主色先钳制再参与混色：色相保留、彩度压到 0.12~0.30（约 HCT 4~6）、明度夹在 0.30~0.70。
     * 不钳制的话纯白/纯黑封面的书会把整页带穿，文字和描边都会失去对比。
     */
    private fun clampSeedForBackdrop(seed: Int): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(seed, hsv)
        hsv[1] = hsv[1].coerceIn(0.12f, 0.30f)
        hsv[2] = hsv[2].coerceIn(0.30f, 0.70f)
        return android.graphics.Color.HSVToColor(hsv)
    }

    /** 封面平均亮度：决定顶栏/状态栏用深色还是浅色前景 */
    private fun averageLuminanceOf(bmp: Bitmap): Float {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return 0.2f
        val stepX = maxOf(1, w / 24)
        val stepY = maxOf(1, h / 24)
        var sum = 0.0
        var count = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val c = bmp.getPixel(x, y)
                // 只用相对亮度，不看彩度；暗像素权重照算，避免整页偏亮时判成深底
                sum += (0.299 * android.graphics.Color.red(c) +
                    0.587 * android.graphics.Color.green(c) +
                    0.114 * android.graphics.Color.blue(c)) / 255.0
                count++
                x += stepX
            }
            y += stepY
        }
        return if (count == 0) 0.2f else (sum / count).toFloat()
    }

    /**
     * 顶栏 / 状态栏前景按封面背景明暗反色（§140、§145③）：
     * 浅封面用深色图标文字，深封面用白色。顶栏背景本身是全透明的，取色只能靠封面亮度，
     * 不能交给 TitleBar 那套「按自身底色算」的规则。
     */
    private fun applyTopBarContrast() {
        val lightBackdrop = backdropLuminance > 0.55f
        val fg = if (lightBackdrop) 0xDE000000.toInt() else 0xFFFFFFFF.toInt()
        binding.titleBar.toolbar.setTitleTextColor(fg)
        binding.titleBar.toolbar.navigationIcon?.let {
            DrawableCompat.setTint(it.mutate(), fg)
        }
        val menu = binding.titleBar.menu
        for (i in 0 until menu.size()) {
            menu.getItem(i).icon?.let { icon ->
                DrawableCompat.setTint(icon.mutate(), fg)
            }
        }
        runCatching {
            WindowInsetsControllerCompat(window, binding.root)
                .isAppearanceLightStatusBars = lightBackdrop
        }
        applyTopBarButtonBubbles(lightBackdrop)
    }

    /**
     * 顶栏按钮底（§159）：顶栏整体仍然透明，只给返回箭头和右侧动作按钮各加一个圆形半透明底，
     * 免得图标直接压在封面花纹上看不清。底色按封面明暗取反：深底用白 14%，浅底用黑 10%；
     * 图标本身的颜色由 [applyTopBarContrast] 统一刷成与底色相反的方向，两者不会撞成同一色。
     */
    private fun applyTopBarButtonBubbles(lightBackdrop: Boolean) {
        val fill = if (lightBackdrop) 0x1A000000 else 0x24FFFFFF
        val rippleColor = if (lightBackdrop) 0x1F000000 else 0x1FFFFFFF
        val inset = 5f.dpToPx().toInt()
        applyTopBarButtonBubblesTo(binding.titleBar.toolbar, fill, rippleColor, inset)
    }

    private fun applyTopBarButtonBubblesTo(
        parent: android.view.ViewGroup,
        fill: Int,
        rippleColor: Int,
        inset: Int,
    ) {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            when {
                child is androidx.appcompat.widget.ActionMenuItemView ->
                    child.background = bubbleBackground(fill, rippleColor, inset)

                child is android.widget.ImageButton ->
                    child.background = bubbleBackground(fill, rippleColor, inset)

                child is android.view.ViewGroup ->
                    applyTopBarButtonBubblesTo(child, fill, rippleColor, inset)
            }
        }
    }

    private fun bubbleBackground(fill: Int, rippleColor: Int, inset: Int): Drawable {
        val oval = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
        }
        val insetShape = android.graphics.drawable.InsetDrawable(oval, inset, inset, inset, inset)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), insetShape, null)
    }

    /**
     * 四张操作卡：100% 透明底 + 1.5dp 描边 + 12dp 圆角，按压填 8% 主色。
     * 必须用代码构造 RippleDrawable/GradientDrawable：manifest 里 BookInfoActivity 声明了
     * configChanges=uiMode 不重建，setBackgroundResource 会拿到上一次配置缓存的旧 drawable，
     * 昼夜切换后卡片会停在旧底色（§139/§141 的病根）。
     */
    private fun applyActionCardStyle() {
        // 横屏 layout-land 是旧版式（AccentBgTextView 自带底色），本轮横屏不动
        if (resources.configuration.orientation !=
            android.content.res.Configuration.ORIENTATION_PORTRAIT
        ) {
            return
        }
        // §157：描边跟按钮文字同一色系（不再固定黑/白 20%），只把 alpha 压低一档；
        // 文字色本身随昼夜主题变，描边跟着一起变
        val textColor = androidx.core.content.ContextCompat
            .getColor(this, R.color.primaryText)
        val strokeColor = androidx.core.graphics.ColorUtils.setAlphaComponent(
            textColor, (0.30f * 255).toInt()
        )
        val strokeWidth = maxOf(1, 1.5f.dpToPx().toInt())
        val corner = 12f.dpToPx()
        val ripple = ColorStateList.valueOf(ColorUtils.withAlpha(accentColor, 0.08f))
        actionCardViews().forEach { card ->
            val tv = card as? TextView ?: return@forEach
            val shape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(android.graphics.Color.TRANSPARENT)
                setStroke(strokeWidth, strokeColor)
                cornerRadius = corner
            }
            tv.background = RippleDrawable(ripple, shape, null)
        }
    }

    /** 内容块顶部渐隐：从顶到底按固定高度完成「透明 → 实底」，再往下恒定实底 */
    private class ContentFadeDrawable(
        private val bg: Int,
        private val fadeHeightPx: Float,
    ) : android.graphics.drawable.Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

        override fun onBoundsChange(bounds: android.graphics.Rect) {
            paint.shader = android.graphics.LinearGradient(
                0f, bounds.top.toFloat(),
                0f, bounds.top + fadeHeightPx.coerceAtLeast(1f),
                intArrayOf(
                    ColorUtils.withAlpha(bg, 0f),
                    ColorUtils.withAlpha(bg, 0.92f),
                    bg,
                ),
                floatArrayOf(0f, 0.93f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
        }

        override fun draw(canvas: android.graphics.Canvas) {
            canvas.drawRect(bounds, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    /** 按给定位置铺一层垂直渐变（系统 GradientDrawable 不支持自定义 stop 位置） */
    private class VerticalFadeDrawable(
        private val colors: IntArray,
        private val positions: FloatArray,
    ) : android.graphics.drawable.Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

        override fun onBoundsChange(bounds: android.graphics.Rect) {
            paint.shader = android.graphics.LinearGradient(
                0f, bounds.top.toFloat(), 0f, bounds.bottom.toFloat(),
                colors, positions, android.graphics.Shader.TileMode.CLAMP,
            )
        }

        override fun draw(canvas: android.graphics.Canvas) {
            canvas.drawRect(bounds, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    private fun upLoading(isLoading: Boolean, chapterList: List<BookChapter>? = null) {
        when {
            isLoading -> {
                binding.tvToc.text = getString(R.string.reading_chapter_s, getString(R.string.loading))
            }

            chapterList.isNullOrEmpty() -> {
                binding.tvToc.text = getString(
                    R.string.reading_chapter_s,
                    getString(R.string.error_load_toc),
                )
                binding.tvLasted.text = getString(
                    R.string.lasted_show,
                    book?.latestChapterTitle.orEmpty(),
                )
            }

            else -> {
                val chapters = chapterList.orEmpty()
                book?.let {
                    // durChapterTitle / latestChapterTitle 都可能为空（例如尚未打开过的 JS 源书籍），
                    // 这里用目录首末章兜底，避免 String.format 把 null 打成字面量 "null"
                    val currentTitle = it.durChapterTitle?.takeIf(String::isNotBlank)
                        ?: chapters.firstOrNull()?.title.orEmpty()
                    val latestTitle = it.latestChapterTitle?.takeIf(String::isNotBlank)
                        ?: chapters.lastOrNull()?.title.orEmpty()
                    binding.tvToc.text = getString(R.string.reading_chapter_s, currentTitle)
                    binding.tvLasted.text = getString(R.string.lasted_show, latestTitle)
                }
            }
        }
    }

    private fun upTvBookshelf() {
        if (viewModel.inBookshelf) {
            binding.tvShelf.text = getString(R.string.remove_from_bookshelf)
        } else {
            binding.tvShelf.text = getString(R.string.add_to_bookshelf)
        }
        editMenuItem?.isVisible = viewModel.inBookshelf
        // 书架状态变化（如加入书架）时同步刷新标签行的可见性
        viewModel.getBook(false)?.let { upTag(it) }
    }

    /**
     * 分组行：竖屏新增的纯展示行（横屏旧版式本来就有 tv_group）。
     * 未分组 / 不在书架时整行隐藏，不留空行（§135）。
     */
    private fun upGroup(groupId: Long) {
        val ll = binding.llGroup ?: return
        if (!viewModel.inBookshelf) {
            ll.gone()
            return
        }
        viewModel.loadGroup(groupId) { name ->
            if (name.isNullOrBlank()) {
                ll.gone()
            } else {
                ll.visible()
                binding.tvGroup?.text = getString(R.string.group_s, name)
            }
        }
    }

    private fun upTag(book: Book) {
        // 标签属于书架管理功能，未加入书架的书籍不显示标签行与设置入口
        if (!AppConfig.bookInfoShowBookTag || !viewModel.inBookshelf) {
            binding.llBookTag?.gone()
            return
        }
        val tags = BookTagHelper.parse(book.customTag)
        // 没有标签就整行隐藏，不留「无标签」占位（§135）；设置入口在四张操作卡里
        if (tags.isEmpty()) {
            binding.llBookTag?.gone()
            return
        }
        binding.llBookTag?.visible()
        binding.tvTag?.text = getString(R.string.book_tag_s, tags.joinToString(", "))
    }

    /**
     * 四张操作卡：图标放大到 26dp、文字 11sp（XML 里已调小字号）。
     * TextView 的 compound drawable 只按 intrinsic 尺寸绘制，直接改 bounds 会被覆盖，
     * 所以包一层 [SizedDrawable] 上报更大的固有尺寸，并按文字色重新上色（XML 的 drawableTint 会随替换失效）。
     */
    private fun setUpActionCardIcons() = binding.run {
        val size = 26.dpToPx()
        val icons = listOf(
            R.drawable.ic_web_outline,
            R.drawable.ic_groups,
            R.drawable.ic_label_outline,
            R.drawable.ic_folder_open,
        )
        actionCardViews().forEachIndexed { index, card ->
            // 横屏同名控件是 AccentBgTextView（自带底色的旧版式），不参与这套图标替换
            val tv = card as? TextView ?: return@forEachIndexed
            val res = icons.getOrNull(index) ?: return@forEachIndexed
            val drawable = AppCompatResources.getDrawable(this@BookInfoActivity, res) ?: return@forEachIndexed
            val tinted = DrawableCompat.wrap(drawable.mutate())
            DrawableCompat.setTint(tinted, tv.currentTextColor)
            tv.setCompoundDrawablesWithIntrinsicBounds(
                null,
                SizedDrawable(tinted, size),
                null,
                null,
            )
            tv.compoundDrawablePadding = 6.dpToPx()
        }
    }

    /** 四张操作卡：竖屏是 TextView，横屏（旧版式）是 AccentBgTextView，统一按 View 返回 */
    private fun actionCardViews(): List<android.view.View> = listOfNotNull(
        binding.tvChangeSource,
        binding.tvChangeGroup,
        binding.tvSetTag,
        binding.tvTocView,
    )

    /** 把内部 drawable 按固定边长上报尺寸，供 TextView 的 drawableTop 使用 */
    private class SizedDrawable(
        private val inner: android.graphics.drawable.Drawable,
        private val size: Int,
    ) : android.graphics.drawable.Drawable() {

        init {
            inner.setBounds(0, 0, size, size)
        }

        override fun getIntrinsicWidth() = size

        override fun getIntrinsicHeight() = size

        override fun draw(canvas: Canvas) {
            inner.draw(canvas)
        }

        override fun setAlpha(alpha: Int) {
            inner.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            inner.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = inner.opacity
    }

    private fun initViewEvent() = binding.run {
        ivCover.setOnClickListener {
            viewModel.getBook()?.let {
                showDialogFragment(
                    ChangeCoverDialog(it.name, it.author),
                )
            }
        }
        ivCover.setOnLongClickListener {
            viewModel.getBook()?.let { book ->
                BookCover.getDisplayCover(book)?.let { path ->
                    showDialogFragment(PhotoDialog(path, isBook = true))
                }
            }
            true
        }
        tvRead.setOnClickListener {
            viewModel.getBook()?.let { book ->
                if (book.isWebFile) {
                    showWebFileDownloadAlert {
                        readBook(it)
                    }
                } else {
                    readBook(book)
                }
            }
        }
        tvShelf.setOnClickListener {
            viewModel.getBook()?.let { book ->
                if (viewModel.inBookshelf) {
                    deleteBook()
                } else {
                    if (book.isWebFile) {
                        showWebFileDownloadAlert()
                    } else {
                        viewModel.addToBookshelf(success = {
                            upTvBookshelf()
                        })
                    }
                }
            }
        }
        tvOrigin.setOnClickListener {
            viewModel.getBook()?.let { book ->
                if (book.isLocal) return@let
                if (!appDb.bookSourceDao.has(book.origin)) {
                    toastOnUi(R.string.error_no_source)
                    return@let
                }
                editSourceResult.launch {
                    putExtra("sourceUrl", book.origin)
                }
            }
        }
        tvChangeSource.setOnClickListener {
            viewModel.getBook()?.let { book ->
                showDialogFragment(ChangeBookSourceDialog(book.name, book.author))
            }
        }
        tvTocView.setOnClickListener {
            viewModel.getBook()?.let { book ->
                AppLog.putReaderDebug("[TOC] 点击查看目录: bookUrl=${book.bookUrl}, inBookshelf=${viewModel.inBookshelf}, chapterListData.size=${viewModel.chapterListData.value?.size}")
                if (!viewModel.inBookshelf) {
                    viewModel.saveBook(book) {
                        // 点击目录会保存book
                        viewModel.saveChapterList {
                            openChapterList()
                        }
                    }
                } else {
                    openChapterList()
                }
            }
        }
        llReadRecord.setOnClickListener {
            openBookReadRecord()
        }
        tvReadRecordView.setOnClickListener {
            openBookReadRecord()
        }
        tvChangeGroup.setOnClickListener {
            viewModel.getBook()?.let {
                showDialogFragment(
                    GroupSelectDialog(it.group),
                )
            }
        }
        tvSetTag?.setOnClickListener {
            viewModel.getBook()?.let {
                showDialogFragment(
                    BookTagSelectDialog(it.customTag),
                )
            }
        }
        // 三角是独立控件：点它只展开/收起，不再和整行的点击/长按抢事件（§165）
        binding.ivAuthorArrow?.setOnClickListener {
            viewModel.getBook(false)?.let { book ->
                authorExpanded = !authorExpanded
                applyAuthorExpandState(book)
            }
        }
        // 行内其余位置点击 = 搜作者
        tvAuthor.setOnClickListener {
            viewModel.getBook(false)?.let { book ->
                SourceCallBack.callBackBtn(
                    this@BookInfoActivity,
                    SourceCallBack.CLICK_AUTHOR,
                    viewModel.bookSource,
                    book,
                    null,
                    result = book.author,
                ) {
                    SearchActivity.start(this@BookInfoActivity, book.author)
                }
            }
        }
        // 长按作者行 = 复制作者
        tvAuthor.setOnLongClickListener {
            viewModel.getBook(false)?.let { book ->
                val author = book.getRealAuthor()
                if (author.isNotBlank()) {
                    val clipboard = getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as? android.content.ClipboardManager
                    clipboard?.setPrimaryClip(
                        android.content.ClipData.newPlainText(null, author)
                    )
                    toastOnUi(getString(R.string.author_copied))
                }
            }
            true
        }
        tvName.setOnClickListener {
            viewModel.getBook(false)?.let { book ->
                SourceCallBack.callBackBtn(
                    this@BookInfoActivity,
                    SourceCallBack.CLICK_BOOK_NAME,
                    viewModel.bookSource,
                    book,
                    null,
                    result = book.name,
                ) {
                    SearchActivity.start(this@BookInfoActivity, book.name)
                }
            }
        }
        // 长按书名 = 复制书名，复制后出胶囊提示（不用系统原生 Toast）
        tvName.setOnLongClickListener {
            viewModel.getBook(false)?.let { book ->
                clipboardManager.setPrimaryClip(
                    android.content.ClipData.newPlainText(null, book.name)
                )
                toastOnUi(getString(R.string.book_name_copied))
            }
            true
        }
        refreshLayout?.setOnRefreshListener {
            refreshLayout?.isRefreshing = false
            refreshBook()
        }
    }

    private fun openBookReadRecord() {
        viewModel.getBook(false)?.let { book ->
            startActivity<BookReadRecordActivity> {
                putExtra(BookReadRecordActivity.EXTRA_BOOK_NAME, book.name)
                putExtra(BookReadRecordActivity.EXTRA_BOOK_AUTHOR, book.author)
            }
        }
    }

    private val readRecordRepository by lazy { ReadRecordRepository(appDb.readRecordDao) }

    private fun upReadRecord(book: Book) {
        if (!AppConfig.enableReadRecord || !AppConfig.bookInfoShowReadRecord) {
            binding.llReadRecord.gone()
            binding.llReadRecordList.gone()
            return
        }
        binding.llReadRecord.visible()
        binding.llReadRecordList.gone()
        readRecordJob?.cancel()
        readRecordJob = lifecycleScope.launch {
            readRecordRepository.getBookReadTime(book.name, book.author)
                .collect { totalReadTime ->
                    val summary = if (totalReadTime <= 0L) {
                        getString(R.string.no_read_record)
                    } else {
                        val totalStr = io.legado.app.utils.formatReadDuration(this@BookInfoActivity, totalReadTime)
                        getString(R.string.book_read_time_label, totalStr)
                    }
                    binding.tvReadRecord.text = summary
                }
        }
    }

    private fun setSourceVariable() {
        lifecycleScope.launch {
            val source = viewModel.bookSource
            if (source == null) {
                toastOnUi("书源不存在")
                return@launch
            }
            val comment =
                source.getDisplayVariableComment("源变量可在js中通过source.getVariable()获取")
            val variable = withContext(IO) { source.getVariable() }
            showDialogFragment(
                VariableDialog(
                    getString(R.string.set_source_variable),
                    source.getKey(),
                    variable,
                    comment,
                ),
            )
        }
    }

    private fun setBookVariable() {
        lifecycleScope.launch {
            val source = viewModel.bookSource
            if (source == null) {
                toastOnUi("书源不存在")
                return@launch
            }
            val book = viewModel.getBook() ?: return@launch
            val variable = withContext(IO) { book.getCustomVariable() }
            val comment = source.getDisplayVariableComment(
                """书籍变量可在js中通过book.getVariable("custom")获取""",
            )
            showDialogFragment(
                VariableDialog(
                    getString(R.string.set_book_variable),
                    book.bookUrl,
                    variable,
                    comment,
                ),
            )
        }
    }

    override fun setVariable(key: String, variable: String?) {
        when (key) {
            viewModel.bookSource?.getKey() -> viewModel.bookSource?.setVariable(variable)
            viewModel.bookData.value?.bookUrl -> viewModel.bookData.value?.let {
                it.putCustomVariable(variable)
                if (viewModel.inBookshelf) {
                    viewModel.saveBook(it)
                }
            }
        }
    }

    @SuppressLint("InflateParams")
    private fun deleteBook() {
        viewModel.getBook()?.let { book ->
            if (LocalConfig.bookInfoDeleteAlert) {
                alert(
                    titleResource = R.string.draw,
                    messageResource = R.string.sure_remove_from_shelf,
                ) {
                    var checkBox: CheckBox? = null
                    if (book.isLocal) {
                        checkBox = CheckBox(this@BookInfoActivity).apply {
                            setText(R.string.delete_book_file)
                            // 仅本弹窗默认不勾，且不读写全局记忆；要删源文件需手动勾选
                            isChecked = false
                        }
                        val view = LinearLayout(this@BookInfoActivity).apply {
                            setPadding(16.dpToPx(), 0, 16.dpToPx(), 0)
                            addView(checkBox)
                        }
                        customView { view }
                    }
                    yesButton {
                        val deleteOriginal = checkBox?.isChecked ?: false
                        SourceCallBack.callBackBook(SourceCallBack.DEL_BOOK_SHELF, viewModel.bookSource, book) // 确认后移出书架
                        viewModel.delBook(deleteOriginal) {
                            setResult(RESULT_OK)
                            finish()
                        }
                    }
                    noButton()
                }
            } else {
                SourceCallBack.callBackBook(SourceCallBack.DEL_BOOK_SHELF, viewModel.bookSource, book) // 点按钮直接移出书架
                viewModel.delBook(false) {
                    setResult(RESULT_OK)
                    finish()
                }
            }
        }
    }

    private fun openChapterList() {
        viewModel.getBook()?.let {
            tocActivityResult.launch(it.bookUrl)
        }
    }

    private fun showWebFileDownloadAlert(
        onClick: ((Book) -> Unit)? = null,
    ) {
        val webFiles = viewModel.webFiles
        if (webFiles.isEmpty()) {
            toastOnUi("Unexpected webFileData")
            return
        }
        selector(
            R.string.download_and_import_file,
            webFiles,
        ) { _, webFile, _ ->
            if (webFile.isSupported) {
                /* import */
                viewModel.importOrDownloadWebFile<Book>(webFile) {
                    onClick?.invoke(it)
                }
            } else if (webFile.isSupportDecompress) {
                /* 解压筛选后再选择导入项 */
                viewModel.importOrDownloadWebFile<Uri>(webFile) { uri ->
                    viewModel.getArchiveFilesName(uri) { fileNames ->
                        if (fileNames.size == 1) {
                            viewModel.importArchiveBook(uri, fileNames[0]) {
                                onClick?.invoke(it)
                            }
                        } else {
                            showDecompressFileImportAlert(uri, fileNames, onClick)
                        }
                    }
                }
            } else {
                alert(
                    title = getString(R.string.draw),
                    message = getString(R.string.file_not_supported, webFile.name),
                ) {
                    neutralButton(R.string.open_fun) {
                        /* download only */
                        viewModel.importOrDownloadWebFile<Uri>(webFile) {
                            openFileUri(it, "*/*")
                        }
                    }
                    noButton()
                }
            }
        }
    }

    private fun showDecompressFileImportAlert(
        archiveFileUri: Uri,
        fileNames: List<String>,
        success: ((Book) -> Unit)? = null,
    ) {
        if (fileNames.isEmpty()) {
            toastOnUi(R.string.unsupport_archivefile_entry)
            return
        }
        selector(
            R.string.import_select_book,
            fileNames,
        ) { _, name, _ ->
            viewModel.importArchiveBook(archiveFileUri, name) {
                success?.invoke(it)
            }
        }
    }

    private fun readBook(book: Book) {
        if (!viewModel.inBookshelf) {
            book.addType(BookType.notShelf)
            viewModel.saveBook(book) {
                viewModel.saveChapterList {
                    startReadActivity(book)
                }
            }
        } else {
            viewModel.saveBook(book) {
                startReadActivity(book)
            }
        }
    }

    private fun startReadActivity(book: Book) {
        when {
            book.isAudio -> readBookResult.launch(
                Intent(this, AudioPlayActivity::class.java)
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf),
            )
            book.isVideo -> readBookResult.launch(
                Intent(this, VideoPlayerActivity::class.java)
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf),
            )

            else -> readBookResult.launch(
                Intent(
                    this,
                    if (!book.isLocal && book.isImage && AppConfig.showMangaUi) {
                        ReadMangaActivity::class.java
                    } else {
                        ReadBookActivity::class.java
                    },
                )
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf)
                    .putExtra("chapterChanged", chapterChanged),
            )
        }
    }

    override val oldBook: Book?
        get() = viewModel.bookData.value

    override fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>) {
        viewModel.changeTo(source, book, toc)
    }

    override fun coverChangeTo(coverUrl: String) {
        viewModel.bookData.value?.let { book ->
            val oldSource = book.customCoverUrl?.takeIf { it.isNotBlank() } ?: book.coverUrl
            book.customCoverUrl = coverUrl
            showCover(book)
            if (viewModel.inBookshelf) {
                viewModel.saveBook(book)
                lifecycleScope.launch {
                    ShelfCoverStore.refreshCover(book.bookUrl, oldSource, coverUrl, book.origin)
                }
            }
        }
    }

    override fun upGroup(requestCode: Int, groupId: Long) {
        upGroup(groupId)
        viewModel.getBook()?.let { book ->
            book.group = groupId
            if (viewModel.inBookshelf) {
                // 改分组会同时改变原分组与新分组的标签命中数量，写库完成后必须刷新书架标签栏
                viewModel.saveBook(book) {
                    postEvent(EventBus.BOOKSHELF_REFRESH, "")
                }
            } else if (groupId > 0) {
                viewModel.addToBookshelf({
                    upTvBookshelf()
                    postEvent(EventBus.BOOKSHELF_REFRESH, "")
                }, groupId)
            }
        }
    }

    override fun setTags(tags: List<String>) {
        viewModel.getBook()?.let { book ->
            book.customTag = BookTagHelper.join(tags)
            upTag(book)
            if (viewModel.inBookshelf) {
                // 新增标签同步注册进所属分组的标签配置，与管理标签"添加标签"行为一致
                viewModel.registerBookTags(book, tags)
                // 刷新事件必须在写库完成后发出，否则书架可能读到旧的 customTag
                viewModel.saveBook(book) {
                    postEvent(EventBus.BOOKSHELF_REFRESH, "")
                }
            }
        }
    }

    private fun upWaitDialogStatus(isShow: Boolean) {
        val showText = "Loading....."
        if (isShow) {
            waitDialog.run {
                setText(showText)
                show()
            }
        } else {
            waitDialog.dismiss()
        }
    }

    override fun onStart() {
        super.onStart()
        if (initGetter) {
            glideImageGetter.start()
        }
    }

    override fun onStop() {
        super.onStop()
        if (initGetter) {
            glideImageGetter.stop()
        }
    }

    override fun onDestroy() {
        unregister(this)
        readRecordJob?.cancel()
        destroyWeb()
        // 清理动态添加的 ComposeView，避免 Activity 销毁后 ComposeView 仍被
        // AccessibilityInteractionController.mTempArrayList 持有导致内存泄漏
        bookSheetComposeView?.let { view ->
            try {
                (view.parent as? ViewGroup)?.removeView(view)
            } catch (_: Exception) {
            }
        }
        bookSheetComposeView = null
        super.onDestroy()
        if (initGetter) {
            glideImageGetter.clear()
        }
    }

    private fun destroyWeb() {
        pooledWebView?.let { WebViewPool.release(it) }
        pooledWebView = null
    }

    private fun initAuthorOtherWorksView() = binding.run {
        rvAuthorOtherWorks?.layoutManager = LinearLayoutManager(this@BookInfoActivity)
        rvAuthorOtherWorks?.adapter = authorOtherWorksAdapter
        rvAuthorOtherWorks?.itemAnimator = null
        rvAuthorOtherWorks?.isNestedScrollingEnabled = false
        rvAuthorOtherWorks?.setEdgeEffectColor(accentColor)
        authorOtherWorksAdapter.showOriginCount = false
        ivAuthorOtherWorksRefresh?.setOnClickListener {
            viewModel.searchAuthorOtherWorks()
        }
    }

    private fun showAuthorOtherWorks(state: BookInfoViewModel.AuthorOtherWorksState) = binding.run {
        ivAuthorOtherWorksRefresh?.isEnabled = state !is BookInfoViewModel.AuthorOtherWorksState.Loading
        when (state) {
            BookInfoViewModel.AuthorOtherWorksState.Idle -> {
                rvAuthorOtherWorks?.gone()
                tvAuthorOtherWorksState?.visible()
                tvAuthorOtherWorksState?.text = getString(R.string.book_author_other_works_idle)
                resetAuthorOtherWorksDisplay()
            }

            BookInfoViewModel.AuthorOtherWorksState.Loading -> {
                rvAuthorOtherWorks?.gone()
                tvAuthorOtherWorksState?.visible()
                tvAuthorOtherWorksState?.text = getString(R.string.book_author_other_works_loading)
                resetAuthorOtherWorksDisplay()
            }

            BookInfoViewModel.AuthorOtherWorksState.Empty -> {
                rvAuthorOtherWorks?.gone()
                tvAuthorOtherWorksState?.visible()
                tvAuthorOtherWorksState?.text = getString(R.string.book_author_other_works_empty)
                resetAuthorOtherWorksDisplay()
            }

            is BookInfoViewModel.AuthorOtherWorksState.Success -> {
                tvAuthorOtherWorksState?.gone()
                rvAuthorOtherWorks?.visible()
                updateAuthorOtherWorksDisplay(state.books)
            }

            is BookInfoViewModel.AuthorOtherWorksState.Error -> {
                rvAuthorOtherWorks?.gone()
                tvAuthorOtherWorksState?.visible()
                tvAuthorOtherWorksState?.text =
                    getString(R.string.book_author_other_works_error, state.message)
                resetAuthorOtherWorksDisplay()
            }
        }
    }

    private fun resetAuthorOtherWorksDisplay() {
        authorOtherWorksRawBooks = emptyList()
        authorOtherWorksAdapter.setItems(emptyList())
    }

    private fun updateAuthorOtherWorksDisplay(books: List<SearchBook>) {
        authorOtherWorksRawBooks = books
        authorOtherWorksAdapter.setItems(books)
    }

    // SearchAdapter.CallBack 实现
    override fun getBookShelfState(book: SearchBook): BookShelfState = viewModel.getBookShelfState(book)

    override fun showBookInfo(name: String, author: String, bookUrl: String, origin: String) {
        jumpToBookInfo(this) {
            putExtra("name", name)
            putExtra("author", author)
            putExtra("bookUrl", bookUrl)
            putExtra("origin", origin)
            putExtra("fromAuthorOtherWorks", true)
        }
    }

    override fun onBookLongClick(book: SearchBook) {
        selectedBook = book
        selectedBookShelfState = viewModel.getBookShelfState(book)
        showBookSheet = true
        updateBookSheetView()
    }

    /**
     * 更新书籍底部弹窗的显示状态
     * 与首页、发现页、搜索页的长按弹窗行为完全一致
     */
    private fun updateBookSheetView() {
        val contentView = binding.root
        if (showBookSheet) {
            if (bookSheetComposeView == null) {
                bookSheetComposeView = ComposeView(this).also { composeView ->
                    composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                    composeView.setContent {
                        LegadoTheme {
                            BookBottomSheet(
                                show = showBookSheet,
                                book = selectedBook,
                                shelfState = selectedBookShelfState,
                                onDismiss = {
                                    showBookSheet = false
                                    updateBookSheetView()
                                },
                                onAddToShelf = { book ->
                                    viewModel.addAuthorOtherWorkToBookshelf(book)
                                },
                                onShowInfo = { book ->
                                    jumpToBookInfo(this@BookInfoActivity) {
                                        putExtra("name", book.name)
                                        putExtra("author", book.author)
                                        putExtra("bookUrl", book.bookUrl)
                                        putExtra("fromAuthorOtherWorks", true)
                                    }
                                },
                            )
                        }
                    }
                    val params = android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    )
                    contentView.addView(composeView, params)
                }
            }
        } else {
            bookSheetComposeView?.let {
                contentView.removeView(it)
                bookSheetComposeView = null
            }
        }
    }
}
