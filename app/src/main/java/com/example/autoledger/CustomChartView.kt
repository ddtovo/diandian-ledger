package com.example.autoledger

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

enum class GlassTheme(
    val key: String, val title: String,
    val bgTop: Int, val bgBottom: Int,
    val cardColor: Int, val cardStroke: Int,
    val accent: Int, val textMain: Int, val textSub: Int,
    val pillBg: Int, val glow1: Int, val glow2: Int
) {
    LIQUID("liquid", "液态玻璃", 0xFFE9F1FF.toInt(), 0xFFF3ECFF.toInt(), 0x88FFFFFF.toInt(), 0xCCFFFFFF.toInt(), 0xFF4F6BFF.toInt(), 0xFF171A24.toInt(), 0xFF6A7390.toInt(), 0x335B6CFF, 0x446E8BFF, 0x44C39BFF),
    FROSTED("frosted", "毛玻璃", 0xFFDCE6F5.toInt(), 0xFFF1F4FA.toInt(), 0x99FFFFFF.toInt(), 0xCCFFFFFF.toInt(), 0xFF3F7CFF.toInt(), 0xFF1C2433.toInt(), 0xFF667085.toInt(), 0x333F7CFF, 0x4066B2FF, 0x4099C2FF),
    CREAM("cream", "奶油暖色", 0xFFF7F1E3.toInt(), 0xFFFFFBF2.toInt(), 0xF2FFFFFF.toInt(), 0x80FFFFFF.toInt(), 0xFFE56B4E.toInt(), 0xFF2B241C.toInt(), 0xFF857A6A.toInt(), 0x22E56B4E, 0x33F2B866, 0x22E56B4E),
    MINIMAL("minimal", "清爽纯白", 0xFFF6F8FB.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x00000000, 0xFF5B6CFF.toInt(), 0xFF1F2329.toInt(), 0xFF7A8296.toInt(), 0x225B6CFF, 0x00000000, 0x00000000);

    companion object {
        fun from(key: String?): GlassTheme = values().firstOrNull { it.key == key } ?: LIQUID
    }
}

object Ui {
    fun dp(c: Context, v: Number): Int = (v.toFloat() * c.resources.displayMetrics.density + 0.5f).toInt()

    fun rounded(c: Context, color: Int, radiusDp: Number, strokeColor: Int = 0, strokeDp: Number = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(c, radiusDp).toFloat()
            setColor(color)
            if (strokeColor != 0 && strokeDp > 0) setStroke(dp(c, strokeDp), strokeColor)
        }

    fun grad(c: Context, colors: IntArray, radiusDp: Number, ori: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR): GradientDrawable =
        GradientDrawable(ori, colors).apply {
            cornerRadius = dp(c, radiusDp).toFloat()
        }

    fun glassBg(c: Context, theme: GlassTheme, radiusDp: Number = 24): GradientDrawable {
        val topColor = ColorUtils.blend(theme.cardColor, Color.WHITE, 0.25f)
        val bottomColor = theme.cardColor
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(topColor, bottomColor)).apply {
            cornerRadius = dp(c, radiusDp).toFloat()
            if (theme != GlassTheme.MINIMAL) {
                setStroke(dp(c, 1), theme.cardStroke)
            }
        }
    }

    fun text(c: Context, s: CharSequence, sp: Float, color: Int = 0xFF1F2329.toInt(), bold: Boolean = false): TextView =
        TextView(c).apply {
            text = s
            textSize = sp
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            includeFontPadding = false
        }

    fun card(c: Context, theme: GlassTheme, padDp: Int = 16, radiusDp: Int = 22): LinearLayout =
        LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(c, padDp), dp(c, padDp), dp(c, padDp), dp(c, padDp))
            background = glassBg(c, theme, radiusDp)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                outlineAmbientShadowColor = 0x22000000
                outlineSpotShadowColor = 0x33000000
            }
            elevation = if (theme == GlassTheme.MINIMAL) dp(c, 1).toFloat() else dp(c, 4).toFloat()
        }

    fun haptic(v: View) {
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    fun pill(c: Context, s: String, bgColor: Int, textColor: Int, border: Int = 0, onClick: (() -> Unit)? = null): TextView =
        text(c, s, 12.5f, textColor, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(c, 13), dp(c, 7), dp(c, 13), dp(c, 7))
            background = rounded(c, bgColor, 99, border, if (border != 0) 1 else 0)
            if (onClick != null) setOnClickListener { v -> haptic(v); onClick() }
        }

    fun hline(c: Context, color: Int = 0x1A888888): View =
        View(c).apply {
            setBackgroundColor(color)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 1))
        }

    fun dpLp(w: Int, h: Int, topDp: Int = 0, c: Context? = null): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h).apply { if (c != null && topDp > 0) topMargin = dp(c, topDp) }

    fun lpMatch(c: Context? = null, topDp: Int = 0, bottomDp: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            if (c != null) {
                if (topDp > 0) topMargin = dp(c, topDp)
                if (bottomDp > 0) bottomMargin = dp(c, bottomDp)
            }
        }
}

