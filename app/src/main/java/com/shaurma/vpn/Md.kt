package com.shaurma.vpn

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/** Material Design 3: цветовые схемы. По умолчанию — чёрная (AMOLED). */
object Md {
    class Scheme(val id: String, val name: String, val hue: Int, val dark: Boolean, val black: Boolean = false, val tint: Float = 0.22f)

    val schemes = listOf(
        Scheme("black", "Чёрная", 28, true, true),
        Scheme("forest", "Лесная", 140, true, false, 0.30f),
        Scheme("ocean", "Океан", 208, true),
        Scheme("sunset", "Закат", 8, true),
        Scheme("lilac", "Сирень", 275, true),
        Scheme("rose", "Роза", 335, true),
        Scheme("lime", "Лайм", 78, true),
        Scheme("graphite", "Графит", 220, true, false, 0.05f),
        Scheme("light", "Светлая", 28, false),
        Scheme("custom", "Свой цвет", 28, true, true)
    )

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
    var outlineVariant = 0; private set
    var error = 0; private set
    var errorContainer = 0; private set

    // настройки оформления
    var rs = 1f; private set          // масштаб скруглений
    var dens = 1f; private set        // плотность отступов
    var fs = 1f; private set          // масштаб текста
    var outlined = false; private set // карточки с контуром
    var squareBtn = false; private set
    var anim = true; private set

    fun dynamicAvailable() = Build.VERSION.SDK_INT >= 31

    private fun tone(h: Int, s: Float, l: Float) = Color.HSVToColor(floatArrayOf(h.toFloat(), if (l <= 0f) 0f else 2 * (1 - l / (l + s * minOf(l, 1 - l))), l + s * minOf(l, 1 - l)))

    fun hue(c: Context): Int {
        val id = currentId(c)
        if (id == "custom") return c.getSharedPreferences("vpn", Context.MODE_PRIVATE).getInt("hue", 28)
        return (schemes.firstOrNull { it.id == id } ?: schemes[0]).hue
    }

    fun currentId(c: Context): String {
        val id = c.getSharedPreferences("vpn", Context.MODE_PRIVATE).getString("scheme", "black") ?: "black"
        return if (id == "system" && !dynamicAvailable()) "black" else id
    }

