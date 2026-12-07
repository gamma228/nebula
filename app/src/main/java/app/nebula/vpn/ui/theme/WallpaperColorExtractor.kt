package app.nebula.vpn.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * Off-main-thread wallpaper palette extraction & pixel eyedropper utility.
 */
object WallpaperColorExtractor {

    /**
     * Extracts up to [maxColors] distinct vibrant seed colors from a downscaled local image file.
     * Runs strictly on [Dispatchers.Default] and recycles its tiny intermediate bitmap immediately.
     */
    suspend fun extractPaletteFromFile(
        filePath: String?,
        maxColors: Int = 6
    ): List<String> = withContext(Dispatchers.Default) {
        if (filePath.isNullOrBlank()) return@withContext emptyList()
        val file = File(filePath)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return@withContext emptyList()

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return@withContext emptyList()

        var sample = 1
        while (w / sample > 96 || h / sample > 96) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@withContext emptyList()
        try {
            extractPaletteFromBitmap(bitmap, maxColors)
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Pure bitmap quantizer preferring rich chromatic hues suitable for primary/accent theme seeds.
     */
    fun extractPaletteFromBitmap(bitmap: Bitmap, maxColors: Int = 6): List<String> {
        val bw = bitmap.width
        val bh = bitmap.height
        if (bw <= 0 || bh <= 0) return emptyList()

        val bucketCounts = HashMap<Int, Int>()
        val bucketSumRgb = HashMap<Int, Triple<Long, Long, Long>>()
        val stepX = maxOf(1, bw / 48)
        val stepY = maxOf(1, bh / 48)
        val hsv = FloatArray(3)

        var y = 0
        while (y < bh) {
            var x = 0
            while (x < bw) {
                val pixel = bitmap.getPixel(x, y)
                val a = Color.alpha(pixel)
                if (a >= 128) {
                    val r = Color.red(pixel)
                    val g = Color.green(pixel)
                    val b = Color.blue(pixel)
                    Color.RGBToHSV(r, g, b, hsv)
                    // Exclude near-black shadows & blown highlights; weight colorful samples higher
                    if (hsv[2] in 0.16f..0.96f) {
                        val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
                        val scoreWeight = if (hsv[1] >= 0.30f) 4 else 1
                        bucketCounts[key] = (bucketCounts[key] ?: 0) + scoreWeight
                        val cur = bucketSumRgb[key]
                        bucketSumRgb[key] = if (cur == null) {
                            Triple(r.toLong(), g.toLong(), b.toLong())
                        } else {
                            Triple(cur.first + r, cur.second + g, cur.third + b)
                        }
                    }
                }
                x += stepX
            }
            y += stepY
        }

        // Approximate sample count per bucket using un-weighted averages cleanly via separate pixel count
        val rawCounts = HashMap<Int, Int>()
        y = 0
        while (y < bh) {
            var x = 0
            while (x < bw) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) >= 128) {
                    val r = Color.red(pixel)
                    val g = Color.green(pixel)
                    val b = Color.blue(pixel)
                    Color.RGBToHSV(r, g, b, hsv)
                    if (hsv[2] in 0.16f..0.96f) {
                        val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
                        rawCounts[key] = (rawCounts[key] ?: 0) + 1
                    }
                }
                x += stepX
            }
            y += stepY
        }

        val sortedBuckets = bucketCounts.entries.sortedByDescending { it.value }
        val results = mutableListOf<Int>()
        for (entry in sortedBuckets) {
            val n = rawCounts[entry.key]?.coerceAtLeast(1) ?: 1
            val sums = bucketSumRgb[entry.key] ?: continue
            val avgR = (sums.first / n).toInt().coerceIn(0, 255)
            val avgG = (sums.second / n).toInt().coerceIn(0, 255)
            val avgB = (sums.third / n).toInt().coerceIn(0, 255)
            val avgRgb = Color.rgb(avgR, avgG, avgB)

            val tooClose = results.any { prev ->
                val dist = abs(Color.red(prev) - avgR) +
                    abs(Color.green(prev) - avgG) +
                    abs(Color.blue(prev) - avgB)
                dist < 75
            }
            if (!tooClose) {
                results.add(avgRgb)
                if (results.size >= maxColors) break
            }
        }

        return results.map { c ->
            String.format(Locale.US, "#%02X%02X%02X", Color.red(c), Color.green(c), Color.blue(c))
        }
    }

    /**
     * Loads a compact preview bitmap for interactive wallpaper eyedropper dialogs off the main thread.
     */
    suspend fun loadEyedropperPreview(filePath: String?, maxDimPx: Int = 512): Bitmap? = withContext(Dispatchers.IO) {
        if (filePath.isNullOrBlank()) return@withContext null
        val file = File(filePath)
        if (!file.exists()) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return@withContext null
        var sample = 1
        while (w / sample > maxDimPx || h / sample > maxDimPx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    fun pickColorHexAtNormalized(bitmap: Bitmap, normX: Float, normY: Float): String {
        val x = (normX.coerceIn(0f, 0.999f) * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val y = (normY.coerceIn(0f, 0.999f) * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val px = bitmap.getPixel(x, y)
        return String.format(Locale.US, "#%02X%02X%02X", Color.red(px), Color.green(px), Color.blue(px))
    }
}