object ColorUtils {
    fun blend(c1: Int, c2: Int, ratio: Float): Int {
        val r = (Color.red(c1) * (1 - ratio) + Color.red(c2) * ratio).toInt()
        val g = (Color.green(c1) * (1 - ratio) + Color.green(c2) * ratio).toInt()
        val b = (Color.blue(c1) * (1 - ratio) + Color.blue(c2) * ratio).toInt()
        val a = (Color.alpha(c1) * (1 - ratio) + Color.alpha(c2) * ratio).toInt()
        return Color.argb(a, r, g, b)
    }
}

class BackdropView(c: Context, private val theme: GlassTheme) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val g = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && theme != GlassTheme.MINIMAL) {
            setRenderEffect(RenderEffect.createBlurEffect(45f, 45f, Shader.TileMode.CLAMP))
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, w, h, theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, bg)

        if (theme != GlassTheme.MINIMAL && theme.glow1 != 0) {
            g.shader = RadialGradient(w * 0.18f, h * 0.16f, w * 0.45f, theme.glow1, 0x00000000, Shader.TileMode.CLAMP)
            canvas.drawCircle(w * 0.18f, h * 0.16f, w * 0.45f, g)
        }
        if (theme != GlassTheme.MINIMAL && theme.glow2 != 0) {
            g.shader = RadialGradient(w * 0.88f, h * 0.28f, w * 0.5f, theme.glow2, 0x00000000, Shader.TileMode.CLAMP)
            canvas.drawCircle(w * 0.88f, h * 0.28f, w * 0.5f, g)
        }
    }
}

class RoundedProgressView(c: Context, private var percent: Int, private val fillColor: Int = 0xFF5B6CFF.toInt()) : View(c) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22A0A8C0 }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = height.toFloat()
        val r = h / 2f
        canvas.drawRoundRect(0f, 0f, width.toFloat(), h, r, r, track)
        val w = width * percent.coerceIn(0, 100) / 100f
        if (w > 0f) canvas.drawRoundRect(0f, 0f, max(w, h), h, r, r, bar)
    }
}

class RingProgressView(c: Context, private val percent: Int, private val color: Int, private val labelTop: String, private val labelBottom: String) : View(c) {
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x22D97A6C; strokeCap = Paint.Cap.ROUND }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = this@RingProgressView.color; strokeCap = Paint.Cap.ROUND }
    private val t1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true; color = this@RingProgressView.color }
    private val t2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = 0xFF857A6A.toInt() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val stroke = min(width, height) * 0.12f
        bgPaint.strokeWidth = stroke
        arcPaint.strokeWidth = stroke
        val radius = min(width, height) * 0.42f - stroke / 2
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(rect, -90f, 360f, false, bgPaint)
        canvas.drawArc(rect, -90f, 360f * percent.coerceIn(0, 100) / 100f, false, arcPaint)
        t1.textSize = min(width, height) * 0.15f
        t2.textSize = min(width, height) * 0.085f
        canvas.drawText(labelTop, cx, cy + t1.textSize * 0.15f, t1)
        canvas.drawText(labelBottom, cx, cy + t1.textSize * 0.55f + t2.textSize * 0.3f, t2)
    }
}

