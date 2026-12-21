package io.legado.app.ui.book.audio.config

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.databinding.DialogAudioSkipCreditsBinding
import io.legado.app.utils.setLayout
import io.legado.app.utils.viewbindingdelegate.viewBinding
import io.legado.app.data.entities.Book
import java.lang.ref.WeakReference
import android.content.Context
import android.content.DialogInterface

class AudioSkipCredits : BaseDialogFragment(R.layout.dialog_audio_skip_credits) {
    private val binding by viewBinding(DialogAudioSkipCreditsBinding::bind)

    companion object {
        private var bookRef: WeakReference<Book>? = null

        fun newInstance(book: Book): AudioSkipCredits {
            return AudioSkipCredits().apply {
                bookRef = WeakReference(book)
            }
        }
    }

    private val book: Book by lazy {
        bookRef?.get() ?: throw IllegalStateException("Book reference lost")
    }
 
    override fun dialogPanelColor(context: Context): Int = 0xFF1C1814.toInt()

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        // 播放页弹窗固定深棕暖金配色，不跟随主题（外壳圆角仍走统一 24dp）
        val cream = 0xFFF7F2E8.toInt()
        val gold = 0xFFDDA96E.toInt()
        view.setBackgroundColor(0xFF1C1814.toInt())
        binding.tvSkipTitle.setTextColor(gold)
        binding.openCredits.setFixedDarkColors(cream, gold)
        binding.closeCredits.setFixedDarkColors(cream, gold)
        initData()
        initView()
    }
    
    override fun onStart() {
        super.onStart()
        dialog?.window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun initData() {
        binding.run {
            // 初始设置片头片尾（单位：秒）
            openCredits.progress = book.getOpenCredits()
            closeCredits.progress = book.getCloseCredits()
        }
    }

    private fun initView() {
        binding.run {
            // 设定值
            openCredits.onChanged = {
                book.setOpenCredits(it)
            }
            closeCredits.onChanged = {
                book.setCloseCredits(it)
            }
        }
    }
    
    override fun onDismiss(dialog: DialogInterface) {
        //保存设定
        super.onDismiss(dialog)
        book.save()
    }
}