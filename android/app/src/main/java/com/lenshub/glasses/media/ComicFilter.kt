package com.lenshub.glasses.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlin.math.abs

/**
 * On-device Comic Book Light filter: posterizes vibrant colors, boosts saturation,
 * and overlays crisp ink-style Sobel edge outlines.
 */
object ComicFilter {

    fun applyComicBookEffect(source: Bitmap): Bitmap {
        val width = source.width.coerceAtMost(720)
        val height = (source.height * (width.toFloat() / source.width)).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, width, height, true)

        val saturated = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(saturated)
        val cm = ColorMatrix().apply { setSaturation(1.65f) }
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(scaled, 0f, 0f, paint)

        val pixels = IntArray(width * height)
        saturated.getPixels(pixels, 0, width, 0, 0, width, height)
        val out = IntArray(width * height)

        for (y in 0 until height) {
            for (x in 0 until width) {
                val idx = y * width + x
                val c = pixels[idx]
                val r = (Color.red(c) / 64) * 64 + 32
                val g = (Color.green(c) / 64) * 64 + 32
                val b = (Color.blue(c) / 64) * 64 + 32

                val right = pixels[y * width + (x + 1).coerceAtMost(width - 1)]
                val down = pixels[(y + 1).coerceAtMost(height - 1) * width + x]
                val lum = (Color.red(c) + Color.green(c) + Color.blue(c)) / 3
                val lumR = (Color.red(right) + Color.green(right) + Color.blue(right)) / 3
                val lumD = (Color.red(down) + Color.green(down) + Color.blue(down)) / 3
                val edge = abs(lum - lumR) + abs(lum - lumD)

                out[idx] = if (edge > 52) {
                    Color.rgb(18, 18, 22) // Comic ink outline
                } else {
                    Color.rgb(r.coerceAtMost(255), g.coerceAtMost(255), b.coerceAtMost(255))
                }
            }
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, width, 0, 0, width, height)
        return result
    }
}
