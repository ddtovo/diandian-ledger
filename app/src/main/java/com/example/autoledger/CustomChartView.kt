package com.example.autoledger

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.max
import kotlin.math.min

class TrendChartView(context: Context, private val points: List<DailyStat>, private val maxDay: Int) : View(context) {
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5B6CFF.toInt(); strokeWidth = 6f; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x225B6CFF; style = Paint.Style.FILL }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5B6CFF.toInt(); style = Paint.Style.FILL }
    private val pointHollow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEDEFF5.toInt(); strokeWidth = 2f }
    private val avgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCCCCCC.toInt(); strokeWidth = 2f; pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f) }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF999999.toInt(); textSize = 22f }
    private val avgTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFAAAAAA.toInt(); textSize = 20f }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        val left = 30f; val right = w - 30f; val top = 30f; val bottom = h - 50f
        for (i in 0..3) {
            val y = top + (bottom - top) * i / 3f
            canvas.drawLine(left, y, right, y, gridPaint)
        }
        val dayMap = points.associateBy { it.day }
        val maxVal = max(100L, points.maxOfOrNull { it.amountCents } ?: 100L).toFloat()
        val avg = points.sumOf { it.amountCents } / max(1, points.size)
        val avgY = bottom - (bottom - top) * (avg / maxVal)
        canvas.drawLine(left, avgY, right, avgY, avgPaint)
        canvas.drawText("日均", right - 44f, avgY - 8f, avgTextPaint)

        val dayCount = max(1, maxDay)
        val linePath = Path(); val fillPath = Path()
        val xs = mutableListOf<Float>(); val ys = mutableListOf<Float>()
        for (d in 1..dayCount) {
            val x = left + (right - left) * (d - 1) / max(1, dayCount - 1).toFloat()
            val valCents = dayMap[d]?.amountCents ?: 0L
            val y = bottom - (bottom - top) * (valCents / maxVal)
            xs.add(x); ys.add(y)
            if (d == 1) { linePath.moveTo(x, y); fillPath.moveTo(x, bottom); fillPath.lineTo(x, y) }
            else { linePath.lineTo(x, y); fillPath.lineTo(x, y) }
        }
        fillPath.lineTo(xs.lastOrNull() ?: left, bottom); fillPath.close()
        canvas.drawPath(fillPath, fillPaint); canvas.drawPath(linePath, linePaint)
        for (i in xs.indices) { canvas.drawCircle(xs[i], ys[i], 7f, pointPaint); canvas.drawCircle(xs[i], ys[i], 3.5f, pointHollow) }
        val steps = if (dayCount <= 10) listOf(1, dayCount / 2, dayCount) else listOf(1, 5, 9, 13, 17, 21, 25, 29).filter { it <= dayCount }
        for (d in steps) {
            val x = left + (right - left) * (d - 1) / max(1, dayCount - 1).toFloat()
            canvas.drawText("%02d".format(d), x - 14f, h - 12f, textPaint)
        }
    }
}

class DonutChartView(context: Context, private val stats: List<CategoryStat>) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val centerText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF333333.toInt(); textSize = 36f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val centerSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF888888.toInt(); textSize = 24f; textAlign = Paint.Align.CENTER }
    private val colors = intArrayOf(0xFF5B6CFF.toInt(), 0xFF7C8CFF.toInt(), 0xFF9DA9FF.toInt(), 0xFFF0A84B.toInt(), 0xFF6FCB8E.toInt(), 0xFFE86969.toInt(), 0xFF9C7BFF.toInt(), 0xFF4CC3D9.toInt())

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f; val cy = height / 2f
        val radius = min(width, height) * 0.36f
        val stroke = min(width, height) * 0.14f
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val total = stats.sumOf { it.amountCents }.coerceAtLeast(1L)
        paint.strokeWidth = stroke
        if (stats.isEmpty()) {
            paint.color = 0xFFEEEEEE.toInt(); canvas.drawArc(rect, 0f, 360f, false, paint)
        } else {
            var start = -90f
            for (i in stats.indices) {
                val sweep = stats[i].amountCents * 360f / total
                paint.color = colors[i % colors.size]
                canvas.drawArc(rect, start, sweep - 2f, false, paint)
                start += sweep
            }
        }
        canvas.drawText("¥%.0f".format(total / 100.0), cx, cy + 6f, centerText)
        canvas.drawText("总支出", cx, cy + 38f, centerSub)
    }
}

class HeatmapView(context: Context, private val records: List<RecordItem>) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cols = 7; val rows = 5; val gap = 10f
        val cell = (width - gap * (cols - 1) - 10f) / cols
        val counts = IntArray(cols * rows)
        records.forEach {
            val idx = (it.createdAt / 86400000L).toInt()
            counts[kotlin.math.abs(idx % counts.size)]++
        }
        for (i in 0 until cols * rows) {
            val r = i / cols; val c = i % cols
            val left = 5f + c * (cell + gap); val top = r * (cell + gap)
            val count = counts[i]
            paint.color = when { count == 0 -> 0xFFE9ECF5.toInt(); count == 1 -> 0xFFB9C3FF.toInt(); count == 2 -> 0xFF8D9BFF.toInt(); count == 3 -> 0xFF6D7DFF.toInt(); else -> 0xFF4F5BD5.toInt() }
            canvas.drawRoundRect(left, top, left + cell, top + cell, 8f, 8f, paint)
        }
    }
}
