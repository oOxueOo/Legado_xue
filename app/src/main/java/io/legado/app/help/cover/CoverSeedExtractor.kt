package io.legado.app.help.cover

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.sqrt

/**
 * 封面取色（§178）：详情页与播放页共用这一套。
 *
 * 之前两页各写一套——详情页取「面积最大的色块」，播放页取「全图平均色」。平均色会把互补色
 * 互相抵消（蓝色封面能取成灰），而且同一本书在两页的色系对不上。这里统一成：
 *
 * 1. 缩略图按 RGB 分桶（步长 16）统计；
 * 2. 过滤近白（V>0.95）、近黑（V<0.15）、无彩（S<0.10）的桶；
 * 3. 打分 `sqrt(面积) × (0.3 + 彩度) × 明度权重`，明度权重在 V 0.40~0.80 满档，越靠两端越低；
 * 4. 取最高分桶的平均色。
 *
 * 只负责「从封面里认哪个颜色」，**明暗用法各页自己定**：详情页拿去做浅底，播放页拿去做遮罩。
 */
object CoverSeedExtractor {

    /** RGB 分桶步长 */
    private const val BUCKET_STEP = 16

    /** 每个方向最多取多少个采样点 */
    private const val MAX_SAMPLES = 48

    /**
     * @return 封面主色；整张图都过不了过滤条件时返回 null（调用方自己退回强调色/兜底色）
     */
    fun seedOf(bmp: Bitmap): Int? {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return null
        val stepX = maxOf(1, w / MAX_SAMPLES)
        val stepY = maxOf(1, h / MAX_SAMPLES)
        val hsv = FloatArray(3)
        // key -> [个数, r 总和, g 总和, b 总和]
        val buckets = HashMap<Int, LongArray>()
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val color = bmp.getPixel(x, y)
                Color.colorToHSV(color, hsv)
                val s = hsv[1]
                val v = hsv[2]
                if (v in 0.15f..0.95f && s >= 0.10f) {
                    val r = Color.red(color)
                    val g = Color.green(color)
                    val b = Color.blue(color)
                    val key = (r / BUCKET_STEP shl 8) or (g / BUCKET_STEP shl 4) or (b / BUCKET_STEP)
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
        if (buckets.isEmpty()) return null
        val bucketHsv = FloatArray(3)
        var bestScore = 0.0
        var bestR = 0
        var bestG = 0
        var bestB = 0
        buckets.values.forEach { acc ->
            val count = acc[0].coerceAtLeast(1)
            val r = (acc[1] / count).toInt()
            val g = (acc[2] / count).toInt()
            val b = (acc[3] / count).toInt()
            Color.colorToHSV(Color.rgb(r, g, b), bucketHsv)
            val weight = luminanceWeight(bucketHsv[2])
            val score = sqrt(count.toDouble()) * (0.3 + bucketHsv[1]) * weight
            if (score > bestScore) {
                bestScore = score
                bestR = r
                bestG = g
                bestB = b
            }
        }
        if (bestScore <= 0.0) return null
        return Color.rgb(bestR, bestG, bestB)
    }

    /** 明度权重：V 0.40~0.80 满档（1.0），越靠近两端越低（最低 0.35） */
    private fun luminanceWeight(v: Float): Double = when {
        v < 0.40f -> 0.35 + (v - 0.15f).coerceAtLeast(0f) / 0.25f * 0.65
        v > 0.80f -> 0.35 + (0.95f - v).coerceAtLeast(0f) / 0.15f * 0.65
        else -> 1.0
    }.coerceIn(0.35, 1.0)
}