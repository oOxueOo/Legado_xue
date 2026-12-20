package io.legado.app.help.book

import io.legado.app.data.entities.Book
import android.graphics.BitmapFactory
import android.net.Uri
import android.content.Context
import io.legado.app.help.http.addHeaders
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.source.SourceHelp
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.ui.main.bookshelf.compose.ShelfCoverAspect
import io.legado.app.ui.widget.components.CoverThumbnailCache
import io.legado.app.utils.MD5Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import splitties.init.appCtx
import java.io.File
import java.io.FileOutputStream

/**
 * 书架封面落盘缓存：加入书架后把展示封面（原始封面 / 自定义封面）复制到 app 私有目录，
 * 同时记录真实宽高比。之后书架只读本地文件，不再每次打开重新联网拉取、重新量比例。
 * 换源 / 单独换封面 / 移出书架时同步清理旧副本与缩略图。
 */
object ShelfCoverStore {
    private const val PREFS = "shelf_cover_assets_v1"
    private const val KEY_INDEX = "index"
    private const val KEY_ASPECT_VERSION = "aspect_version"
    private const val ASPECT_VERSION = 2
    private const val MIN_ASPECT = 0.45f
    private const val MAX_ASPECT = 2.2f

    private val prefs by lazy { appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val items = HashMap<String, Entry>()
    private val inFlight = HashMap<String, kotlinx.coroutines.CompletableDeferred<Entry?>>()
    private var loaded = false

    data class Entry(
        val source: String = "",
        val file: String = "",
        val aspect: Float = 0f,
        val updatedAt: Long = 0L,
    )

    private val coverDir: File
        get() = File(appCtx.filesDir, "shelf_assets/covers").apply { mkdirs() }

    @Synchronized
    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        runCatching {
            val raw = prefs.getString(KEY_INDEX, null) ?: return
            val obj = JSONObject(raw)
            obj.keys().forEach { key ->
                val o = obj.optJSONObject(key) ?: return@forEach
                val entry = Entry(
                    source = o.optString("source"),
                    file = o.optString("file"),
                    aspect = o.optDouble("aspect", 0.0).toFloat(),
                    updatedAt = o.optLong("updatedAt", 0L),
                )
                if (entry.file.isNotEmpty()) items[key] = entry
            }
            // X1.7.0 可能把默认占位图的 2:3 写进比例：升级后一次性作废比例字段，
            // 封面文件本身保留，由本地文件头重新测量或真实封面回调补回。
            if (prefs.getInt(KEY_ASPECT_VERSION, 1) < ASPECT_VERSION) {
                items.keys.toList().forEach { key ->
                    items[key]?.let { items[key] = it.copy(aspect = 0f) }
                }
                persist()
                prefs.edit().putInt(KEY_ASPECT_VERSION, ASPECT_VERSION).apply()
            }
        }
    }

    private fun persist() {
        val obj = JSONObject()
        items.forEach { (key, entry) ->
            obj.put(key, JSONObject().apply {
                put("source", entry.source)
                put("file", entry.file)
                put("aspect", entry.aspect.toDouble())
                put("updatedAt", entry.updatedAt)
            })
        }
        prefs.edit().putString(KEY_INDEX, obj.toString()).apply()
    }

    /**
     * 返回该书可用于展示的本地封面：缓存版本与当前展示封面一致且文件还在时用本地文件，
     * 否则返回原始地址，交给封面组件联网加载，同时由 [ensureCached] 更新落盘副本。
     */
    fun displayCover(bookUrl: String?, source: String?): String? {
        if (bookUrl.isNullOrBlank() || source.isNullOrBlank()) return source
        ensureLoaded()
        val entry = synchronized(items) { items[bookUrl] } ?: return source
        if (entry.source != source) return source
        return entry.file.takeIf { File(it).isFile } ?: source
    }

    fun displayCover(book: Book): String? {
        val source = book.customCoverUrl?.takeIf { it.isNotBlank() } ?: book.coverUrl
        return displayCover(book.bookUrl, source)
    }

