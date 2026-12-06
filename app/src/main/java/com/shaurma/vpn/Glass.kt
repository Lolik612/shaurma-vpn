package com.shaurma.vpn

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/** «Жидкое стекло»: полупрозрачная заливка, световой блик по краю и мягкая тень. */
class GlassDrawable(private val d: Float, private val radiusDp: Float, private val accent: Int = 0) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f * d }
    private val gloss = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    override fun onBoundsChange(b: Rect) {
        val h = b.height().toFloat()
        val w = b.width().toFloat()
        val tint = if (accent != 0) accent else Color.WHITE
        val a1 = if (accent != 0) 0x40 else 0x2C
        val a2 = if (accent != 0) 0x14 else 0x0A
        fill.shader = LinearGradient(0f, 0f, w * 0.4f, h, Color.argb(a1, Color.red(tint), Color.green(tint), Color.blue(tint)),
            Color.argb(a2, Color.red(tint), Color.green(tint), Color.blue(tint)), Shader.TileMode.CLAMP)
        edge.shader = LinearGradient(0f, 0f, w, h, intArrayOf(
            if (accent != 0) Color.argb(0xCC, Color.red(accent), Color.green(accent), Color.blue(accent)) else 0xB0FFFFFF.toInt(),
            0x10FFFFFF, 0x00FFFFFF, 0x38FFFFFF), floatArrayOf(0f, 0.4f, 0.7f, 1f), Shader.TileMode.CLAMP)
        gloss.shader = LinearGradient(0f, 0f, 0f, h * 0.55f, 0x22FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        shadow.shader = LinearGradient(0f, h * 0.5f, 0f, h, 0x00000000, 0x33000000, Shader.TileMode.CLAMP)
    }

    override fun draw(c: Canvas) {
        val b = bounds
        r.set(b.left + 1f * d, b.top + 1f * d, b.right - 1f * d, b.bottom - 1f * d)
        val rad = minOf(radiusDp * d, r.height() / 2f)
        c.save(); c.translate(b.left.toFloat(), b.top.toFloat()); c.translate(-b.left.toFloat(), -b.top.toFloat())
        c.drawRoundRect(r, rad, rad, shadow)
        c.drawRoundRect(r, rad, rad, fill)
        c.drawRoundRect(r, rad, rad, gloss)
        c.drawRoundRect(r, rad, rad, edge)
        c.restore()
    }

    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

object Glass {
    fun card(c: Context, radius: Float = 28f) = GlassDrawable(c.resources.displayMetrics.density, radius)
    fun accent(c: Context, color: Int, radius: Float = 22f) = GlassDrawable(c.resources.displayMetrics.density, radius, color)
}

/** Живой фон: тёмная основа и медленно плывущие цветные пятна света, сквозь которые «просвечивает» стекло. */
class AuroraView(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobs = listOf(
        floatArrayOf(0.20f, 0.18f, 0.75f, 0xFF6A3DF0.toInt().toFloat(), 0.0f),
        floatArrayOf(0.85f, 0.45f, 0.70f, 0xFF12B8A6.toInt().toFloat(), 1.7f),
        floatArrayOf(0.30f, 0.85f, 0.80f, 0xFFFF7A3D.toInt().toFloat(), 3.4f)
    )

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        c.drawColor(0xFF070A12.toInt())
        val t = SystemClock.uptimeMillis() / 9000.0
        for (b in blobs) {
            val cx = (b[0] + 0.12f * sin(t + b[4])).toFloat() * w
            val cy = (b[1] + 0.10f * cos(t * 0.8 + b[4])).toFloat() * h
            val rad = b[2] * w
            val col = b[3].toInt()
            p.shader = RadialGradient(cx, cy, rad, Color.argb(0x70, Color.red(col), Color.green(col), Color.blue(col)), Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p)
        }
        p.shader = LinearGradient(0f, 0f, 0f, h, 0x33000000, 0x66000000, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        postInvalidateOnAnimation()
    }
}
