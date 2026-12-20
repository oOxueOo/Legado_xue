package io.legado.app.ui.widget.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.unit.IntSize
import io.legado.app.help.config.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 静态封面缩略图缓存（B 方案）。
 *
 * Glide 虽然按控件尺寸 override 降采样，但解码出的位图和控件尺寸并非 1:1（且不同 ROM 的
 * 采样步进不同）；滚动时每一帧仍要做一次非整数倍的 GPU 双线性缩放，细线/文字就会闪。
 * 这里在后台：
 *  1. 先按目标显示尺寸的 2 倍解码拿足信息（见 AppBookCover.loadCoverDrawableOnce）；
 *  2. 用面积平均（box filter）一次性压到目标像素尺寸；
 *  3. 按「封面路径 + 目标尺寸」放进内存 LRU，滚动回来直接复用，绘制时就是 1:1 像素。
 *
 * 仅处理静态 BitmapDrawable；GIF / 动画 WebP 等原样返回，不破坏动图。
 * 竖版/横版等比例变化会使目标尺寸变化，key 不同会自然重新生成；内存有上限，旧尺寸自动淘汰。
 */
internal object CoverThumbnailCache {

    private const val MAX_PIXELS_FOR_BOX_FILTER = 3_000_000L

    private val maxBytes: Int = (Runtime.getRuntime().maxMemory() / 16L)
        .toInt()
        .coerceIn(4 * 1024 * 1024, 32 * 1024 * 1024)

    private val cache = object : LruCache<String, Bitmap>(maxBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)

