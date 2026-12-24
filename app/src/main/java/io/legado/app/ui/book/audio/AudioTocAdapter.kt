package io.legado.app.ui.book.audio

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.data.entities.BookChapter
import io.legado.app.lib.theme.accentColor

/**
 * 播放页左滑目录的列表：只显示章节名，当前播放章节用强调色加粗标出。
 * 点一行 = 跳到该章（AudioPlay.skipTo），随后由 Activity 把目录滑回播放页。
 */
class AudioTocAdapter(
    private val onClick: (index: Int) -> Unit,
) : RecyclerView.Adapter<AudioTocAdapter.VH>() {

    private val items = ArrayList<BookChapter>()
    private var currentIndex = -1

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<BookChapter>, current: Int) {
        items.clear()
        items.addAll(list)
        currentIndex = current
        notifyDataSetChanged()
    }

    fun updateCurrent(current: Int) {
        val old = currentIndex
        currentIndex = current
        if (old >= 0 && old < items.size) notifyItemChanged(old)
        if (current in items.indices) notifyItemChanged(current)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_audio_toc, parent, false)
        return VH(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position], position == currentIndex)
    }

    inner class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val title: TextView = itemView as TextView

        fun bind(chapter: BookChapter, current: Boolean) {
            val context = itemView.context
            title.text = chapter.title
            if (current) {
                title.setTextColor(context.accentColor)
                title.paint.isFakeBoldText = true
            } else {
                title.setTextColor(ContextCompat.getColor(context, R.color.primaryText))
                title.paint.isFakeBoldText = false
            }
            title.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onClick(position)
            }
        }
    }
}