    fun cachedAspect(bookUrl: String?, source: String?): Float? {
        if (bookUrl.isNullOrBlank() || source.isNullOrBlank()) return null
        ensureLoaded()
        val entry = synchronized(items) { items[bookUrl] } ?: return null
        return if (entry.source == source) entry.aspect.takeIf { it > 0f } else null
    }

    /** AppBookCover 解码后回报比例：补写进索引，下次启动占位高度直接准确 */
    fun recordAspect(bookUrl: String?, source: String?, aspect: Float) {
        if (bookUrl.isNullOrBlank() || source.isNullOrBlank() || aspect <= 0f) return
        ensureLoaded()
        val clamped = aspect.coerceIn(MIN_ASPECT, MAX_ASPECT)
        synchronized(items) {
            val old = items[bookUrl] ?: return@synchronized
            if (old.source != source) return@synchronized
            items[bookUrl] = old.copy(aspect = clamped)
            persist()
        }
    }

    suspend fun ensureCached(bookUrl: String?, source: String?, origin: String?) {
        if (bookUrl.isNullOrBlank() || source.isNullOrBlank()) return
        // 已是私有缓存目录内的文件：只登记比例，不再复制
        if (isOwnFile(source)) {
            ensureIndexed(bookUrl, source)
            return
        }
        ensureLoaded()
        val current = synchronized(items) { items[bookUrl] }
        if (current != null && current.source == source && File(current.file).isFile) {
            healMissingAspect(bookUrl, source, current.file)
            return
        }
        val (deferred, owner) = synchronized(inFlight) {
            val existing = inFlight[bookUrl]
            if (existing != null) {
                existing to false
            } else {
                val created = kotlinx.coroutines.CompletableDeferred<Entry?>()
                inFlight[bookUrl] = created
                created to true
            }
        }
        if (!owner) {
            deferred.await()
            return
        }
        val result = runCatching { downloadAndStore(bookUrl, source, origin) }.getOrNull()
        if (result != null) {
            val oldFile = synchronized(items) {
                val old = items[bookUrl]?.file
                items[bookUrl] = result
                persist()
                old
            }
            if (oldFile != null && oldFile != result.file) {
                runCatching { File(oldFile).delete() }
                CoverThumbnailCache.evictPath(oldFile)
            }
            CoverThumbnailCache.evictPath(result.file)
            result.aspect.takeIf { it > 0f }?.let { ShelfCoverAspect.put(result.file, it) }
        }
        synchronized(inFlight) { inFlight.remove(bookUrl) }
        deferred.complete(result)
    }

    /** 比例字段被迁移清空时，用已落盘的本地封面文件重新量一次，避免一直按默认 3:4 占位 */
    private suspend fun healMissingAspect(bookUrl: String, source: String, filePath: String) {
        val current = synchronized(items) { items[bookUrl] } ?: return
        if (current.source != source || current.file != filePath || current.aspect > 0f) return
        val measured = withContext(Dispatchers.IO) { measureFile(File(filePath)) } ?: return
        synchronized(items) {
            val latest = items[bookUrl] ?: return@synchronized
            if (latest.source == source && latest.file == filePath && latest.aspect <= 0f) {
                items[bookUrl] = latest.copy(aspect = measured)
                persist()
            }
        }
        ShelfCoverAspect.put(filePath, measured)
    }

    private suspend fun ensureIndexed(bookUrl: String, filePath: String) {
        val file = File(filePath)
        if (!file.isFile) return
        val aspect = withContext(Dispatchers.IO) { measureFile(file) } ?: 0f
        synchronized(items) {
            if (items[bookUrl]?.source == filePath && items[bookUrl]?.file == filePath) return@synchronized
            val old = items[bookUrl]?.file
            items[bookUrl] = Entry(filePath, filePath, aspect, System.currentTimeMillis())
            persist()
            if (old != null && old != filePath) runCatching { File(old).delete() }
        }
        if (aspect > 0f) ShelfCoverAspect.put(filePath, aspect)
    }