        // 不主动 recycle：BitmapDrawable 可能仍在 Compose 画布上使用，回收会直接崩；
        // 交给 GC 处理被淘汰的位图即可。
        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) = Unit
    }

    private fun keyOf(path: String, requestSize: IntSize, coverCrop: Boolean): String =
        "$path|${requestSize.width}x${requestSize.height}|${if (coverCrop) "crop" else "fit"}"

    private val thumbRoot: File
        get() = File(appCtx.filesDir, "shelf_assets/thumbs").apply { mkdirs() }

    private fun pathDir(path: String): File = File(thumbRoot, md5(path)).apply { mkdirs() }

    private fun thumbFile(path: String, requestSize: IntSize, coverCrop: Boolean): File =
        File(pathDir(path), "${requestSize.width}x${requestSize.height}_${if (coverCrop) "crop" else "fit"}.png")

    private fun md5(text: String): String = runCatching {
        MessageDigest.getInstance("MD5").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }.getOrDefault(text.hashCode().toString())

    /** 命中缓存时直接返回 1:1 缩略图；高清封面开启时不参与，走原图 + 高质量采样兜底 */
    suspend fun get(context: Context, path: String, requestSize: IntSize, coverCrop: Boolean): Drawable? {
        if (AppConfig.loadCoverHighQuality) return null
        if (requestSize.width <= 0 || requestSize.height <= 0) return null
        val key = keyOf(path, requestSize, coverCrop)
        cache.get(key)?.takeIf { !it.isRecycled }?.let {
            return BitmapDrawable(context.resources, it)
        }
        if (cache.get(key)?.isRecycled == true) cache.remove(key)
        val disk = thumbFile(path, requestSize, coverCrop)
        if (!disk.isFile) return null
        val densityDpi = context.resources.displayMetrics.densityDpi
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeFile(disk.absolutePath)?.also { bm ->
                    bm.setDensity(densityDpi)
                }
            }.getOrNull()
        } ?: run {
            runCatching { disk.delete() }
            return null
        }
        cache.put(key, bitmap)
        return BitmapDrawable(context.resources, bitmap)
    }

    /** 换封面 / 移出书架 / 换源：把该书对应封面生成的缩略图内存与磁盘副本全部删掉 */
    fun evictPath(path: String) {
        if (path.isBlank()) return
        val prefix = "$path|"
        runCatching {
            val snapshot = cache.snapshot()
            snapshot.keys.filter { it.startsWith(prefix) }.forEach { cache.remove(it) }
        }
        runCatching { pathDir(path).deleteRecursively() }
    }

    /**
     * 把刚解码出的 Drawable 变成目标尺寸缩略图。
     * 失败/非静态位图/源图本来就不大于目标尺寸时原样返回，绝不抛异常影响封面显示。
     */
    suspend fun prepare(
        context: Context,
        path: String,
        requestSize: IntSize,
        coverCrop: Boolean,
        loaded: Drawable,
    ): Drawable {
        if (AppConfig.loadCoverHighQuality) return loaded
        if (requestSize.width <= 0 || requestSize.height <= 0) return loaded
        val bitmapDrawable = loaded as? BitmapDrawable ?: return loaded
        val source = bitmapDrawable.bitmap ?: return loaded
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return loaded
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
            return loaded
        }
        val key = keyOf(path, requestSize, coverCrop)
        cache.get(key)?.takeIf { !it.isRecycled }?.let {
            return BitmapDrawable(context.resources, it)
        }
        val densityDpi = context.resources.displayMetrics.densityDpi
        val thumbnail = withContext(Dispatchers.Default) {
            runCatching { boxFilterDownsample(source, requestSize, coverCrop, densityDpi) }.getOrNull()
        } ?: return loaded
        cache.put(key, thumbnail)
        withContext(Dispatchers.IO) {
            runCatching {
                val file = thumbFile(path, requestSize, coverCrop)
                FileOutputStream(file).use { out ->
                    thumbnail.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
        return BitmapDrawable(context.resources, thumbnail)
    }

    /**
     * 面积平均下采样：每个目标像素取对应源区域全部像素的 alpha 加权平均，
     * 避免双线性/最近邻在降采样时丢线、锯齿和高对比边缘闪烁。
     */
    private fun boxFilterDownsample(
        source: Bitmap,
        requestSize: IntSize,
        coverCrop: Boolean,
        densityDpi: Int,
    ): Bitmap? {
        val srcW = source.width
        val srcH = source.height
        // Crop（网格/书架常规封面）按「铺满框」的短边取缩放，输出尺寸不小于实际绘制像素；
        // Fit（音视频横卡 wideFill）按「完整放入框」取缩放，输出正好是绘制尺寸，1:1 不重采样。
        val scale = if (coverCrop) {
            max(
                requestSize.width.toFloat() / srcW,
                requestSize.height.toFloat() / srcH,
            )
        } else {
            min(
                requestSize.width.toFloat() / srcW,
                requestSize.height.toFloat() / srcH,
            )
        }
        // 源图已经不大于目标显示尺寸时无需压缩（继续放大交给 A 的高质量采样）
        if (scale >= 0.999f) return null
        val dstW = max(1, (srcW * scale).roundToInt())
        val dstH = max(1, (srcH * scale).roundToInt())
        if (dstW >= srcW && dstH >= srcH) return null
        if (srcW.toLong() * srcH > MAX_PIXELS_FOR_BOX_FILTER) return null
        // 极端长宽比 + Crop 可能得到很大的输出，超限就回退原图让高质量采样兜底
        if (dstW.toLong() * dstH > MAX_PIXELS_FOR_BOX_FILTER) return null

        val src = IntArray(srcW * srcH)
        source.getPixels(src, 0, srcW, 0, 0, srcW, srcH)
        val dst = IntArray(dstW * dstH)

        // 预计算目标每列/每行覆盖的源区间，避免内层重复除法
        val xStart = IntArray(dstW)
        val xEnd = IntArray(dstW)
        for (dx in 0 until dstW) {
            xStart[dx] = dx * srcW / dstW
            xEnd[dx] = min(srcW, ((dx + 1) * srcW + dstW - 1) / dstW)
        }
        val yStart = IntArray(dstH)
        val yEnd = IntArray(dstH)
        for (dy in 0 until dstH) {
            yStart[dy] = dy * srcH / dstH
            yEnd[dy] = min(srcH, ((dy + 1) * srcH + dstH - 1) / dstH)
        }

        for (dy in 0 until dstH) {
            val ys = yStart[dy]
            val ye = yEnd[dy].coerceAtLeast(ys + 1)
            for (dx in 0 until dstW) {
                val xs = xStart[dx]
                val xe = xEnd[dx].coerceAtLeast(xs + 1)
                var sumA = 0L
                var sumR = 0L
                var sumG = 0L
                var sumB = 0L
                var count = 0
                for (sy in ys until ye) {
                    val row = sy * srcW
                    for (sx in xs until xe) {
                        val c = src[row + sx]
                        val a = (c ushr 24) and 0xFF
                        sumA += a
                        if (a != 0) {
                            sumR += ((c ushr 16) and 0xFF).toLong() * a
                            sumG += ((c ushr 8) and 0xFF).toLong() * a
                            sumB += (c and 0xFF).toLong() * a
                        }
                        count++
                    }
                }
                val out = if (count == 0 || sumA == 0L) {
                    0
                } else {
                    val a = (sumA / count).toInt().coerceIn(0, 255)
                    val r = (sumR / sumA).toInt().coerceIn(0, 255)
                    val g = (sumG / sumA).toInt().coerceIn(0, 255)
                    val b = (sumB / sumA).toInt().coerceIn(0, 255)
                    (a shl 24) or (r shl 16) or (g shl 8) or b
                }
                dst[dy * dstW + dx] = out
            }
        }

        val output = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
        output.setDensity(densityDpi)
        output.setPixels(dst, 0, dstW, 0, 0, dstW, dstH)
        return output
    }
}
