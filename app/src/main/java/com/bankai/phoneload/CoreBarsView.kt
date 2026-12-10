package com.bankai.phoneload

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/** 코어별 현재 클럭 막대 */
class CoreBarsView(ctx: Context) : View(ctx) {
    private var cores: List<CoreInfo> = emptyList()
    private val shown = HashMap<Int, Float>()
    private val d = resources.displayMetrics.density
    private val rowH = 30 * d

    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.SUB; textSize = 12 * d }
    private val valueP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.TEXT; textSize = 12 * d; textAlign = Paint.Align.RIGHT
    }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.TRACK }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    fun set(list: List<CoreInfo>) {
        val sizeChanged = list.size != cores.size
        cores = list
        if (sizeChanged) requestLayout()
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (rowH * cores.size.coerceAtLeast(1)).toInt())
    }

    override fun onDraw(c: Canvas) {
        if (cores.isEmpty()) return
        val labelW = 48 * d; val valueW = 78 * d
        val barL = labelW; val barR = width - valueW
        val barH = 10 * d
        var animating = false

        cores.forEachIndexed { i, core ->
            val cy = rowH * i + rowH / 2
            c.drawText("코어 ${core.index}", 0f, cy + 4 * d, label)

            r.set(barL, cy - barH / 2, barR, cy + barH / 2)
            c.drawRoundRect(r, barH / 2, barH / 2, track)

            val target = core.load
            if (target != null) {
                val prev = shown[i] ?: target
                val now = prev + (target - prev) * 0.3f
                shown[i] = now
                if (kotlin.math.abs(target - now) > 0.003f) animating = true
                bar.color = Palette.heat(now)
                r.set(barL, cy - barH / 2, barL + (barR - barL) * now.coerceAtLeast(0.02f), cy + barH / 2)
                c.drawRoundRect(r, barH / 2, barH / 2, bar)
            }

            val text = core.curKhz?.let { khz ->
                if (khz >= 1_000_000) "%.2f GHz".format(khz / 1_000_000f) else "${khz / 1000} MHz"
            } ?: "꺼짐/불가"
            c.drawText(text, width.toFloat(), cy + 4 * d, valueP)
        }
        if (animating) postInvalidateOnAnimation()
    }
}
