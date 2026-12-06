package com.shaurma.vpn

import android.content.Context
import android.graphics.Color

/** Темы и настройки оформления. Всё хранится в настройках и применяется на лету. */
object Theme {
    class Preset(val name: String, val a1: Int, val a2: Int, val b1: Int, val b2: Int, val b3: Int, val base: Int)

    val presets = listOf(
        Preset("Лёд", 0xFF2D8CFF.toInt(), 0xFF35F0D0.toInt(), 0xFF1CD0FF.toInt(), 0xFF2B6BFF.toInt(), 0xFF2EF2C2.toInt(), 0xFF04121A.toInt()),
        Preset("Шаурма", 0xFFFF8A3D.toInt(), 0xFFFFC857.toInt(), 0xFFFF7A3D.toInt(), 0xFF6A3DF0.toInt(), 0xFF12B8A6.toInt(), 0xFF0B0A12.toInt()),
        Preset("Неон", 0xFFB14BFF.toInt(), 0xFFFF4FA3.toInt(), 0xFFB14BFF.toInt(), 0xFFFF4FA3.toInt(), 0xFF3D5BFF.toInt(), 0xFF0B0614.toInt()),
        Preset("Мята", 0xFF12B886.toInt(), 0xFFB8F36B.toInt(), 0xFF12B886.toInt(), 0xFF2EE59D.toInt(), 0xFF1C7CFF.toInt(), 0xFF05130E.toInt()),
        Preset("Графит", 0xFF9AA3B8.toInt(), 0xFFE3E6EF.toInt(), 0xFF4A5268.toInt(), 0xFF2C3345.toInt(), 0xFF5B6784.toInt(), 0xFF0A0B10.toInt())
    )

    /** Палитры героинь режима «Недрочабрь» (основной цвет, вторичный, фон). */
    private val girls = listOf(
        intArrayOf(0xFF1FC8C0.toInt(), 0xFFFF5FA8.toInt(), 0xFF2EE6D6.toInt(), 0xFFFF5FA8.toInt(), 0xFF3D7BFF.toInt(), 0xFF041418.toInt()),
        intArrayOf(0xFFFF3D7F.toInt(), 0xFF35E0E6.toInt(), 0xFFFF3D7F.toInt(), 0xFF35E0E6.toInt(), 0xFF8A3DFF.toInt(), 0xFF14060C.toInt()),
        intArrayOf(0xFFD43DFF.toInt(), 0xFFFF4F6D.toInt(), 0xFFD43DFF.toInt(), 0xFFFF4F6D.toInt(), 0xFFFF8AD0.toInt(), 0xFF12051A.toInt())
    )

    var a1 = presets[0].a1; private set
    var a2 = presets[0].a2; private set
    var b1 = presets[0].b1; private set
    var b2 = presets[0].b2; private set
    var b3 = presets[0].b3; private set
    var base = presets[0].base; private set
    var glass = 60; private set      // прозрачность/плотность стекла, 0..100
    var blobs = 70; private set      // яркость фона, 0..100
    var live = true; private set     // живой фон
    var egg = false; private set
    var girl = 1; private set        // 1..3 — какая героиня сейчас на фоне

    private fun sp(c: Context) = c.getSharedPreferences("vpn", Context.MODE_PRIVATE)

    fun refresh(c: Context) {
        val p = sp(c)
        glass = p.getInt("glass", 60); blobs = p.getInt("blobs", 70); live = p.getBoolean("live", true)
        egg = p.getBoolean("egg", false)
        val gi = p.getInt("girl", 0)
        if (egg) {
            girl = if (gi in 1..3) gi else (sessionGirl ?: (1..3).random().also { sessionGirl = it })
            val g = girls[girl - 1]
            a1 = g[0]; a2 = g[1]; b1 = g[2]; b2 = g[3]; b3 = g[4]; base = g[5]
            return
        }
        val hue = p.getInt("hue", -1)
        if (hue >= 0) {
            a1 = Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.78f, 1f))
            a2 = Color.HSVToColor(floatArrayOf((hue + 42f) % 360f, 0.62f, 1f))
            b1 = a1; b2 = Color.HSVToColor(floatArrayOf((hue + 70f) % 360f, 0.8f, 0.95f)); b3 = a2
            base = Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.7f, 0.07f))
        } else {
            val t = presets[p.getInt("theme", 0).coerceIn(0, presets.size - 1)]
            a1 = t.a1; a2 = t.a2; b1 = t.b1; b2 = t.b2; b3 = t.b3; base = t.base
        }
    }

    private var sessionGirl: Int? = null

    /** Цвет текста на градиентной кнопке: тёмный на светлых акцентах, белый на тёмных. */
    fun onAccent(): Int {
        val l = (0.299 * Color.red(a1) + 0.587 * Color.green(a1) + 0.114 * Color.blue(a1) +
            0.299 * Color.red(a2) + 0.587 * Color.green(a2) + 0.114 * Color.blue(a2)) / 2
        return if (l > 175) 0xFF08111A.toInt() else Color.WHITE
    }
}