    fun isDarkScheme(c: Context): Boolean {
        val id = currentId(c)
        if (id == "system") return (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return (schemes.firstOrNull { it.id == id } ?: schemes[0]).dark
    }

    fun refresh(c: Context) {
        val p = c.getSharedPreferences("vpn", Context.MODE_PRIVATE)
        rs = when (p.getInt("round", 1)) { 0 -> 0.5f; 2 -> 1.4f; else -> 1f }
        dens = if (p.getInt("dense", 1) == 0) 0.8f else 1f
        fs = p.getInt("fscale", 100) / 100f
        outlined = p.getInt("cardstyle", 0) == 1
        squareBtn = p.getInt("btnshape", 0) == 1
        anim = p.getBoolean("anim", true)
        val id = currentId(c)
        dark = isDarkScheme(c)
        if (id == "system") {
            fun sys(i: Int) = ContextCompat.getColor(c, i)
            if (!dark) {
                primary = sys(android.R.color.system_accent1_600); onPrimary = sys(android.R.color.system_accent1_0)
                primaryContainer = sys(android.R.color.system_accent1_100); onPrimaryContainer = sys(android.R.color.system_accent1_900)
                secondaryContainer = sys(android.R.color.system_accent2_100); onSecondaryContainer = sys(android.R.color.system_accent2_900)
                surface = sys(android.R.color.system_neutral1_10); surfaceContainer = sys(android.R.color.system_neutral1_50)
                surfaceHigh = sys(android.R.color.system_neutral1_100)
                onSurface = sys(android.R.color.system_neutral1_900); onVariant = sys(android.R.color.system_neutral2_700)
                outline = sys(android.R.color.system_neutral2_500); outlineVariant = sys(android.R.color.system_neutral2_200)
            } else {
                primary = sys(android.R.color.system_accent1_200); onPrimary = sys(android.R.color.system_accent1_800)
                primaryContainer = sys(android.R.color.system_accent1_700); onPrimaryContainer = sys(android.R.color.system_accent1_100)
                secondaryContainer = sys(android.R.color.system_accent2_700); onSecondaryContainer = sys(android.R.color.system_accent2_100)
                surface = sys(android.R.color.system_neutral1_900); surfaceContainer = sys(android.R.color.system_neutral1_800)
                surfaceHigh = sys(android.R.color.system_neutral1_700)
                onSurface = sys(android.R.color.system_neutral1_100); onVariant = sys(android.R.color.system_neutral2_200)
                outline = sys(android.R.color.system_neutral2_400); outlineVariant = sys(android.R.color.system_neutral2_600)
            }
            setErr(); return
        }
        val s = schemes.firstOrNull { it.id == id } ?: schemes[0]
        val h = if (s.id == "custom") p.getInt("hue", 28) else s.hue
        if (!s.dark) {
            primary = tone(h, 0.62f, 0.40f); onPrimary = Color.WHITE
            primaryContainer = tone(h, 0.85f, 0.90f); onPrimaryContainer = tone(h, 0.85f, 0.10f)
            secondaryContainer = tone(h, 0.30f, 0.88f); onSecondaryContainer = tone(h, 0.30f, 0.12f)
            surface = tone(h, 0.30f, 0.98f); surfaceContainer = tone(h, 0.22f, 0.94f); surfaceHigh = tone(h, 0.22f, 0.90f)
            onSurface = tone(h, 0.12f, 0.10f); onVariant = tone(h, 0.14f, 0.30f)
            outline = tone(h, 0.10f, 0.50f); outlineVariant = tone(h, 0.10f, 0.80f)
        } else if (s.black) {
            primary = tone(h, 0.85f, 0.78f); onPrimary = tone(h, 0.85f, 0.14f)
            primaryContainer = tone(h, 0.60f, 0.28f); onPrimaryContainer = tone(h, 0.85f, 0.90f)
            secondaryContainer = tone(h, 0.10f, 0.26f); onSecondaryContainer = tone(h, 0.20f, 0.92f)
            surface = Color.BLACK; surfaceContainer = tone(h, 0.05f, 0.095f); surfaceHigh = tone(h, 0.06f, 0.15f)
            onSurface = tone(h, 0.04f, 0.93f); onVariant = tone(h, 0.06f, 0.72f)
            outline = tone(h, 0.05f, 0.52f); outlineVariant = tone(h, 0.05f, 0.24f)
        } else {
            val t = s.tint
            primary = tone(h, 0.85f, 0.78f); onPrimary = tone(h, 0.85f, 0.14f)
            primaryContainer = tone(h, 0.62f, 0.30f); onPrimaryContainer = tone(h, 0.85f, 0.90f)
            secondaryContainer = tone(h, t + 0.05f, 0.30f); onSecondaryContainer = tone(h, 0.30f, 0.92f)
            surface = tone(h, t, 0.07f); surfaceContainer = tone(h, t, 0.115f); surfaceHigh = tone(h, t, 0.16f)
            onSurface = tone(h, 0.10f, 0.91f); onVariant = tone(h, 0.12f, 0.76f)
            outline = tone(h, 0.08f, 0.58f); outlineVariant = tone(h, 0.10f, 0.28f)
        }
        setErr()
    }

    private fun setErr() {
        error = if (dark) 0xFFF2B8B5.toInt() else 0xFFB3261E.toInt()
        errorContainer = if (dark) 0xFF5C1A17.toInt() else 0xFFF9DEDC.toInt()
    }
}

/** Фоны и цвета элементов: Material 3 всегда, «стекло» только в режиме «Недрочабрь». */
object Ui {
    private fun d(c: Context) = c.resources.displayMetrics.density
    fun dp(c: Context, v: Float) = (v * d(c)).toInt()
    fun pad(c: Context, v: Int) = (v * Md.dens * d(c)).toInt()

    fun shape(c: Context, r: Float, color: Int, stroke: Int = 0, strokeW: Float = 1f): GradientDrawable =
        GradientDrawable().apply {
            setColor(color); cornerRadius = r * d(c)
            if (stroke != 0) setStroke(maxOf(1, (strokeW * d(c)).toInt()), stroke)
        }

    fun circle(color: Int): GradientDrawable = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    fun ripple(c: Context, content: Drawable, r: Float): Drawable {
        val col = if (Theme.glassUi) 0x33FFFFFF else (Md.onSurface and 0x00FFFFFF) or 0x1F000000
        return RippleDrawable(ColorStateList.valueOf(col), content, shape(c, r, Color.WHITE))
    }

    private fun rr(r: Float) = r * Md.rs
    private val FULL = 400f

    fun card(c: Context, r: Float = 24f): Drawable =
        if (Theme.glassUi) Glass.card(c, r)
        else if (Md.outlined) shape(c, rr(r), Md.surface, Md.outline)
        else shape(c, rr(r), Md.surfaceContainer)

    /** Нажимаемая карточка/строка. */
    fun cardClick(c: Context, r: Float = 24f): Drawable = ripple(c, card(c, r), rr(r))

