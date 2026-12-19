package io.legado.app.ui.book.audio

import android.util.LruCache

/**
 * 播放页封面真实高宽比缓存（高/宽），照听书X CoverAspectCache 的做法：
 * 切回同一本书时先用上次测到的比例，画框一次到位，不会先方后长抖一下。
 */
object AudioCoverAspect {
    private val cache = LruCache<String, Float>(64)

    fun get(key: String?): Float? = key?.takeIf { it.isNotBlank() }?.let { cache.get(it) }

    fun put(key: String?, ratio: Float) {
        if (!key.isNullOrBlank() && ratio > 0.05f && ratio < 8f) {
            cache.put(key, ratio)
        }
    }
}
