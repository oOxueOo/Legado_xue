package io.legado.app.ui.main.bookshelf.compose

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * 错落书架用的封面宽高比（宽 / 高，如 3:4 竖封面 = 0.75）。
 *
 * 只读图片文件头（`inJustDecodeBounds`），不整图解码；结果按路径缓存，滚动时不重复读盘。
 * 读不到（网络图 / 解码失败）时回退 3:4，天然满足极窄、极宽封面把卡片压扁的情况：
 * 比例会被夹到 [MIN_ASPECT]..[MAX_ASPECT]，避免单本异形封面把一列拉得过高或过低。
 */
object ShelfCoverAspect {

    /** 竖版小说封面比例，也是读不到尺寸时的占位比例 */
    const val DEFAULT_ASPECT = 3f / 4f
    private const val MIN_ASPECT = 0.45f
    private const val MAX_ASPECT = 2.2f

    /** 夹到可用区间：单本异形封面（超长条、超宽条）不至于把一列拉得过高或过扁 */
    fun clamp(aspect: Float): Float = aspect.coerceIn(MIN_ASPECT, MAX_ASPECT)

    /** 书架常驻封面数量有限，给个上限避免长期滚动把路径-比例无限攒在内存里 */
    private val cache = LruCache<String, Float>(200)

    /** 已经量过的比例；没量过返回 null，调用方先用默认值占位 */
    fun cached(path: String?): Float? = path?.let { cache.get(it) }

    /** 读封面真实比例：主线程不要调，内部已切到 IO */
    suspend fun load(context: Context, path: String?): Float {
        if (path.isNullOrBlank()) return DEFAULT_ASPECT
        cache[path]?.let { return it }
        val measured = withContext(Dispatchers.IO) { measure(context, path) }
        // 只缓存量对了的结果：网络封面首帧还没落地时读不到尺寸，下次组合再读一遍
        measured?.let { cache.put(path, it) }
        return measured ?: DEFAULT_ASPECT
    }

    private fun measure(context: Context, path: String): Float? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            openStream(context, path)?.use { BitmapFactory.decodeStream(it, null, options) }
        } catch (_: Exception) {
            return null
        }
        // inJustDecodeBounds 时 decodeStream 本身就返回 null，成败只看 outWidth/outHeight
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return clamp(options.outWidth.toFloat() / options.outHeight)
    }

    private fun openStream(context: Context, path: String): InputStream? {
        val uri = Uri.parse(path)
        return when {
            uri.scheme == "content" -> context.contentResolver.openInputStream(uri)
            uri.scheme == "file" -> uri.path?.let { FileInputStream(File(it)) }
            uri.scheme.isNullOrEmpty() -> FileInputStream(File(path))
            // 网络封面尚未落地：先按 3:4 占位，图片解码后不影响点击与滚动
            else -> null
        }
    }
}

/** 组合里读封面比例：先给已知缓存，量到真实比例后触发一次重组 */
@Composable
fun rememberShelfCoverAspect(path: String?): Float {
    val context = LocalContext.current
    var aspect by remember(path) {
        mutableFloatStateOf(ShelfCoverAspect.cached(path) ?: ShelfCoverAspect.DEFAULT_ASPECT)
    }
    LaunchedEffect(path) {
        aspect = ShelfCoverAspect.load(context, path)
    }
    return aspect
}
