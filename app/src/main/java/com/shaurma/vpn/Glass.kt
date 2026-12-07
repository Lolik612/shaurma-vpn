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
        val k = Theme.glass / 60f
        val a1 = ((if (accent != 0) 0x50 else 0x34) * k).toInt().coerceIn(0, 255)
        val a2 = ((if (accent != 0) 0x16 else 0x0A) * k).toInt().coerceIn(0, 255)
        fill.shader = LinearGradient(0f, 0f, w * 0.4f, h, Color.argb(a1, Color.red(tint), Color.green(tint), Color.blue(tint)),
            Color.argb(a2, Color.red(tint), Color.green(tint), Color.blue(tint)), Shader.TileMode.CLAMP)
        edge.shader = LinearGradient(0f, 0f, w, h, intArrayOf(
            if (accent != 0) Color.argb(0xCC, Color.red(accent), Color.green(accent), Color.blue(accent)) else 0xD8FFFFFF.toInt(),
            0x0CFFFFFF, 0x0CFFFFFF, 0x80FFFFFF.toInt()), floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP)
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

    /** Яркая градиентная «таблетка» как у активных кнопок. */
    fun pill(c: Context, radius: Float = 22f) = android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Theme.a1, Theme.a2)).apply {
        cornerRadius = radius * c.resources.displayMetrics.density
        setStroke((1.2f * c.resources.displayMetrics.density).toInt(), 0x99FFFFFF.toInt())
    }
}

/** Живой фон: тёмная основа и медленно плывущие цветные пятна света, сквозь которые «просвечивает» стекло. */
class AuroraView(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pos = arrayOf(floatArrayOf(0.20f, 0.18f, 0.75f, 0.0f), floatArrayOf(0.85f, 0.45f, 0.70f, 1.7f), floatArrayOf(0.30f, 0.85f, 0.80f, 3.4f))

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        c.drawColor(Theme.base)
        val t = if (Theme.live) SystemClock.uptimeMillis() / 9000.0 else 0.0
        val cols = intArrayOf(Theme.b1, Theme.b2, Theme.b3)
        val alpha = (0x90 * Theme.blobs / 100f).toInt().coerceIn(0, 255)
        for (i in 0..2) {
            val b = pos[i]
            val cx = (b[0] + 0.12f * sin(t + b[3])).toFloat() * w
            val cy = (b[1] + 0.10f * cos(t * 0.8 + b[3])).toFloat() * h
            val col = cols[i]
            p.shader = RadialGradient(cx, cy, b[2] * w, Color.argb(alpha, Color.red(col), Color.green(col), Color.blue(col)), Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p)
        }
        p.shader = LinearGradient(0f, 0f, 0f, h, 0x33000000, 0x66000000, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        if (Theme.live) postInvalidateOnAnimation()
    }
}
