package com.bankai.phoneload

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View

/** 최근 N초를 흘려 보여주는 실시간 선 그래프 */
class LineGraphView(
    ctx: Context,
    private val title: String,
    private val unit: String,
    private val lineColor: Int,
    private val fixedMin: Float? = null,
    private val fixedMax: Float? = null,
    private val capacity: Int = 60,
    private val decimals: Int = 0,
) : View(ctx) {
    private val data = ArrayDeque<Float>()
    private val d = resources.displayMetrics.density

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2.2f * d; this.color = lineColor
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grid = Paint().apply { this.color = Palette.GRID; strokeWidth = 1f * d }
    private val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Palette.SUB; textSize = 13 * d }
    private val valueP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = lineColor; textSize = 15 * d; isFakeBoldText = true; textAlign = Paint.Align.RIGHT
    }
    private val axisP = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Palette.SUB; textSize = 10 * d }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = lineColor }
    private val path = Path()
    private val fillPath = Path()

    fun push(v: Float?) {
        if (v == null) return
        data.addLast(v)
        while (data.size > capacity) data.removeFirst()
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (150 * d).toInt())
    }

    private fun fmt(v: Float) = if (decimals == 0) v.toInt().toString() else "%.${decimals}f".format(v)

    override fun onDraw(c: Canvas) {
        val top = 28 * d; val bottom = height - 6 * d
        val left = 4 * d; val right = width - 4 * d

        c.drawText(title, left, 16 * d, titleP)
        c.drawText(data.lastOrNull()?.let { fmt(it) + unit } ?: "측정 불가", right, 17 * d, valueP)

        for (i in 0..3) {
            val y = top + (bottom - top) * i / 3f
            c.drawLine(left, y, right, y, grid)
        }
        if (data.isEmpty()) return

        var lo = fixedMin ?: data.min()
        var hi = fixedMax ?: data.max()
        if (fixedMin == null || fixedMax == null) {
            val pad = ((hi - lo) * 0.15f).coerceAtLeast(1f)
            if (fixedMin == null) lo -= pad
            if (fixedMax == null) hi += pad
        }
        if (hi - lo < 1e-3f) hi = lo + 1f

        c.drawText(fmt(hi), left + 2 * d, top + 11 * d, axisP)
        c.drawText(fmt(lo), left + 2 * d, bottom - 3 * d, axisP)

        val step = (right - left) / (capacity - 1)
        val startX = right - step * (data.size - 1)
        path.reset(); fillPath.reset()
        var lastX = 0f; var lastY = 0f
        data.forEachIndexed { i, v ->
            val x = startX + step * i
            val y = bottom - (v - lo) / (hi - lo) * (bottom - top)
            if (i == 0) { path.moveTo(x, y); fillPath.moveTo(x, bottom); fillPath.lineTo(x, y) }
            else { path.lineTo(x, y); fillPath.lineTo(x, y) }
            lastX = x; lastY = y
        }
        fillPath.lineTo(lastX, bottom); fillPath.close()
        fill.shader = LinearGradient(0f, top, 0f, bottom,
            Palette.alpha(lineColor, 90), Palette.alpha(lineColor, 0), Shader.TileMode.CLAMP)
        c.drawPath(fillPath, fill)
        c.drawPath(path, line)
        c.drawCircle(lastX, lastY, 3.5f * d, dot)
    }
}
