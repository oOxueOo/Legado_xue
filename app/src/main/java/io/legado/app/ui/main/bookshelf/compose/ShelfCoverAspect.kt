package io.legado.app.ui.main.bookshelf.compose

import android.content.Context
import org.json.JSONObject
import splitties.init.appCtx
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
    private val cache = LruCache<String, Float>(800)
    // v1 记录过默认占位图（2:3）回调写入的错误比例，升级后换新键一次性清掉，按本地封面重测
    private val prefs by lazy {
        appCtx.getSharedPreferences("shelf_cover_aspect_v2", Context.MODE_PRIVATE)
    }
    private var persistedLoaded = false

    private fun ensureLoaded() {
        if (persistedLoaded) return
        persistedLoaded = true
        runCatching {
            val raw = prefs.getString("aspects", null) ?: return
            val obj = JSONObject(raw)
            obj.keys().forEach { key ->
                val value = obj.optDouble(key, 0.0).toFloat()
                if (value > 0f) {
                    val clamped = clamp(value)
                    cacheMap[key] = clamped
                    cache.put(key, clamped)
                }
            }
        }
    }

    private fun persist() {
        runCatching {
            val obj = JSONObject()
            cacheMap.forEach { (k, v) -> obj.put(k, v.toDouble()) }
            prefs.edit().putString("aspects", obj.toString()).apply()
        }
    }
    private val cacheMap = java.util.concurrent.ConcurrentHashMap<String, Float>()

    /** 已经量过/解码回报过的比例；没量过返回 null，调用方先用默认值占位 */
    fun cached(path: String?): Float? {
        if (path.isNullOrBlank()) return null
        ensureLoaded()
        cacheMap[path]?.let { return it }
        return cache.get(path)
    }

    /**
     * 本地已有封面文件时直接从文件头量比例（后台线程调用）。首次升级清空 v1 错误缓存后，
     * 书架构建期先调用它把本地封面比例补回来，首帧就按真实比例占位，不再先 3:4 后改高度。
     */
    fun warmLocal(path: String?): Float? {
        if (path.isNullOrBlank()) return null
        cached(path)?.let { return it }
        val uri = Uri.parse(path)
        val file = when (uri.scheme?.lowercase()) {
            null, "" -> File(path)
            "file" -> uri.path?.let(::File)
            else -> null
        } ?: return null
        if (!file.isFile) return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(file.absolutePath, options) }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        val measured = clamp(options.outWidth.toFloat() / options.outHeight)
        put(path, measured)
        return measured
    }

    /** 写入比例并持久化：下次打开/滚动回屏直接按准确比例占位，不先 3:4 再改高度 */
    fun put(path: String?, aspect: Float) {
        if (path.isNullOrBlank() || aspect <= 0f) return
        ensureLoaded()
        val clamped = clamp(aspect)
        if (cacheMap[path] == clamped) return
        cacheMap[path] = clamped
        cache.put(path, clamped)
        persist()
    }

    fun remove(path: String?) {
        if (path.isNullOrBlank()) return
        ensureLoaded()
        if (cacheMap.remove(path) != null) {
            cache.remove(path)
            persist()
        }
    }

    /** 读封面真实比例：主线程不要调，内部已切到 IO */
    suspend fun load(context: Context, path: String?): Float {
        if (path.isNullOrBlank()) return DEFAULT_ASPECT
        cached(path)?.let { return it }
        val measured = withContext(Dispatchers.IO) { measure(context, path) }
        // 只缓存量对了的结果：网络封面首帧还没落地时读不到尺寸，下次组合再读一遍
        measured?.let { put(path, it) }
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
