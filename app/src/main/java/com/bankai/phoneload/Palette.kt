package com.bankai.phoneload

import android.graphics.Color

object Palette {
    const val BG = 0xFF0E1116.toInt()
    const val CARD = 0xFF171B22.toInt()
    const val TRACK = 0xFF262C36.toInt()
    const val TEXT = 0xFFE8ECF2.toInt()
    const val SUB = 0xFF8A94A6.toInt()
    const val GRID = 0xFF222833.toInt()

    const val BLUE = 0xFF4DA3FF.toInt()
    const val ORANGE = 0xFFFF9F43.toInt()
    const val PURPLE = 0xFFB07CFF.toInt()
    const val GREEN = 0xFF3DDC97.toInt()

    /** 0(여유)~1(최대) → 초록 → 노랑 → 빨강 */
    fun heat(t: Float): Int {
        val x = t.coerceIn(0f, 1f)
        val g = 0xFF3DDC97.toInt(); val y = 0xFFFFD43B.toInt(); val r = 0xFFFF5C5C.toInt()
        return if (x < 0.5f) lerp(g, y, x * 2) else lerp(y, r, (x - 0.5f) * 2)
    }

    fun lerp(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )

    fun alpha(c: Int, a: Int) = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))
}