class TrendChartView(c: Context, private val points: List<DailyStat>, private val maxDay: Int, private val accent: Int = 0xFF5B6CFF.toInt()) : View(c) {
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x185B6CFF; style = Paint.Style.FILL }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; strokeWidth = Ui.dp(c, 2.2f).toFloat(); style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1A5B6CFF; style = Paint.Style.FILL }
    private val dotOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val dotStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; strokeWidth = Ui.dp(c, 1.8f).toFloat(); style = Paint.Style.STROKE }
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x14888888; strokeWidth = Ui.dp(c, 1).toFloat() }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9AA1B2.toInt(); textSize = Ui.dp(c, 10).toFloat() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        val left = Ui.dp(context, 12).toFloat(); val right = w - Ui.dp(context, 12).toFloat()
        val top = Ui.dp(context, 14).toFloat(); val bottom = h - Ui.dp(context, 22).toFloat()
        for (i in 0..2) {
            val y = top + (bottom - top) * i / 2f
            canvas.drawLine(left, y, right, y, grid)
        }
        val dayCount = max(1, maxDay)
        val dayMap = points.associateBy { it.day }
        val maxVal = max(100L, points.maxOfOrNull { it.amountCents } ?: 100L).toFloat()
        val step = if (dayCount <= 1) 0f else (right - left) / (dayCount - 1)
        val barW = max(Ui.dp(context, 3).toFloat(), step * 0.36f)
        for (d in 1..dayCount) {
            val x = left + step * (d - 1)
            canvas.drawRoundRect(x - barW / 2, top, x + barW / 2, bottom, barW / 2, barW / 2, barPaint)
        }
        val line = Path(); val fill = Path()
        val xs = mutableListOf<Float>(); val ys = mutableListOf<Float>()
        for (d in 1..dayCount) {
            val x = left + step * (d - 1)
            val v = dayMap[d]?.amountCents ?: 0L
            val y = bottom - (bottom - top) * (v / maxVal)
            xs.add(x); ys.add(y)
            if (d == 1) { line.moveTo(x, y); fill.moveTo(x, bottom); fill.lineTo(x, y) } else { line.lineTo(x, y); fill.lineTo(x, y) }
        }
        fill.lineTo(xs.lastOrNull() ?: left, bottom); fill.close()
        canvas.drawPath(fill, fillPaint); canvas.drawPath(line, linePaint)
        for (i in xs.indices) {
            canvas.drawCircle(xs[i], ys[i], Ui.dp(context, 3.2f).toFloat(), dotOuter)
            canvas.drawCircle(xs[i], ys[i], Ui.dp(context, 3.2f).toFloat(), dotStroke)
        }
        val steps = if (dayCount <= 10) listOf(1, max(1, dayCount / 2), dayCount)
        else listOf(1, 5, 9, 13, 17, 21, 25, 29).filter { it <= dayCount }
        for (d in steps) {
            val x = left + step * (d - 1)
            canvas.drawText("%02d".format(d), x - Ui.dp(context, 6), h - Ui.dp(context, 5), txt)
        }
    }
}

class DonutChartView(c: Context, private val stats: List<CategoryStat>) : View(c) {
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val center = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1F2329.toInt(); textSize = Ui.dp(c, 20).toFloat(); textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8B93A7.toInt(); textSize = Ui.dp(c, 10).toFloat(); textAlign = Paint.Align.CENTER }
    private val colors = intArrayOf(0xFF5B6CFF.toInt(), 0xFF8B9BFF.toInt(), 0xFFF0A84B.toInt(), 0xFF53C78A.toInt(), 0xFFE96B7A.toInt(), 0xFF9C7BFF.toInt(), 0xFF4CC3D9.toInt(), 0xFFF28CB1.toInt())

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f; val cy = height / 2f
        val radius = min(width, height) * 0.34f
        val stroke = min(width, height) * 0.12f
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val total = stats.sumOf { it.amountCents }.coerceAtLeast(1L)
        arc.strokeWidth = stroke
        if (stats.isEmpty()) {
            arc.color = 0xFFEFF1F7.toInt(); canvas.drawArc(rect, 0f, 360f, false, arc)
        } else {
            var start = -90f
            for (i in stats.indices) {
                val sweep = stats[i].amountCents * 360f / total
                arc.color = colors[i % colors.size]
                canvas.drawArc(rect, start + 1.5f, max(2f, sweep - 3f), false, arc)
                start += sweep
            }
        }
        canvas.drawText("¥%.0f".format(total / 100.0), cx, cy + Ui.dp(context, 2), center)
        canvas.drawText("总支出", cx, cy + Ui.dp(context, 16), sub)
    }
}

class HeatmapView(c: Context, private val records: List<RecordItem>) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors = intArrayOf(0xFFECEEF5.toInt(), 0xFFC6CEFF.toInt(), 0xFF9CA9FF.toInt(), 0xFF7483FF.toInt(), 0xFF4F5BD5.toInt())

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cols = 7; val rows = 5
        val gap = Ui.dp(context, 4).toFloat()
        val cell = min((width - gap * (cols - 1)) / cols, (height - gap * (rows - 1)) / rows)
        val counts = IntArray(cols * rows)
        records.forEach { counts[Math.abs((it.createdAt / 86400000L).toInt()) % counts.size]++ }
        for (i in 0 until cols * rows) {
            val r = i / cols; val col = i % cols
            val l = col * (cell + gap); val t = r * (cell + gap)
            val idx = when (counts[i]) { 0 -> 0; 1 -> 1; 2 -> 2; 3 -> 3; else -> 4 }
            p.color = colors[idx]
            canvas.drawRoundRect(l, t, l + cell, t + cell, 7f, 7f, p)
        }
    }
}

