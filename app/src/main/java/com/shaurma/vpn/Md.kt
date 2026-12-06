package com.shaurma.vpn

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import androidx.core.content.ContextCompat

/** Цвета Material Design 3: Material You (динамические цвета) на Android 12+, иначе палитра от выбранного акцента. */
object Md {
    var dark = true; private set
    var primary = 0; private set
    var onPrimary = 0; private set
    var primaryContainer = 0; private set
    var onPrimaryContainer = 0; private set
    var secondaryContainer = 0; private set
    var onSecondaryContainer = 0; private set
    var surface = 0; private set
    var surfaceContainer = 0; private set
    var surfaceHigh = 0; private set
    var onSurface = 0; private set
    var onVariant = 0; private set
    var outline = 0; private set
    var error = 0; private set
    var errorContainer = 0; private set

    /** Заготовки акцента (оттенок по кругу HSL). */
    val seeds = listOf("Шаурма" to 22, "Лайм" to 80, "Мята" to 155, "Лёд" to 200, "Индиго" to 235, "Сирень" to 280, "Роза" to 335)

    private fun tone(h: Int, s: Float, l: Float) = Color.HSVToColor(hslToHsv(h.toFloat(), s, l))

    private fun hslToHsv(h: Float, s: Float, l: Float): FloatArray {
        val v = l + s * minOf(l, 1 - l)
        val sv = if (v == 0f) 0f else 2 * (1 - l / v)
        return floatArrayOf(h, sv, v)
    }

    fun dynamicAvailable() = Build.VERSION.SDK_INT >= 31

    fun refresh(c: Context) {
        val p = c.getSharedPreferences("vpn", Context.MODE_PRIVATE)
        dark = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (dynamicAvailable() && p.getBoolean("dynamic", true)) {
            fun sys(id: Int) = ContextCompat.getColor(c, id)
            if (Build.VERSION.SDK_INT >= 31) {
                val a = android.R.color.system_accent1_0
                if (!dark) {
                    primary = sys(android.R.color.system_accent1_600); onPrimary = sys(android.R.color.system_accent1_0)
                    primaryContainer = sys(android.R.color.system_accent1_100); onPrimaryContainer = sys(android.R.color.system_accent1_900)
                    secondaryContainer = sys(android.R.color.system_accent2_100); onSecondaryContainer = sys(android.R.color.system_accent2_900)
                    surface = sys(android.R.color.system_neutral1_10); surfaceContainer = sys(android.R.color.system_neutral1_50)
                    surfaceHigh = sys(android.R.color.system_neutral1_100)
                    onSurface = sys(android.R.color.system_neutral1_900); onVariant = sys(android.R.color.system_neutral2_700)
                    outline = sys(android.R.color.system_neutral2_500)
                } else {
                    primary = sys(android.R.color.system_accent1_200); onPrimary = sys(android.R.color.system_accent1_800)
                    primaryContainer = sys(android.R.color.system_accent1_700); onPrimaryContainer = sys(android.R.color.system_accent1_100)
                    secondaryContainer = sys(android.R.color.system_accent2_700); onSecondaryContainer = sys(android.R.color.system_accent2_100)
                    surface = sys(android.R.color.system_neutral1_900); surfaceContainer = sys(android.R.color.system_neutral1_800)
                    surfaceHigh = sys(android.R.color.system_neutral1_700)
                    onSurface = sys(android.R.color.system_neutral1_100); onVariant = sys(android.R.color.system_neutral2_200)
                    outline = sys(android.R.color.system_neutral2_400)
                }
                if (a != 0) setErr()
                return
            }
        }
        val h = p.getInt("hue", 22)
        if (!dark) {
            primary = tone(h, 0.62f, 0.40f); onPrimary = Color.WHITE
            primaryContainer = tone(h, 0.85f, 0.90f); onPrimaryContainer = tone(h, 0.85f, 0.10f)
            secondaryContainer = tone(h, 0.30f, 0.88f); onSecondaryContainer = tone(h, 0.30f, 0.12f)
            surface = tone(h, 0.30f, 0.98f); surfaceContainer = tone(h, 0.22f, 0.94f); surfaceHigh = tone(h, 0.22f, 0.91f)
            onSurface = tone(h, 0.12f, 0.10f); onVariant = tone(h, 0.14f, 0.30f); outline = tone(h, 0.10f, 0.50f)
        } else {
            primary = tone(h, 0.85f, 0.78f); onPrimary = tone(h, 0.85f, 0.15f)
            primaryContainer = tone(h, 0.62f, 0.30f); onPrimaryContainer = tone(h, 0.85f, 0.90f)
            secondaryContainer = tone(h, 0.22f, 0.30f); onSecondaryContainer = tone(h, 0.30f, 0.90f)
            surface = tone(h, 0.12f, 0.07f); surfaceContainer = tone(h, 0.12f, 0.12f); surfaceHigh = tone(h, 0.12f, 0.17f)
            onSurface = tone(h, 0.10f, 0.90f); onVariant = tone(h, 0.12f, 0.76f); outline = tone(h, 0.08f, 0.60f)
        }
        setErr()
    }

    private fun setErr() {
        error = if (dark) 0xFFF2B8B5.toInt() else 0xFFB3261E.toInt()
        errorContainer = if (dark) 0xFF8C1D18.toInt() else 0xFFF9DEDC.toInt()
    }
}

/** Фоны и цвета элементов: Material 3 по умолчанию, «стекло» только в режиме «Недрочабрь». */
object Ui {
    private fun d(c: Context) = c.resources.displayMetrics.density
    private fun round(c: Context, r: Float, color: Int): Drawable =
        GradientDrawable().apply { setColor(color); cornerRadius = r * d(c) }

    fun card(c: Context, r: Float = 24f): Drawable = if (Theme.egg) Glass.card(c, r) else round(c, r, Md.surfaceContainer)
    fun sel(c: Context, r: Float = 20f): Drawable = if (Theme.egg) Glass.accent(c, Theme.a1, r) else round(c, r, Md.secondaryContainer)
    fun pill(c: Context, r: Float = 28f): Drawable = if (Theme.egg) Glass.pill(c, r) else round(c, r, Md.primary)
    fun tonal(c: Context, r: Float = 20f): Drawable = if (Theme.egg) Glass.card(c, r) else round(c, r, Md.secondaryContainer)
    fun danger(c: Context, r: Float = 28f): Drawable = if (Theme.egg) Glass.accent(c, 0xFFFF5C5C.toInt(), r) else round(c, r, Md.errorContainer)
    fun nav(c: Context): Drawable = if (Theme.egg) Glass.card(c, 34f) else round(c, 28f, Md.surfaceContainer)

    fun on() = if (Theme.egg) Color.WHITE else Md.onSurface
    fun variant() = if (Theme.egg) 0xFFB4BACB.toInt() else Md.onVariant
    fun accent() = if (Theme.egg) Theme.a2 else Md.primary
    fun onAccent() = if (Theme.egg) Theme.onAccent() else Md.onPrimary
    fun onTonal() = if (Theme.egg) Color.WHITE else Md.onSecondaryContainer
    fun onDanger() = if (Theme.egg) 0xFFFF8A7A.toInt() else Md.error
    fun bg() = if (Theme.egg) Color.TRANSPARENT else Md.surface
}
