package com.lucid.player

import android.graphics.Bitmap
import android.graphics.Color

object Palette {

    val DEFAULT: Int = Color.rgb(0x6B, 0x3F, 0xA0)

    /** Chọn màu nhấn từ ảnh bìa: trung bình có trọng số theo độ bão hòa x độ sáng. */
    fun accent(bmp: Bitmap?): Int {
        if (bmp == null || bmp.isRecycled) return DEFAULT
        val small = Bitmap.createScaledBitmap(bmp, 24, 24, true)
        val hsv = FloatArray(3)
        var r = 0.0
        var g = 0.0
        var b = 0.0
        var sum = 0.0
        for (y in 0 until small.height) {
            for (x in 0 until small.width) {
                val c = small.getPixel(x, y)
                Color.colorToHSV(c, hsv)
                val w = (hsv[1] * hsv[2]).toDouble().let { it * it } + 0.001
                r += Color.red(c) * w
                g += Color.green(c) * w
                b += Color.blue(c) * w
                sum += w
            }
        }
        if (small !== bmp) small.recycle()
        val avg = Color.rgb((r / sum).toInt(), (g / sum).toInt(), (b / sum).toInt())
        Color.colorToHSV(avg, hsv)
        hsv[1] = maxOf(hsv[1], 0.45f)
        hsv[2] = minOf(maxOf(hsv[2], 0.55f), 0.85f)
        return Color.HSVToColor(hsv)
    }
}