class NavIconView(c: Context, private val type: Int, var active: Boolean, private val colorInactive: Int, private val colorActive: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = Ui.dp(c, 1.8f).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        p.color = if (active) colorActive else colorInactive
        val l = w * 0.2f; val r = w * 0.8f; val t = h * 0.2f; val b = h * 0.8f
        when (type) {
            0 -> { canvas.drawRoundRect(l, t, r, b, 5f, 5f, p); canvas.drawLine(l + w * 0.1f, t + h * 0.28f, r - w * 0.1f, t + h * 0.28f, p); canvas.drawLine(l + w * 0.1f, t + h * 0.5f, r - w * 0.1f, t + h * 0.5f, p) }
            1 -> { canvas.drawCircle(w * 0.5f, h * 0.5f, w * 0.27f, p); canvas.drawLine(w * 0.5f, h * 0.23f, w * 0.5f, h * 0.5f, p); canvas.drawLine(w * 0.5f, h * 0.5f, w * 0.75f, h * 0.5f, p) }
            2 -> { canvas.drawRoundRect(l, t + h * 0.08f, r, b - h * 0.08f, 5f, 5f, p); canvas.drawCircle(r - w * 0.07f, h * 0.5f, w * 0.035f, p) }
            else -> { canvas.drawCircle(w * 0.5f, h * 0.36f, w * 0.14f, p); canvas.drawArc(w * 0.25f, h * 0.52f, w * 0.75f, h * 0.92f, 200f, 140f, false, p) }
        }
    }
}

class FeatureIconView(c: Context, private val type: Int, private val tint: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint; style = Paint.Style.STROKE; strokeWidth = Ui.dp(c, 1.8f).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val bgp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.blend(tint, Color.WHITE, 0.86f); style = Paint.Style.FILL }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f
        val s = min(w, h) * 0.36f
        canvas.drawRoundRect(cx - s, cy - s, cx + s, cy + s, Ui.dp(context, 14).toFloat(), Ui.dp(context, 14).toFloat(), bgp)
        when (type) {
            0 -> { canvas.drawCircle(cx, cy, s * 0.45f, p); canvas.drawLine(cx, cy, cx, cy - s * 0.45f, p) }
            1 -> { canvas.drawRoundRect(cx - s * 0.45f, cy - s * 0.32f, cx + s * 0.45f, cy + s * 0.35f, 4f, 4f, p) }
            2 -> { canvas.drawLine(cx, cy - s * 0.42f, cx, cy + s * 0.1f, p); canvas.drawLine(cx - s * 0.25f, cy - s * 0.15f, cx, cy + s * 0.1f, p); canvas.drawLine(cx + s * 0.25f, cy - s * 0.15f, cx, cy + s * 0.1f, p) }
            3 -> { canvas.drawCircle(cx, cy, s * 0.42f, p); canvas.drawLine(cx - s * 0.15f, cy, cx + s * 0.15f, cy, p); canvas.drawLine(cx, cy - s * 0.15f, cx, cy + s * 0.15f, p) }
            4 -> { canvas.drawRoundRect(cx - s * 0.42f, cy - s * 0.42f, cx + s * 0.42f, cy + s * 0.42f, 4f, 4f, p); canvas.drawLine(cx, cy - s * 0.2f, cx, cy + s * 0.2f, p) }
            5 -> { canvas.drawRoundRect(cx - s * 0.42f, cy - s * 0.26f, cx + s * 0.42f, cy + s * 0.26f, 5f, 5f, p); canvas.drawCircle(cx + s * 0.18f, cy, s * 0.05f, p) }
            6 -> { canvas.drawLine(cx - s * 0.35f, cy, cx + s * 0.35f, cy, p) }
            7 -> { canvas.drawCircle(cx, cy, s * 0.22f, p); canvas.drawArc(cx - s * 0.36f, cy, cx + s * 0.36f, cy + s * 0.55f, 20f, 140f, false, p) }
            else -> { canvas.drawCircle(cx, cy, s * 0.32f, p); canvas.drawCircle(cx, cy, s * 0.1f, p) }
        }
    }
}
