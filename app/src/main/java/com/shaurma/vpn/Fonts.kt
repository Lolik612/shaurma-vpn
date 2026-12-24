package com.shaurma.vpn

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat

/** Декоративный "анимешный" шрифт для крупных заголовков экранов. */
object Fonts {
    private var cached: Typeface? = null

    fun anime(c: Context): Typeface = cached ?: (runCatching {
        ResourcesCompat.getFont(c.applicationContext, R.font.mochiy_pop_one)
    }.getOrNull() ?: Typeface.DEFAULT_BOLD).also { cached = it }
}
