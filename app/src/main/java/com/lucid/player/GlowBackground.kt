package com.lucid.player

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/** Nền tím tối có vầng sáng ở góc dưới, đổi màu theo ảnh bìa. */
class GlowBackground @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val basePaint = Paint()
    private val glowPaint = Paint()
    private var accent: Int = Palette.DEFAULT
    private var animator: ValueAnimator? = null

    fun setAccent(target: Int) {
        animator?.cancel()
        val anim = ValueAnimator.ofArgb(accent, target)
        anim.duration = 700
        anim.addUpdateListener {
            accent = it.animatedValue as Int
            invalidate()
        }
        animator = anim
        anim.start()
    }

    private fun withAlpha(c: Int, a: Int): Int = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        basePaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(Color.rgb(4, 2, 8), Color.rgb(14, 8, 33), Color.rgb(16, 10, 43)),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, basePaint)

        val cx = w * 0.30f
        val cy = h * 0.88f
        glowPaint.shader = RadialGradient(
            cx, cy, h * 0.55f,
            intArrayOf(withAlpha(accent, 190), withAlpha(accent, 70), withAlpha(accent, 0)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.save()
        canvas.scale(1.9f, 1f, cx, cy)
        canvas.drawRect(0f, 0f, w, h, glowPaint)
        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
