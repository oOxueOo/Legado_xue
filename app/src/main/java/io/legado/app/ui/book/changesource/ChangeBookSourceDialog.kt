package io.legado.app.ui.book.changesource

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle.State.STARTED
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.SearchBook
import io.legado.app.exception.NoStackTraceException
import io.legado.app.databinding.DialogBookChangeSourceBinding
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.isWebFile
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.model.webBook.WebBook
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.eInkGrayscale
import io.legado.app.lib.theme.elevation
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.lib.theme.primaryColor
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.search.SearchScope
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.ui.widget.recycler.VerticalDivider
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.applyTint
import io.legado.app.utils.dpToPx
import io.legado.app.utils.getCompatDrawable
import io.legado.app.utils.observeEvent
import io.legado.app.utils.postEvent
import io.legado.app.utils.setLayout
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.transaction
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 判定「实际类型」用的音频后缀（只在这些后缀出现、且没有视频后缀时才认成音频书） */
private val AUDIO_SUFFIXES = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg")

/** 判定「实际类型」用的视频后缀 */
private val VIDEO_SUFFIXES = setOf("mp4", "m3u8", "mkv", "flv", "avi", "ts")

/**
 * 换源界面
 */
class ChangeBookSourceDialog() :
    BaseDialogFragment(R.layout.dialog_book_change_source),
    Toolbar.OnMenuItemClickListener,
    ChangeBookSourceAdapter.CallBack {

    constructor(name: String, author: String) : this() {
        arguments = Bundle().apply {
            putString("name", name)
            putString("author", author)
        }
    }

    private val binding by viewBinding(DialogBookChangeSourceBinding::bind)
    private val groups = linkedSetOf<String>()
    /** 当前勾选的分组，与搜索页搜索范围保持一致（多选） */
    private val selectedGroups = linkedSetOf<String>()
    private val callBack: CallBack? get() = activity as? CallBack
    private val viewModel: ChangeBookSourceViewModel by viewModels()
    private val waitDialog by lazy { WaitDialog(requireContext()) }
    private val adapter by lazy { ChangeBookSourceAdapter(requireContext(), viewModel, this) }
    private val editSourceResult =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            val origin = it.data?.getStringExtra("origin") ?: return@registerForActivityResult
            viewModel.startSearch(origin)
        }
    private val searchFinishCallback: (isEmpty: Boolean) -> Unit = { isEmpty ->
        if (isEmpty) {
            val scopeText = AppConfig.searchScope
            if (scopeText.isNotEmpty()) {
                lifecycleScope.launch {
                    context?.alert("搜索结果为空") {
                        setMessage("${SearchScope(scopeText).display} 搜索结果为空,是否切换到全部书源")
                        cancelButton()
                        okButton {
                            AppConfig.searchScope = ""
                            AppConfig.searchGroup = ""
                            upGroupMenu()
                            viewModel.startSearch()
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        setLayout(1f, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        binding.toolBar.setBackgroundColor(primaryColor)
        viewModel.initData(arguments, callBack?.oldBook, activity is ReadBookActivity)
        showTitle()
        initMenu()
        initRecyclerView()
        initNavigationView()
        initSearchView()
        initBottomBar()
        initLiveData()
        viewModel.searchFinishCallback = searchFinishCallback
    }

    override fun onDestroy() {
        super.onDestroy()
        viewModel.searchFinishCallback = null
    }

    private fun showTitle() {
        binding.toolBar.title = viewModel.name
        binding.toolBar.subtitle = viewModel.author
        binding.toolBar.navigationIcon =
            getCompatDrawable(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
        binding.toolBar.elevation = requireContext().elevation
    }

    private fun initMenu() {
        binding.toolBar.inflateMenu(R.menu.change_source)
        binding.toolBar.menu.applyTint(requireContext())
        binding.toolBar.setOnMenuItemClickListener(this)
        binding.toolBar.menu.findItem(R.id.menu_check_author)
            ?.isChecked = AppConfig.changeSourceCheckAuthor
        binding.toolBar.menu.findItem(R.id.menu_load_info)
            ?.isChecked = AppConfig.changeSourceLoadInfo
        binding.toolBar.menu.findItem(R.id.menu_load_toc)
            ?.isChecked = AppConfig.changeSourceLoadToc
        binding.toolBar.menu.findItem(R.id.menu_load_word_count)
            ?.isChecked = AppConfig.changeSourceLoadWordCount
        binding.toolBar.menu.findItem(R.id.menu_show_score)
            ?.isChecked = AppConfig.changeSourceShowScore
    }

    private fun initRecyclerView() {
        binding.recyclerView.addItemDecoration(VerticalDivider(requireContext()))
        binding.recyclerView.adapter = adapter
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                if (positionStart == 0) {
                    binding.recyclerView.scrollToPosition(0)
                }
            }

            override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) {
                if (toPosition == 0) {
                    binding.recyclerView.scrollToPosition(0)
                }
            }
        })
    }

    private fun initSearchView() {
        val searchView = binding.toolBar.menu.findItem(R.id.menu_screen).actionView as SearchView
        searchView.setOnCloseListener {
            showTitle()
            false
        }
        searchView.setOnSearchClickListener {
            binding.toolBar.title = ""
            binding.toolBar.subtitle = ""
            binding.toolBar.navigationIcon = null
        }
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false

            override fun onQueryTextChange(newText: String?): Boolean {
                viewModel.screen(newText)
                return false
            }
        })
    }

    private fun initNavigationView() {
        binding.toolBar.navigationIcon =
            getCompatDrawable(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
        binding.toolBar.setNavigationContentDescription(
            androidx.appcompat.R.string.abc_action_bar_up_description,
        )
        binding.toolBar.setNavigationOnClickListener {
            dismissAllowingStateLoss()
        }
        kotlin.runCatching {
            val mNavButtonViewField = Toolbar::class.java.getDeclaredField("mNavButtonView")
            mNavButtonViewField.isAccessible = true
            val navigationView = mNavButtonViewField.get(binding.toolBar) as ImageButton
            val isLight = ColorUtils.isColorLight(primaryColor)
            val textColor = requireContext().getPrimaryTextColor(isLight)
            navigationView.setColorFilter(textColor)
        }
    }

    private fun initBottomBar() {
        binding.tvDur.text = callBack?.oldBook?.originName
        binding.tvDur.setOnClickListener {
            scrollToDurSource()
        }
        binding.ivTop.setOnClickListener {
            binding.recyclerView.scrollToPosition(0)
        }
        binding.ivBottom.setOnClickListener {
            binding.recyclerView.scrollToPosition(adapter.itemCount - 1)
        }
    }

    private fun initLiveData() {
        viewModel.searchStateData.observe(viewLifecycleOwner) {
            binding.refreshProgressBar.isAutoLoading = it
            if (it) {
                startStopMenuItem?.let { item ->
                    item.setIcon(R.drawable.ic_stop_black_24dp)
                    item.setTitle(R.string.stop)
                }
            } else {
                startStopMenuItem?.let { item ->
                    item.setIcon(R.drawable.ic_refresh_black_24dp)
                    item.setTitle(R.string.refresh)
                }
            }
            binding.toolBar.menu.applyTint(requireContext())
        }
        lifecycleScope.launch {
            lifecycle.currentStateFlow.first { it.isAtLeast(STARTED) }
            viewModel.searchDataFlow.conflate().collect {
                adapter.setItems(it)
                delay(1000)
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(STARTED) {
                viewModel.changeSourceProgress
                    .drop(1)
                    .collect { (count, name) ->
                        binding.tvDur.text =
                            getString(
                                R.string.change_source_progress,
                                adapter.itemCount,
                                count,
                                viewModel.totalSourceCount,
                                name,
                            )
                        delay(500)
                    }
            }
        }

        lifecycleScope.launch {
            appDb.bookSourceDao.flowEnabledGroups().conflate().collect {
                groups.clear()
                groups.addAll(it)
                upGroupMenu()
            }
        }
    }

    private val startStopMenuItem: MenuItem?
        get() = binding.toolBar.menu.findItem(R.id.menu_start_stop)

    override fun onMenuItemClick(item: MenuItem?): Boolean {
        when (item?.itemId) {
            R.id.menu_check_author -> {
                AppConfig.changeSourceCheckAuthor = !item.isChecked
                item.isChecked = !item.isChecked
                viewModel.refresh()
            }

            R.id.menu_load_info -> {
                AppConfig.changeSourceLoadInfo = !item.isChecked
                item.isChecked = !item.isChecked
            }

            R.id.menu_load_toc -> {
                AppConfig.changeSourceLoadToc = !item.isChecked
                item.isChecked = !item.isChecked
            }

            R.id.menu_load_word_count -> {
                AppConfig.changeSourceLoadWordCount = !item.isChecked
                item.isChecked = !item.isChecked
                viewModel.onLoadWordCountChecked(item.isChecked)
            }

            R.id.menu_show_score -> {
                AppConfig.changeSourceShowScore = !item.isChecked
                item.isChecked = !item.isChecked
                adapter.notifyItemRangeChanged(0, adapter.itemCount)
            }

            R.id.menu_start_stop -> viewModel.startOrStopSearch()
            R.id.menu_source_manage -> startActivity<BookSourceActivity>()
            R.id.menu_close -> dismissAllowingStateLoss()
            R.id.menu_refresh_list -> viewModel.startRefreshList()
            else -> if (item?.groupId == R.id.source_group) {
                val groupTitle = item.title.toString()
                if (groupTitle == getString(R.string.all_source)) {
                    selectedGroups.clear()
                } else if (!selectedGroups.remove(groupTitle)) {
                    selectedGroups.add(groupTitle)
                }
                applyScope()
            }
        }
        return false
    }

    private fun scrollToDurSource() {
        adapter.getItems().forEachIndexed { index, searchBook ->
            if (searchBook.bookUrl == oldBookUrl) {
                (binding.recyclerView.layoutManager as LinearLayoutManager)
                    .scrollToPositionWithOffset(index, 60.dpToPx())
                return
            }
        }
    }

    override fun changeTo(searchBook: SearchBook) {
        val oldBook = callBack?.oldBook
        val oldBookType = oldBook?.type ?: 0
        // §166：点其它书源不再只问「是否确认换源」，一律给两个动作：
        // 新增一本（用所选源单独建一本入书架，当前这本不动）/ 替换本书（原换源行为）。
        // 类型或格式不一致时先给一行差异提示；不放「取消」按钮，点空白处或返回键关闭。
        val mismatchHint = if (oldBook == null || searchBook.sameBookTypeLocal(oldBookType)) {
            null
        } else {
            getString(
                R.string.change_source_kind_mismatch,
                bookKindLabel(oldBookType, oldBook?.name),
                bookKindLabel(searchBook.type, searchBook.name),
            )
        }
        alert(
            title = getString(R.string.change_source_action),
            message = mismatchHint,
        ) {
            setCancelable(true)
            negativeButton(getString(R.string.change_source_add_new)) {
                addAsNewBook(searchBook)
            }
            positiveButton(getString(R.string.change_source_replace)) {
                changeSource(searchBook) {
                    dismissAllowingStateLoss()
                }
            }
        }
    }

    /** 书类型/本地格式的可读描述，仅用于换源时的差异提示 */
    private fun bookKindLabel(type: Int, name: String?): String {
        val kind = when {
            type and BookType.audio != 0 -> getString(R.string.book_kind_audio)
            type and BookType.video != 0 -> getString(R.string.book_kind_video)
            type and BookType.image != 0 -> getString(R.string.book_kind_image)
            type and BookType.webFile != 0 -> getString(R.string.book_kind_file)
            else -> getString(R.string.book_kind_text)
        }
        if (type and BookType.local == 0) return kind
        val ext = name?.substringAfterLast('.', "")?.uppercase().orEmpty()
        return if (ext.length in 1..5) {
            getString(R.string.book_kind_local, "$kind($ext)")
        } else {
            getString(R.string.book_kind_local, kind)
        }
    }

    /**
     * 用所选书源另建一本（不覆盖当前这本）。
     *
     * 与 [changeSource] 的区别：不调 `callBack.changeTo`（那条路会 migrate 原书、删原书），
     * 而是把新书独立插库。
     *
     * §192/§193：点了「新增一本」就直接执行，不再弹同名同作者的冲突确认；
     * 入库的一定是用户点选的那条候选（书源/地址强制取候选，见 [doAddAsNewBook]）。
     */
    private fun addAsNewBook(searchBook: SearchBook) {
        doAddAsNewBook(searchBook)
    }

    private fun doAddAsNewBook(searchBook: SearchBook) {
        waitDialog.setText(R.string.load_toc)
        waitDialog.show()
        // §198：入库对象一律由用户点选的候选重新构造，**不读**换源预览的 bookMap 缓存
        // （缓存里的对象可能带旧书内容，这是「新增一本=复制旧书」的最大嫌疑）
        val book = searchBook.toBook()
        // §198：只继承分组，自定义封面/简介/标签、允许更新、阅读排版、阅读进度都不带
        copyShelfPrefsTo(callBack?.oldBook, book)
        AppLog.put("换源新增一本：准备入库 name=${book.name} origin=${book.origin} url=${book.bookUrl}",
            null, false)
        // 提前取好文案：下面的 IO 线程里不再碰 Fragment 的 context，避免中途被关掉时报错
        val noSourceMsg = getString(R.string.error_no_source)
        val job = lifecycleScope.launch {
            // 同源同地址已经在书架（bookUrl 是主键，物理上不可能并存两行）：不插、不覆盖，只提示
            val exists = withContext(IO) { appDb.bookDao.getBook(book.bookUrl) != null }
            if (exists) {
                waitDialog.dismiss()
                toastOnUi(R.string.change_source_exists)
                return@launch
            }
            if (book.isWebFile) {
                waitDialog.dismiss()
                insertAddedBook(book, emptyList())
                return@launch
            }
            // §198：目录用候选自己的书源拉，不走换源预览的 tocMap（同样可能命中旧书的目录）
            val toc = withContext(IO) {
                runCatching {
                    val source = appDb.bookSourceDao.getBookSource(book.origin)
                        ?: throw NoStackTraceException(noSourceMsg)
                    if (book.tocUrl.isEmpty()) {
                        WebBook.getBookInfoAwait(source, book)
                    }
                    WebBook.getChapterListAwait(source, book).getOrThrow()
                }
            }
            waitDialog.dismiss()
            toc.onSuccess { chapters ->
                // §198：章节归属钉到新书，绝不挂到旧书那行上
                chapters.forEach { it.bookUrl = book.bookUrl }
                insertAddedBook(book, chapters)
            }.onFailure {
                AppLog.put("换源新增一本：拉目录失败 url=${book.bookUrl}\n$it", it, false)
                toastOnUi(
                    getString(
                        R.string.change_source_add_failed,
                        it.localizedMessage ?: book.name
                    )
                )
            }
        }
        waitDialog.setOnCancelListener { job.cancel() }
    }

    private fun insertAddedBook(book: Book, toc: List<BookChapter>) {
        lifecycleScope.launch {
            withContext(IO) {
                if (toc.isNotEmpty()) {
                    book.latestChapterTitle = toc.last().title
                    book.totalChapterNum = toc.size
                    book.durChapterIndex = 0
                    book.durChapterPos = 0
                    book.durChapterTitle = toc.first().title
                    // §192：按新书算——时间戳取当前时间，书架按 durChapterTime 倒序排，
                    // 因此新书直接落在书架第一本；进度仍是第 1 章。
                    book.durChapterTime = System.currentTimeMillis()
                }
                book.type = resolveAddedBookType(book, toc)
                book.removeType(BookType.updateError, BookType.notShelf)
                // §192：排序也按新书——放到书架最前面（min(order)-1），不沿用旧书的 order
                book.order = runCatching { appDb.bookDao.minOrder - 1 }.getOrDefault(0)
                // BookChapter 对 Book 有外键（bookUrl），必须先把书写进库、再写章节，
                // 两步放在同一事务里，任一步失败整体回滚，避免留下半本书或半套章节
                appDb.runInTransaction {
                    appDb.bookDao.insert(book)
                    if (toc.isNotEmpty()) {
                        appDb.bookChapterDao.insert(*toc.toTypedArray())
                    }
                }
                // §198：入库后回读校验——把「期望的候选」和「库里实际存下的」都记进日志；
                // 万一被别的逻辑改回旧书源，这里就地按候选修正一次
                val saved = appDb.bookDao.getBook(book.bookUrl)
                if (saved == null) {
                    AppLog.put("换源新增一本：插入后回读为空 url=${book.bookUrl}", null, true)
                } else {
                    AppLog.put(
                        "换源新增一本：入库完成 name=${saved.name} origin=${saved.origin} " +
                            "url=${saved.bookUrl} 期望origin=${book.origin}",
                        null, false
                    )
                    if (saved.origin != book.origin || saved.originName != book.originName) {
                        appDb.bookDao.update(
                            saved.apply {
                                origin = book.origin
                                originName = book.originName
                            }
                        )
                        AppLog.put(
                            "换源新增一本：回读与候选不一致，已按候选修正 origin=${book.origin}",
                            null, true
                        )
                    }
                }
            }
            postEvent(EventBus.BOOKSHELF_REFRESH, "")
            toastOnUi(getString(R.string.change_source_added, book.name))
            dismissAllowingStateLoss()
        }
    }

    /**
     * §192：新书只继承旧书的**分组**（排序另行排到最前），其它一律按新书。
     *
     * 自定义封面/自定义简介/自定义标签不继承；允许更新、阅读排版也不抄，
     * 书名作者/书源/目录 Url 一律用新书自己的。
     */
    private fun copyShelfPrefsTo(oldBook: Book?, book: Book) {
        if (oldBook == null) return
        book.group = oldBook.group
    }

    /**
     * 新增一本时按**实际内容**判定书类型，不跟书源声明的类型走。
     *
     * 目录地址后缀 mp3/m4a/aac/flac/wav/ogg → 音频书；mp4/m3u8/mkv/flv/avi/ts → 视频书；
     * 其余 → 小说书；一个后缀都认不出（地址没有扩展名）时退回书源声明的类型兜底。
     * 只换「内容类型位」，本地/网页文件/压缩包等标记位原样保留；分组是内置类型分组按 type 自动筛，
     * 不需要写 book.group。
     */
    private fun resolveAddedBookType(book: Book, toc: List<BookChapter>): Int {
        val kindMask = BookType.text or BookType.audio or BookType.video or BookType.image
        if (book.isWebFile || book.type and BookType.local != 0) return book.type
        val otherBits = book.type and kindMask.inv()
        val suffixes = toc.asSequence()
            .map { it.url.substringBefore('#').substringBefore('?').substringAfterLast('.', "") }
            .map { it.lowercase() }
            .filter { it.length in 1..5 }
            .toSet()
        val isAudioUrl = suffixes.any { it in AUDIO_SUFFIXES }
        val isVideoUrl = suffixes.any { it in VIDEO_SUFFIXES }
        val kind = when {
            isVideoUrl -> BookType.video
            isAudioUrl -> BookType.audio
            suffixes.isEmpty() || (!book.isAudio && !book.isVideo) -> BookType.text
            // 能抓到目录、但地址没有可识别后缀：认不出实际类型，退回书源声明的音视频类型
            else -> book.type and kindMask
        }
        return otherBits or kind
    }

    override val oldBookUrl: String?
        get() = callBack?.oldBook?.bookUrl

    override fun topSource(searchBook: SearchBook) {
        viewModel.topSource(searchBook)
    }

    override fun bottomSource(searchBook: SearchBook) {
        viewModel.bottomSource(searchBook)
    }

    override fun editSource(searchBook: SearchBook) {
        editSourceResult.launch {
            putExtra("sourceUrl", searchBook.origin)
        }
    }

    override fun disableSource(searchBook: SearchBook) {
        viewModel.disableSource(searchBook)
    }

    override fun deleteSource(searchBook: SearchBook) {
        viewModel.del(searchBook)
        if (oldBookUrl == searchBook.bookUrl) {
            viewModel.autoChangeSource(callBack?.oldBook?.type) { book, toc, source ->
                callBack?.changeTo(source, book, toc)
            }
        }
    }

    override fun setBookScore(searchBook: SearchBook, score: Int) {
        viewModel.setBookScore(searchBook, score)
    }

    override fun getBookScore(searchBook: SearchBook): Int = viewModel.getBookScore(searchBook)

    private fun changeSource(searchBook: SearchBook, onSuccess: (() -> Unit)? = null) {
        waitDialog.setText(R.string.load_toc)
        waitDialog.show()
        val book = viewModel.bookMap[searchBook.primaryStr()] ?: searchBook.toBook()
        if (book.isWebFile) { // 文件类书源不解析目录
            val source = appDb.bookSourceDao.getBookSource(book.origin)
            if (source == null) {
                AppLog.put("书源不存在", null, true)
                return
            }
            waitDialog.dismiss()
            callBack?.changeTo(source, book, emptyList())
            onSuccess?.invoke()
            return
        }
        val coroutine = viewModel.getToc(book, { toc, source ->
            waitDialog.dismiss()
            callBack?.changeTo(source, book, toc)
            onSuccess?.invoke()
        }, {
            waitDialog.dismiss()
            AppLog.put("换源获取目录出错\n$it", it, true)
        })
        waitDialog.setOnCancelListener {
            coroutine.cancel()
        }
    }

    /**
     * 应用当前勾选的分组：写回搜索范围，并按新范围重新搜索
     */
    private fun applyScope() {
        if (selectedGroups.isEmpty()) {
            AppConfig.searchScope = ""
            AppConfig.searchGroup = ""
        } else {
            AppConfig.searchScope = selectedGroups.joinToString(",")
            AppConfig.searchGroup = if (selectedGroups.size == 1) selectedGroups.first() else ""
        }
        syncGroupMenuChecked()
        lifecycleScope.launch(IO) {
            viewModel.stopSearch()
            viewModel.startSearch()
        }
    }

    /**
     * 只同步勾选状态，不重建菜单（避免菜单展开时被修改）
     */
    private fun syncGroupMenuChecked() {
        binding.toolBar.menu.findItem(R.id.menu_group)?.subMenu?.let { menu ->
            for (i in 0 until menu.size()) {
                val menuItem = menu.getItem(i)
                if (menuItem.groupId != R.id.source_group) continue
                val groupTitle = menuItem.title?.toString() ?: continue
                menuItem.isChecked = if (groupTitle == getString(R.string.all_source)) {
                    selectedGroups.isEmpty()
                } else {
                    selectedGroups.contains(groupTitle)
                }
            }
        }
        upGroupMenuName()
    }

    /**
     * 更新分组菜单（多选，勾选状态与搜索页搜索范围保持同步）
     */
    private fun upGroupMenu() {
        binding.toolBar.menu.findItem(R.id.menu_group)?.run {
            subMenu?.transaction { menu ->
                val scope = SearchScope(AppConfig.searchScope)
                val scopeNames = scope.displayNames
                menu.removeGroup(R.id.source_group)
                val allItem = menu.add(R.id.source_group, Menu.NONE, Menu.NONE, R.string.all_source)
                selectedGroups.clear()
                val customItem = if (scope.isSource()) {
                    // 搜索页按"具体书源"搜索时，如实显示这批书源的数量，
                    // 不再假装勾着"全部书源"（否则用户会以为换源范围被放大了）
                    menu.add(
                        R.id.source_group,
                        Menu.NONE,
                        Menu.NONE,
                        getString(R.string.custom_source_scope, scopeNames.size).eInkGrayscale(),
                    )?.apply {
                        isChecked = true
                        isEnabled = false
                    }
                } else null
                groups.forEach { group ->
                    // 分组名是用户自定义的（可能带表情符号），框架自开的菜单窗口挂不了整层灰阶（§7.10）；
                    // 勾选仍按 String 比较，别拿菜单标题比
                    menu.add(R.id.source_group, Menu.NONE, Menu.NONE, group.eInkGrayscale())?.let {
                        if (scopeNames.contains(group)) {
                            it.isChecked = true
                            selectedGroups.add(group)
                        }
                    }
                }
                // 多选：第三参数 false
                menu.setGroupCheckable(R.id.source_group, true, false)
                when {
                    customItem != null -> {
                        allItem.isChecked = false
                        title = getString(R.string.custom_source_scope, scopeNames.size)
                    }
                    selectedGroups.isEmpty() -> {
                        allItem.isChecked = true
                        title = getString(R.string.group)
                    }
                    else -> title = getString(R.string.group) + "(" + selectedGroups.size + ")"
                }
            }
        }
    }

    /**
     * 更新分组菜单名
     */
    private fun upGroupMenuName() {
        val menuGroup = binding.toolBar.menu.findItem(R.id.menu_group)
        menuGroup?.title = if (selectedGroups.isEmpty()) {
            getString(R.string.group)
        } else {
            getString(R.string.group) + "(" + selectedGroups.size + ")"
        }
    }

    override fun observeLiveBus() {
        observeEvent<String>(EventBus.SOURCE_CHANGED) {
            adapter.notifyItemRangeChanged(
                0,
                adapter.itemCount,
                bundleOf(Pair("upCurSource", oldBookUrl)),
            )
        }
    }

    interface CallBack {
        val oldBook: Book?
        fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>)
    }
}
