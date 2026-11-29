package io.legado.app.ui.main.readrecord

import android.os.Bundle
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseFragment
import io.legado.app.data.appDb
import io.legado.app.ui.book.readRecord.ReadRecordScreen
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.viewbindingdelegate.viewBinding
import io.legado.app.databinding.FragmentReadRecordBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 主界面「记录」页。
 *
 * 内容直接复用阅读记录的 Compose 页面（[ReadRecordScreen]）：作为底栏 Tab 时去掉返回箭头，
 * 并把底栏占位高度作为额外底部内边距下发，避免列表最后一行被底栏压住。
 */
class ReadRecordFragment() : BaseFragment(R.layout.fragment_read_record), MainFragmentInterface {

    constructor(position: Int) : this() {
        val bundle = Bundle()
        bundle.putInt("position", position)
        arguments = bundle
    }

    override val position: Int? get() = arguments?.getInt("position")

    private val binding by viewBinding(FragmentReadRecordBinding::bind)

    /** 底栏占用的高度（px），由 MainActivity 下发 */
    private var bottomPaddingPx by mutableIntStateOf(0)

    /** 每次页面重新可见加一，让记录页重查一次时间线，能看到刚记下的新记录 */
    private var refreshToken by mutableIntStateOf(0)
    private var firstResume = true

    override fun onResume() {
        super.onResume()
        if (firstResume) {
            firstResume = false
            return
        }
        refreshToken++
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        bottomPaddingPx = (activity as? MainActivity)?.mainContentBottomPadding() ?: 0
        binding.composeReadRecord.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
        )
        binding.composeReadRecord.setContent {
            LegadoTheme {
                val density = LocalDensity.current
                ReadRecordScreen(
                    onBackClick = {},
                    showBackIcon = false,
                    extraBottomPadding = with(density) { bottomPaddingPx.toDp() },
                    onBookClick = ::openBook,
                    refreshToken = refreshToken
                )
            }
        }
    }

    override fun updateMainBottomPadding(bottomPadding: Int) {
        bottomPaddingPx = bottomPadding
    }

    /** 点记录回到那本书；书不在库里就退回按书名搜索 */
    private fun openBook(bookName: String, bookAuthor: String) {
        val context = context ?: return
        lifecycleScope.launch {
            val book = withContext(Dispatchers.IO) {
                appDb.bookDao.findByNameAndAuthor(bookName, bookAuthor).first()
                    ?: appDb.bookDao.findByName(bookName).firstOrNull()
            }
            if (book == null) {
                SearchActivity.start(context, bookName)
            } else {
                context.startActivityForBook(book)
            }
        }
    }
}
