package com.bankai.phoneload

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.min

/** 계기판 모양 게이지. value: 0~1 (null이면 측정 불가) */
class GaugeView(ctx: Context, private val title: String) : View(ctx) {
    private var value: Float? = null
    private var shown = 0f
    private var valueText = "--"
    private var subText = ""

    private val d = resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Palette.TRACK
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.TEXT; textAlign = Paint.Align.CENTER; isFakeBoldText = true
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.SUB; textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    fun set(v: Float?, text: String, sub: String = "") {
        value = v?.coerceIn(0f, 1f); valueText = text; subText = sub
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        setMeasuredDimension(width, (width * 0.95f).toInt())
    }

    override fun onDraw(c: Canvas) {
        // 바늘이 부드럽게 따라가도록
        val target = value ?: 0f
        shown += (target - shown) * 0.25f
        if (kotlin.math.abs(target - shown) > 0.002f) postInvalidateOnAnimation()

        val stroke = width * 0.09f
        track.strokeWidth = stroke; arc.strokeWidth = stroke
        val size = min(width.toFloat(), height * 1.05f) - stroke - 4 * d
        val cx = width / 2f; val cy = height * 0.52f
        rect.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)

        c.drawArc(rect, 150f, 240f, false, track)
        if (value != null) {
            arc.color = Palette.heat(shown)
            c.drawArc(rect, 150f, 240f * shown.coerceAtLeast(0.004f), false, arc)
        }

        big.textSize = width * 0.17f
        c.drawText(valueText, cx, cy + big.textSize * 0.35f, big)
        small.textSize = width * 0.085f
        c.drawText(title, cx, height - small.textSize * 0.4f, small)
        if (subText.isNotEmpty()) {
            small.textSize = width * 0.07f
            c.drawText(subText, cx, cy + big.textSize * 1.05f, small)
        }
    }
}