    fun sel(c: Context, r: Float = 20f): Drawable = if (Theme.glassUi) Glass.accent(c, Theme.a1, r) else shape(c, rr(r), Md.secondaryContainer)
    fun pill(c: Context, r: Float = 28f): Drawable = ripple(c, if (Theme.glassUi) Glass.pill(c, FULL) else shape(c, FULL, Md.primary), FULL)
    fun tonal(c: Context, r: Float = 20f): Drawable = ripple(c, if (Theme.glassUi) Glass.card(c, FULL) else shape(c, FULL, Md.secondaryContainer), FULL)
    fun tonalRound(c: Context, r: Float = 20f): Drawable = if (Theme.glassUi) Glass.card(c, r) else shape(c, rr(r), Md.secondaryContainer)
    fun outlinedBtn(c: Context): Drawable = ripple(c, shape(c, FULL, Color.TRANSPARENT, if (Theme.glassUi) 0x66FFFFFF else Md.outline), FULL)
    fun text(c: Context): Drawable = ripple(c, shape(c, FULL, Color.TRANSPARENT), FULL)
    fun danger(c: Context, r: Float = 28f): Drawable = ripple(c, if (Theme.glassUi) Glass.accent(c, 0xFFFF5C5C.toInt(), FULL) else shape(c, FULL, Md.errorContainer), FULL)
    fun nav(c: Context): Drawable = if (Theme.glassUi) Glass.card(c, 34f) else ColorDrawableCompat(Md.surfaceContainer)
    fun indicator(c: Context): Drawable = if (Theme.glassUi) Glass.accent(c, Theme.a1, FULL) else shape(c, FULL, Md.secondaryContainer)
    fun dialog(c: Context): Drawable = if (Theme.glassUi) shape(c, 28f, 0xF2141824.toInt()) else shape(c, 28f, Md.surfaceHigh)

    @Suppress("FunctionName")
    private fun ColorDrawableCompat(color: Int): Drawable = android.graphics.drawable.ColorDrawable(color)

    fun on() = if (Theme.glassUi) Color.WHITE else Md.onSurface
    fun variant() = if (Theme.glassUi) 0xFFB4BACB.toInt() else Md.onVariant
    fun accent() = if (Theme.egg) Theme.a2 else Md.primary
    fun onAccent() = if (Theme.glassUi) Theme.onAccent() else Md.onPrimary
    fun onTonal() = if (Theme.glassUi) Color.WHITE else Md.onSecondaryContainer
    fun onDanger() = if (Theme.glassUi) 0xFFFF8A7A.toInt() else Md.error
    fun bg() = if (Theme.glassUi) Color.TRANSPARENT else Md.surface

    /** Круглая тональная кнопка-иконка 40dp. */
    fun iconBtn(c: Context, icon: Int, size: Int = 40, onClick: () -> Unit): ImageView = ImageView(c).apply {
        setImageResource(icon); setColorFilter(onTonal())
        val p = dp(c, (size * 0.28f)); setPadding(p, p, p, p)
        background = tonal(c)
        layoutParams = LinearLayout.LayoutParams(dp(c, size.toFloat()), dp(c, size.toFloat()))
        setOnClickListener { onClick() }
    }
}

/** Диалог в стиле Material 3: скруглённый, цвета темы. */
object Dlg {
    fun show(
        a: android.app.Activity, title: String, message: String? = null, view: View? = null,
        pos: String? = null, onPos: (() -> Unit)? = null, neg: String? = "Закрыть", danger: Boolean = false
    ) {
        val c: Context = a
        val box = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.dialog(c)
            setPadding(Ui.dp(c, 24f), Ui.dp(c, 24f), Ui.dp(c, 24f), Ui.dp(c, 16f))
        }
        val dlg = androidx.appcompat.app.AlertDialog.Builder(c).setView(box).create()
        box.addView(TextView(c).apply { text = title; textSize = 24f * Md.fs; setTextColor(Ui.on()); setPadding(0, 0, 0, Ui.dp(c, 12f)) })
        if (message != null) box.addView(TextView(c).apply { text = message; textSize = 14.5f * Md.fs; setTextColor(Ui.variant()); setPadding(0, 0, 0, Ui.dp(c, 8f)) })
        if (view != null) box.addView(view)
        val row = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END; setPadding(0, Ui.dp(c, 12f), 0, 0) }
        fun btn(t: String, col: Int, onClick: () -> Unit) = TextView(c).apply {
            text = t; textSize = 14f * Md.fs; setTextColor(col); setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER; setPadding(Ui.dp(c, 16f), 0, Ui.dp(c, 16f), 0)
            background = Ui.text(c)
            layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(c, 40f))
            setOnClickListener { onClick(); dlg.dismiss() }
        }
        if (neg != null) row.addView(btn(neg, Ui.accent()) {})
        if (pos != null) row.addView(btn(pos, if (danger) Ui.onDanger() else Ui.accent()) { onPos?.invoke() })
        box.addView(row)
        dlg.show()
        dlg.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            setLayout((c.resources.displayMetrics.widthPixels * 0.9f).toInt(), android.view.WindowManager.LayoutParams.WRAP_CONTENT)
        }
    }
}