    private suspend fun downloadAndStore(bookUrl: String, source: String, origin: String?): Entry? {
        val bytes: ByteArray = withContext(Dispatchers.IO) {
            val uri = Uri.parse(source)
            when (uri.scheme?.lowercase()) {
                "content" -> appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                "file" -> File(uri.path ?: return@withContext null).takeIf { it.isFile }?.readBytes()
                null, "" -> File(source).takeIf { it.isFile }?.readBytes()
                "http", "https" -> downloadNetwork(source, origin)
                else -> null
            }
        } ?: return null
        if (bytes.isEmpty() || bytes.size > 16 * 1024 * 1024) return null
        val aspect = measureBytes(bytes)
        val file = File(coverDir, "${MD5Utils.md5Encode(bookUrl)}.cover")
        withContext(Dispatchers.IO) {
            val tmp = File(coverDir, "${file.name}.tmp")
            FileOutputStream(tmp).use { it.write(bytes) }
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
        return Entry(source = source, file = file.absolutePath, aspect = aspect, updatedAt = System.currentTimeMillis())
    }

    private suspend fun downloadNetwork(url: String, origin: String?): ByteArray? {
        return runCatching {
            val sourceObj = origin?.let { SourceHelp.getSource(it) }
            val analyzed = AnalyzeUrl(url, source = sourceObj).getGlideUrl()
            val requestBuilder = Request.Builder().url(analyzed.toStringUrl())
            requestBuilder.addHeaders(analyzed.headers)
            val request = requestBuilder.build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                if (body.contentLength() > 16 * 1024 * 1024) return null
                body.bytes()
            }
        }.getOrNull()
    }

    private fun isOwnFile(path: String): Boolean =
        runCatching { File(path).canonicalPath.startsWith(coverDir.canonicalPath) }.getOrDefault(false)

    private fun measureBytes(bytes: ByteArray): Float {
        val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opt)
        if (opt.outWidth <= 0 || opt.outHeight <= 0) return 0f
        return (opt.outWidth.toFloat() / opt.outHeight).coerceIn(MIN_ASPECT, MAX_ASPECT)
    }

    private fun measureFile(file: File): Float? {
        val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opt)
        if (opt.outWidth <= 0 || opt.outHeight <= 0) return null
        return (opt.outWidth.toFloat() / opt.outHeight).coerceIn(MIN_ASPECT, MAX_ASPECT)
    }

    /** 移出书架 / 换源：删掉旧书专属封面副本、比例记录与缩略图目录 */
    fun evict(bookUrl: String?) {
        if (bookUrl.isNullOrBlank()) return
        ensureLoaded()
        val oldFile = synchronized(items) {
            val old = items.remove(bookUrl)?.file
            if (old != null) persist()
            old
        }
        if (oldFile != null) {
            runCatching { File(oldFile).delete() }
            CoverThumbnailCache.evictPath(oldFile)
            ShelfCoverAspect.remove(oldFile)
        }
        inFlight[bookUrl]?.let { runCatching { it.cancel() } }
        inFlight.remove(bookUrl)
    }

    /** 单独换封面：新封面缓存成功后再删旧副本；换封面失败时保留旧封面 */
    suspend fun refreshCover(bookUrl: String?, oldSource: String?, newSource: String?, origin: String?) {
        if (bookUrl.isNullOrBlank() || newSource.isNullOrBlank()) return
        ensureLoaded()
        val old = synchronized(items) { items[bookUrl] }
        ensureCached(bookUrl, newSource, origin)
        val updated = synchronized(items) { items[bookUrl] }
        if (updated != null && updated.source == newSource) {
            if (old != null && old.file != updated.file) {
                runCatching { File(old.file).delete() }
                CoverThumbnailCache.evictPath(old.file)
                ShelfCoverAspect.remove(old.file)
            }
        }
    }

    /** 批量预热（书架重建后调用）：顺序执行避免同时拉爆网络与解码 */
    suspend fun prefetch(books: List<Book>) {
        books.forEach { book ->
            val source = book.customCoverUrl?.takeIf { it.isNotBlank() } ?: book.coverUrl
            ensureCached(book.bookUrl, source, book.origin)
        }
    }
}
