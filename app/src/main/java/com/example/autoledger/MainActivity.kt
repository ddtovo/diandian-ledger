package com.example.autoledger

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToLong

class MainActivity : Activity() {
    private lateinit var contentContainer: FrameLayout
    private lateinit var navBar: LinearLayout
    private var currentTab = 0
    private var currentCalendar: Calendar = Calendar.getInstance()
    private var budgetCents: Long = 300000L
    private var ledgerName: String = "日常账本"
    private var statsMode: String = "月"
    private var trendMode: String = "支出"
    private var categoryMode: String = "支出"
    private var assetSubTab = 0
    private var customStart = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
    private var customEnd = System.currentTimeMillis()
    private val prefs by lazy { getSharedPreferences("ledger_prefs", Context.MODE_PRIVATE) }
    private val REQ_ALIPAY = 1001
    private val REQ_EXPORT = 1002
    private val navTitles = listOf("账单", "统计", "资产", "我的")
    private val navIcons = listOf("📋", "📊", "💼", "👤")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        budgetCents = prefs.getLong("budget_cents", 300000L)
        ledgerName = prefs.getString("ledger_name", "日常账本") ?: "日常账本"
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFFF4F6FB.toInt()) }
        contentContainer = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        root.addView(contentContainer)
        navBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Color.WHITE); setPadding(0, 12, 0, 18) }
        root.addView(navBar)
        setContentView(root)
        buildNavBar(); showTab(currentTab)
    }

    override fun onResume() { super.onResume(); showTab(currentTab) }

    private fun buildNavBar() {
        navBar.removeAllViews()
        for (i in navTitles.indices) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { currentTab = i; showTab(i) }
            }
            item.addView(TextView(this).apply { text = navIcons[i]; textSize = 20f; gravity = Gravity.CENTER })
            item.addView(TextView(this).apply { text = navTitles[i]; textSize = 12f; gravity = Gravity.CENTER; setTextColor(if (currentTab == i) 0xFF4F5BD5.toInt() else 0xFF888888.toInt()) })
            navBar.addView(item)
        }
    }

    private fun showTab(tab: Int) {
        currentTab = tab; buildNavBar(); contentContainer.removeAllViews()
        when (tab) {
            0 -> contentContainer.addView(buildBillPage())
            1 -> contentContainer.addView(buildStatsPage())
            2 -> contentContainer.addView(buildAssetsPage())
            3 -> contentContainer.addView(buildMinePage())
        }
    }

    private fun monthRange(cal: Calendar): Pair<Long, Long> {
        val c = cal.clone() as Calendar
        c.set(Calendar.DAY_OF_MONTH, 1); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        val start = c.timeInMillis; c.add(Calendar.MONTH, 1)
        return Pair(start, c.timeInMillis)
    }

    private fun statsRange(): Pair<Long, Long> {
        return when (statsMode) {
            "周" -> {
                val c = currentCalendar.clone() as Calendar
                c.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0)
                val start = c.timeInMillis; c.add(Calendar.DAY_OF_YEAR, 7); Pair(start, c.timeInMillis)
            }
            "年" -> {
                val c = currentCalendar.clone() as Calendar
                c.set(Calendar.DAY_OF_YEAR, 1); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0)
                val start = c.timeInMillis; c.add(Calendar.YEAR, 1); Pair(start, c.timeInMillis)
            }
            "自定义" -> Pair(customStart, customEnd + 86400000L)
            else -> monthRange(currentCalendar)
        }
    }

    private fun roundedBg(color: Int, radius: Float) = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; setColor(color); cornerRadius = radius }

    private fun buildBillPage(): View {
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFFE8ECFF.toInt(), 0xFFF4F6FB.toInt()))
            setPadding(36, 28, 36, 24)
        }
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(TextView(this).apply {
            text = "$ledgerName ▾"; textSize = 20f; setTypeface(typeface, Typeface.BOLD); setTextColor(0xFF1A1A1A.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showLedgerDialog() }
        })
        topRow.addView(TextView(this).apply {
            text = "年度总结"; textSize = 12f; setTextColor(Color.WHITE); background = roundedBg(0xFFE57373.toInt(), 16f); setPadding(16, 8, 16, 8)
            setOnClickListener { showYearSummaryDialog() }
        })
        topRow.addView(TextView(this).apply { text = "  📅"; textSize = 20f; setOnClickListener { currentTab = 1; showTab(1) } })
        header.addView(topRow)

        val monthRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 18, 0, 4) }
        monthRow.addView(TextView(this).apply { text = "‹"; textSize = 26f; setPadding(0, 0, 18, 0); setOnClickListener { currentCalendar.add(Calendar.MONTH, -1); showTab(0) } })
        monthRow.addView(TextView(this).apply { text = "${currentCalendar.get(Calendar.MONTH) + 1}月支出 ▾"; textSize = 16f; setTextColor(0xFF333333.toInt()); setOnClickListener { showMonthPicker() } })
        monthRow.addView(TextView(this).apply { text = "›"; textSize = 26f; setPadding(18, 0, 0, 0); setOnClickListener { currentCalendar.add(Calendar.MONTH, 1); showTab(0) } })
        header.addView(monthRow)

        val (startMs, endMs) = monthRange(currentCalendar)
        val db = DbHelper(this)
        val summary = db.monthSummary(startMs, endMs, ledgerName)
        header.addView(TextView(this).apply { text = "¥%.2f".format(summary.totalExpense / 100.0); textSize = 42f; setTypeface(typeface, Typeface.BOLD); setTextColor(0xFF111111.toInt()); setPadding(0, 8, 0, 6) })
        val balance = summary.totalIncome - summary.totalExpense
        header.addView(TextView(this).apply { text = "总收入: %.2f   |   月结余: %.2f".format(summary.totalIncome / 100.0, balance / 100.0); textSize = 14f; setTextColor(0xFF555555.toInt()) })

        val budgetCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 18f); setPadding(28, 20, 28, 20)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 18 }
        }
        val percent = if (budgetCents <= 0) 0 else (summary.totalExpense * 100 / budgetCents).toInt()
        val over = summary.totalExpense - budgetCents
        val budgetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        budgetRow.addView(TextView(this).apply { text = "本月预算"; textSize = 14f; setTextColor(0xFF666666.toInt()) })
        budgetRow.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000; progress = (percent.coerceIn(0, 150) * 10)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 16; rightMargin = 16 }
        })
        budgetRow.addView(TextView(this).apply { text = "${percent}%"; textSize = 13f; setTextColor(if (percent > 100) 0xFFE5484D.toInt() else 0xFF5B6CFF.toInt()); setPadding(0, 0, 16, 0) })
        budgetRow.addView(TextView(this).apply { text = if (over > 0) "超支: %.2f".format(over / 100.0) else "剩余: %.2f".format((-over) / 100.0); textSize = 13f; setTextColor(if (over > 0) 0xFFE5484D.toInt() else 0xFF666666.toInt()); setOnClickListener { showBudgetDialog() } })
        budgetCard.addView(budgetRow); header.addView(budgetCard)

        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = roundedBg(0xFFEEF2FF.toInt(), 18f); setPadding(28, 20, 28, 20)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 14 }
        }
        banner.addView(TextView(this).apply { text = "“攒点儿”功能新上线！\n本月结余可以攒起来"; textSize = 14f; setTextColor(0xFF333333.toInt()); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        banner.addView(TextView(this).apply { text = "去攒点"; textSize = 13f; setTextColor(Color.WHITE); background = roundedBg(0xFF5B6CFF.toInt(), 20f); setPadding(20, 10, 20, 10); setOnClickListener { showSavingGoalDialog(balance) } })
        header.addView(banner)
        page.addView(header)

        val scroll = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        val listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 12, 28, 120) }
        scroll.addView(listContainer); page.addView(scroll)

        val records = db.listByRange(startMs, endMs, ledgerName)
        if (records.isEmpty()) {
            listContainer.addView(TextView(this).apply { text = "这个月还没有记录。\n支付宝付款会自动读屏弹窗；微信付款走通知弹窗。也可点底部“记一笔”。"; textSize = 15f; setTextColor(0xFF888888.toInt()); setPadding(0, 40, 0, 0) })
        } else {
            val grouped = LinkedHashMap<String, MutableList<RecordItem>>()
            val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
            for (r in records) grouped.getOrPut(dayFmt.format(Date(r.createdAt))) { mutableListOf() }.add(r)
            val headerFmt = SimpleDateFormat("MM/dd EEEE", Locale.CHINA); val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
            for ((dayKey, items) in grouped) {
                val dayDate = dayFmt.parse(dayKey) ?: Date()
                val dayExpense = items.filter { it.direction != "income" }.sumOf { it.amountCents }
                val dayIncome = items.filter { it.direction == "income" }.sumOf { it.amountCents }
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 20f); setPadding(24, 20, 24, 12)
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 18 }
                }
                val dayHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                dayHeader.addView(TextView(this).apply { text = headerFmt.format(dayDate); textSize = 16f; setTypeface(typeface, Typeface.BOLD); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
                dayHeader.addView(TextView(this).apply { text = "支 %.2f | 收 %.2f".format(dayExpense / 100.0, dayIncome / 100.0); textSize = 12f; setTextColor(0xFF888888.toInt()) })
                card.addView(dayHeader)

                for (item in items) {
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 18, 0, 18) }
                    val icon = PaymentParser.categoryIcons[item.category] ?: "📦"
                    row.addView(TextView(this).apply { text = icon; textSize = 22f; gravity = Gravity.CENTER; background = roundedBg(0xFFF2F4FA.toInt(), 40f); layoutParams = LinearLayout.LayoutParams(80, 80) })
                    val mid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(18, 0, 8, 0); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                    mid.addView(TextView(this).apply { text = item.category; textSize = 16f; setTypeface(typeface, Typeface.BOLD); setTextColor(0xFF222222.toInt()) })
                    val sub = listOf(timeFmt.format(Date(item.createdAt)), item.merchant.takeIf { it.isNotBlank() && it != "未知商户" } ?: "", item.note.takeIf { it.isNotBlank() && it != item.merchant } ?: "").filter { it.isNotEmpty() }.joinToString(" | ")
                    mid.addView(TextView(this).apply { text = sub; textSize = 12f; setTextColor(0xFF888888.toInt()) })
                    row.addView(mid)
                    val sign = if (item.direction == "income") "+" else "-"
                    row.addView(TextView(this).apply { text = "$sign%.2f".format(item.amountCents / 100.0); textSize = 17f; setTypeface(typeface, Typeface.BOLD); setTextColor(if (item.direction == "income") 0xFF2E9E5B.toInt() else 0xFF222222.toInt()); setOnClickListener { confirmDelete(item) } })
                    card.addView(row)
                }
                listContainer.addView(card)
            }
        }

        val fab = TextView(this).apply {
            text = "✎ 记一笔"; textSize = 16f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = roundedBg(0xFF5B6CFF.toInt(), 60f); setPadding(36, 18, 36, 18)
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; bottomMargin = 24 }
            setOnClickListener { showManualDialog() }
        }
        val wrapper = FrameLayout(this); wrapper.addView(page, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)); wrapper.addView(fab)
        return wrapper
    }

    private fun buildStatsPage(): View {
        val scroll = ScrollView(this); val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 40) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(TextView(this).apply { text = "统计"; textSize = 22f; setTypeface(typeface, Typeface.BOLD); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        top.addView(TextView(this).apply { text = "$ledgerName ▾"; textSize = 15f; setTextColor(0xFF444444.toInt()); setOnClickListener { showLedgerDialog() } })
        root.addView(top)

        val seg = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; background = roundedBg(0xFFE9ECF5.toInt(), 24f); setPadding(8, 8, 8, 8); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 18 } }
        for (t in listOf("周", "月", "年", "自定义")) {
            seg.addView(TextView(this).apply {
                text = t; textSize = 14f; gravity = Gravity.CENTER; setPadding(0, 10, 0, 10); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                if (t == statsMode) { background = roundedBg(Color.WHITE, 18f); setTypeface(typeface, Typeface.BOLD) }
                setOnClickListener { statsMode = t; if (t == "自定义") showCustomRangeDialog() else showTab(1) }
            })
        }
        root.addView(seg)

        val monthRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, 22, 0, 16) }
        monthRow.addView(TextView(this).apply { text = "‹"; textSize = 24f; setPadding(24, 0, 24, 0); setOnClickListener { currentCalendar.add(Calendar.MONTH, -1); showTab(1) } })
        val label = when (statsMode) {
            "周" -> "${currentCalendar.get(Calendar.YEAR)}年第${currentCalendar.get(Calendar.WEEK_OF_YEAR)}周"
            "年" -> "${currentCalendar.get(Calendar.YEAR)}年"
            "自定义" -> "${SimpleDateFormat("MM/dd", Locale.CHINA).format(Date(customStart))}-${SimpleDateFormat("MM/dd", Locale.CHINA).format(Date(customEnd))}"
            else -> "${currentCalendar.get(Calendar.YEAR)}年${currentCalendar.get(Calendar.MONTH) + 1}月"
        }
        monthRow.addView(TextView(this).apply { text = label; textSize = 18f; setTypeface(typeface, Typeface.BOLD) })
        monthRow.addView(TextView(this).apply { text = "›"; textSize = 24f; setPadding(24, 0, 24, 0); setOnClickListener { currentCalendar.add(Calendar.MONTH, 1); showTab(1) } })
        root.addView(monthRow)

        val (startMs, endMs) = statsRange(); val db = DbHelper(this); val summary = db.monthSummary(startMs, endMs, ledgerName)
        val sumCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 20f); setPadding(24, 24, 24, 24) }
        val cols = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addCol(lbl: String, valStr: String, color: Int) {
            val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            c.addView(TextView(this).apply { text = valStr; textSize = 18f; setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER })
            c.addView(TextView(this).apply { text = "● $lbl"; textSize = 12f; setTextColor(color); gravity = Gravity.CENTER; setPadding(0, 6, 0, 0) })
            cols.addView(c)
        }
        addCol("支出", "%.2f".format(summary.totalExpense / 100.0), 0xFF5B6CFF.toInt())
        addCol("收入", "%.2f".format(summary.totalIncome / 100.0), 0xFFD99A26.toInt())
        addCol("结余", "%.2f".format((summary.totalIncome - summary.totalExpense) / 100.0), 0xFF2E9E5B.toInt())
        sumCard.addView(cols); root.addView(sumCard)

        val trendCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 20f); setPadding(24, 22, 24, 22); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 18 } }
        val trendHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        trendHead.addView(TextView(this).apply { text = "每日趋势"; textSize = 17f; setTypeface(typeface, Typeface.BOLD); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        for (m in listOf("支出", "收入", "结余")) {
            trendHead.addView(TextView(this).apply {
                text = m; textSize = 13f; setPadding(16, 6, 16, 6)
                if (m == trendMode) { setTextColor(0xFF5B6CFF.toInt()); setTypeface(typeface, Typeface.BOLD) } else setTextColor(0xFF888888.toInt())
                setOnClickListener { trendMode = m; showTab(1) }
            })
        }
        trendCard.addView(trendHead)
        val dir = if (trendMode == "收入") "income" else "expense"
        val daily = if (trendMode == "结余") {
            val exp = db.dailyStats(startMs, endMs, "expense", ledgerName).associateBy { it.day }
            val inc = db.dailyStats(startMs, endMs, "income", ledgerName).associateBy { it.day }
            (exp.keys + inc.keys).distinct().map { d -> DailyStat(d, ((inc[d]?.amountCents ?: 0L) - (exp[d]?.amountCents ?: 0L)).coerceAtLeast(0L)) }
        } else db.dailyStats(startMs, endMs, dir, ledgerName)
        val daysCount = if (statsMode == "年") 12 else currentCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        trendCard.addView(TrendChartView(this, daily, daysCount).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 360).apply { topMargin = 16 } })
        root.addView(trendCard)

        val catCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 20f); setPadding(24, 22, 24, 22); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 18 } }
        val catHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        catHead.addView(TextView(this).apply { text = "分类构成"; textSize = 17f; setTypeface(typeface, Typeface.BOLD); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        for (m in listOf("支出", "收入")) {
            catHead.addView(TextView(this).apply {
                text = m; textSize = 13f; setPadding(16, 6, 16, 6)
                if (m == categoryMode) { setTextColor(0xFF5B6CFF.toInt()); setTypeface(typeface, Typeface.BOLD) } else setTextColor(0xFF888888.toInt())
                setOnClickListener { categoryMode = m; showTab(1) }
            })
        }
        catCard.addView(catHead)
        val catDir = if (categoryMode == "收入") "income" else "expense"
        val stats = db.categoryStats(startMs, endMs, catDir, ledgerName)
        catCard.addView(DonutChartView(this, stats).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 300).apply { topMargin = 12 } })
        val totalCat = stats.sumOf { it.amountCents }.coerceAtLeast(1L)
        for (s in stats) {
            val icon = PaymentParser.categoryIcons[s.category] ?: "📦"
            val ratio = (s.amountCents * 100 / totalCat).toInt()
            catCard.addView(TextView(this).apply { text = "$icon ${s.category}    ¥%.2f  ($ratio%)".format(s.amountCents / 100.0); textSize = 14f; setPadding(0, 8, 0, 4) })
            catCard.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progress = (s.amountCents * 1000 / totalCat).toInt().coerceIn(0, 1000) })
        }
        root.addView(catCard)

        val merchants = db.merchantStats(startMs, endMs, ledgerName)
        if (merchants.isNotEmpty()) {
            val mCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 20f); setPadding(24, 22, 24, 22); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 18 } }
            mCard.addView(TextView(this).apply { text = "商户排行 TOP10"; textSize = 17f; setTypeface(typeface, Typeface.BOLD); setPadding(0, 0, 0, 12) })
            merchants.forEachIndexed { idx, m ->
                mCard.addView(TextView(this).apply { text = "${idx + 1}. ${m.merchant}    ¥%.2f (${m.count}笔)".format(m.amountCents / 100.0); textSize = 14f; setPadding(0, 8, 0, 8) })
            }
            root.addView(mCard)
        }
        scroll.addView(root); return scroll
    }

    private fun buildAssetsPage(): View {
        val scroll = ScrollView(this); val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 40) }
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, 18) }
        tabRow.addView(TextView(this).apply {
            text = "资金资产"; textSize = 18f; setTypeface(typeface, Typeface.BOLD); setPadding(0, 8, 28, 8)
            setTextColor(if (assetSubTab == 0) 0xFF4F5BD5.toInt() else 0xFF888888.toInt())
            setOnClickListener { assetSubTab = 0; showTab(2) }
        })
        tabRow.addView(TextView(this).apply {
            text = "物品与订阅"; textSize = 18f; setTypeface(typeface, Typeface.BOLD); setPadding(0, 8, 28, 8)
            setTextColor(if (assetSubTab == 1) 0xFF4F5BD5.toInt() else 0xFF888888.toInt())
            setOnClickListener { assetSubTab = 1; showTab(2) }
        })
        root.addView(tabRow)

        val db = DbHelper(this)
        if (assetSubTab == 0) {
            val accounts = db.listAccounts()
            val totalAssets = accounts.sumOf { if (it.balanceCents > 0) it.balanceCents else 0L }
            val totalDebt = accounts.sumOf { if (it.balanceCents < 0) -it.balanceCents else 0L }
            val net = totalAssets - totalDebt
            val netCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 22f); setPadding(28, 26, 28, 26) }
            netCard.addView(TextView(this).apply { text = "净资产 (元)"; textSize = 14f; setTextColor(0xFF777777.toInt()) })
            netCard.addView(TextView(this).apply { text = "¥%.2f".format(net / 100.0); textSize = 34f; setTypeface(typeface, Typeface.BOLD); setPadding(0, 8, 0, 14) })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(TextView(this).apply { text = "资产\n%.2f".format(totalAssets / 100.0); textSize = 14f; setTextColor(0xFFD99A26.toInt()); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            row.addView(TextView(this).apply { text = "负债\n%.2f".format(totalDebt / 100.0); textSize = 14f; setTextColor(0xFF5B6CFF.toInt()); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            netCard.addView(row); root.addView(netCard)

            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 24, 0, 12) }
            head.addView(TextView(this).apply { text = "我的账户 ${accounts.size}个账户"; textSize = 17f; setTypeface(typeface, Typeface.BOLD); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            head.addView(Button(this).apply { text = "+ 添加账户"; setOnClickListener { showAddAccountDialog() } })
            root.addView(head)

            val accCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 20f); setPadding(24, 18, 24, 18) }
            for (acc in accounts) {
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 16, 0, 16) }
                r.addView(TextView(this).apply { text = "💳"; textSize = 20f; gravity = Gravity.CENTER; background = roundedBg(0xFFF2F4FA.toInt(), 40f); layoutParams = LinearLayout.LayoutParams(72, 72) })
                val mid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 0, 8, 0); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                mid.addView(TextView(this).apply { text = acc.name + if (acc.isDefault) " (默认)" else ""; textSize = 16f; setTypeface(typeface, Typeface.BOLD) })
                mid.addView(TextView(this).apply { text = acc.subtitle; textSize = 12f; setTextColor(0xFF888888.toInt()) })
                r.addView(mid)
                r.addView(TextView(this).apply { text = "¥%.2f >".format(acc.balanceCents / 100.0); textSize = 16f; setTypeface(typeface, Typeface.BOLD); setOnClickListener { showEditBalanceDialog(acc) } })
                accCard.addView(r)
            }
            root.addView(accCard)
        } else {
            val subs = db.listSubscriptions()
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, 12) }
            head.addView(TextView(this).apply { text = "我的订阅 ${subs.size}项"; textSize = 17f; setTypeface(typeface, Typeface.BOLD); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            head.addView(Button(this).apply { text = "+ 添加订阅"; setOnClickListener { showAddSubscriptionDialog() } })
            root.addView(head)

            val subCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 20f); setPadding(24, 18, 24, 18) }
            if (subs.isEmpty()) subCard.addView(TextView(this).apply { text = "暂无订阅记录"; textSize = 14f; setTextColor(0xFF888888.toInt()) })
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
            for (s in subs) {
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 16, 0, 16) }
                r.addView(TextView(this).apply { text = "🔁"; textSize = 20f; gravity = Gravity.CENTER; background = roundedBg(0xFFF2F4FA.toInt(), 40f); layoutParams = LinearLayout.LayoutParams(72, 72) })
                val mid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 0, 8, 0); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                mid.addView(TextView(this).apply { text = s.name; textSize = 16f; setTypeface(typeface, Typeface.BOLD) })
                mid.addView(TextView(this).apply { text = "下次: ${fmt.format(Date(s.nextDateMs))} · 每${s.cycleDays}天 · ${s.note}"; textSize = 12f; setTextColor(0xFF888888.toInt()) })
                r.addView(mid)
                r.addView(TextView(this).apply { text = "¥%.2f".format(s.amountCents / 100.0); textSize = 16f; setTypeface(typeface, Typeface.BOLD) })
                r.addView(Button(this).apply { text = "删"; setOnClickListener { db.deleteSubscription(s.id); showTab(2) } })
                subCard.addView(r)
            }
            root.addView(subCard)
        }
        scroll.addView(root); return scroll
    }

    private fun buildMinePage(): View {
        val scroll = ScrollView(this); val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 28, 28, 40) }
        val db = DbHelper(this); val count = db.totalCount()
        val profileCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 22f); setPadding(28, 24, 28, 24) }
        val pRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        pRow.addView(TextView(this).apply { text = "🐱"; textSize = 24f; gravity = Gravity.CENTER; background = roundedBg(0xFFE8F5E9.toInt(), 60f); layoutParams = LinearLayout.LayoutParams(88, 88) })
        val pMid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 0, 0, 0); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        pMid.addView(TextView(this).apply { text = "点点头"; textSize = 18f; setTypeface(typeface, Typeface.BOLD) })
        pMid.addView(TextView(this).apply { text = "已自动记账，共记录${count}笔"; textSize = 13f; setTextColor(0xFF777777.toInt()) })
        pRow.addView(pMid); pRow.addView(TextView(this).apply { text = ">"; textSize = 18f; setTextColor(0xFF999999.toInt()) })
        profileCard.addView(pRow); root.addView(profileCard)

        val calCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 22f); setPadding(24, 22, 24, 22); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 18 } }
        calCard.addView(TextView(this).apply { text = "收支日历"; textSize = 17f; setTypeface(typeface, Typeface.BOLD) })
        calCard.addView(HeatmapView(this, db.listAll()).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 260).apply { topMargin = 16 } })
        calCard.addView(TextView(this).apply { text = "${count} 笔"; textSize = 22f; setTypeface(typeface, Typeface.BOLD); setPadding(0, 12, 0, 0) })
        root.addView(calCard)

        val funcCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Color.WHITE, 22f); setPadding(24, 22, 24, 22); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 18 } }
        funcCard.addView(TextView(this).apply { text = "常用功能"; textSize = 17f; setTypeface(typeface, Typeface.BOLD); setPadding(0, 0, 0, 16) })

        val funcs: List<Pair<String, () -> Unit>> = listOf(
            "自动记账" to { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            "账本管理" to { showLedgerDialog() },
            "分类管理" to { showCategoryHelpDialog() },
            "标签管理" to { showTagDialog() },
            "预算管理" to { showBudgetDialog() },
            "导入账单" to { pickAlipayFile() },
            "导出账单" to { exportCsv() },
            "权限设置" to { openPermissionSettings() }
        )
        val icons = listOf("⚡", "📒", "🏷️", "🔖", "📊", "📥", "📤", "⚙️")
        for (rowIndex in 0 until 2) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in 0 until 4) {
                val idx = rowIndex * 4 + col
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setPadding(0, 18, 0, 18); setOnClickListener { funcs[idx].second() }
                }
                cell.addView(TextView(this).apply { text = icons[idx]; textSize = 22f; gravity = Gravity.CENTER; background = roundedBg(0xFFF4F6FB.toInt(), 20f); layoutParams = LinearLayout.LayoutParams(96, 96) })
                cell.addView(TextView(this).apply { text = funcs[idx].first; textSize = 12f; gravity = Gravity.CENTER; setPadding(0, 8, 0, 0) })
                row.addView(cell)
            }
            funcCard.addView(row)
        }
        root.addView(funcCard)
        scroll.addView(root); return scroll
    }

    private fun openPermissionSettings() {
        AlertDialog.Builder(this).setTitle("权限设置").setItems(arrayOf("开启无障碍（支付宝自动弹窗）", "开启通知使用权（微信弹窗）", "开启悬浮窗权限", "清空所有账单")) { _, which ->
            when (which) {
                0 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                1 -> startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                2 -> startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                3 -> confirmClearAll()
            }
        }.show()
    }

    private fun showLedgerDialog() {
        val ledgers = listOf("日常账本", "旅行账本", "宠物账本", "工作账本")
        AlertDialog.Builder(this).setTitle("选择或管理账本")
            .setItems((ledgers + "修改当前账本名称").toTypedArray()) { _, which ->
                if (which < ledgers.size) { ledgerName = ledgers[which]; prefs.edit().putString("ledger_name", ledgerName).apply(); showTab(currentTab) }
                else renameLedgerDialog()
            }.show()
    }

    private fun renameLedgerDialog() {
        val input = EditText(this).apply { setText(ledgerName) }
        AlertDialog.Builder(this).setTitle("修改账本名称").setView(input).setPositiveButton("保存") { _, _ ->
            ledgerName = input.text.toString().ifBlank { "日常账本" }
            prefs.edit().putString("ledger_name", ledgerName).apply(); showTab(0)
        }.setNegativeButton("取消", null).show()
    }

    private fun showMonthPicker() {
        val months = arrayOf("1月","2月","3月","4月","5月","6月","7月","8月","9月","10月","11月","12月")
        AlertDialog.Builder(this).setTitle("选择月份").setItems(months) { _, which -> currentCalendar.set(Calendar.MONTH, which); showTab(currentTab) }.show()
    }

    private fun showBudgetDialog() {
        val input = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText((budgetCents / 100.0).toString()) }
        AlertDialog.Builder(this).setTitle("设置本月预算（元）").setView(input).setPositiveButton("保存") { _, _ ->
            val v = input.text.toString().toDoubleOrNull()
            if (v != null && v >= 0) { budgetCents = (v * 100).roundToLong(); prefs.edit().putLong("budget_cents", budgetCents).apply(); showTab(currentTab) }
        }.setNegativeButton("取消", null).show()
    }

    private fun showCustomRangeDialog() {
        val c = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d -> c.set(y, m, d); customStart = c.timeInMillis; showTab(1) }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        customEnd = System.currentTimeMillis()
    }

    private fun showManualDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 10) }
        var direction = "expense"
        val dirBtn = Button(this).apply { text = "当前：支出（点击切换）"; setOnClickListener { direction = if (direction == "expense") "income" else "expense"; text = if (direction == "expense") "当前：支出（点击切换）" else "当前：收入（点击切换）" } }
        layout.addView(dirBtn)
        val amountInput = EditText(this).apply { hint = "金额，例如 15.20"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL }
        layout.addView(amountInput)
        val noteInput = EditText(this).apply { hint = "商户 / 备注（选填）" }
        layout.addView(noteInput)
        val spinner = Spinner(this)
        val cats = PaymentParser.allCategories
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, cats).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        layout.addView(spinner)

        AlertDialog.Builder(this).setTitle("记一笔").setView(layout).setPositiveButton("保存") { _, _ ->
            val amount = amountInput.text.toString().toDoubleOrNull()
            if (amount == null || amount <= 0) { Toast.makeText(this, "金额不对", Toast.LENGTH_SHORT).show(); return@setPositiveButton }
            val cents = (amount * 100).roundToLong()
            var cat = cats.getOrElse(spinner.selectedItemPosition) { "其他" }
            if (direction == "income" && !PaymentParser.incomeCategories.contains(cat)) cat = "收入"
            val note = noteInput.text.toString().trim()
            DbHelper(this).insert(cents, direction, note.ifEmpty { "手动记账" }, note, "手动", cat, ledger = ledgerName)
            showTab(0)
        }.setNegativeButton("取消", null).show()
    }

    private fun confirmDelete(item: RecordItem) {
        AlertDialog.Builder(this).setTitle("删除记录").setMessage("${item.category} ¥%.2f\n确定删除？".format(item.amountCents / 100.0))
            .setPositiveButton("删除") { _, _ -> DbHelper(this).delete(item.id); showTab(currentTab) }
            .setNegativeButton("取消", null).show()
    }

    private fun confirmClearAll() {
        AlertDialog.Builder(this).setTitle("清空所有账单").setMessage("不可恢复，确定吗？").setPositiveButton("清空") { _, _ ->
            DbHelper(this).clearAll(); Toast.makeText(this, "已清空", Toast.LENGTH_SHORT).show(); showTab(0)
        }.setNegativeButton("取消", null).show()
    }

    private fun showAddAccountDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 10) }
        val nameInput = EditText(this).apply { hint = "账户名，如 招商银行" }
        val subInput = EditText(this).apply { hint = "副标题，如 储蓄卡余额" }
        val balInput = EditText(this).apply { hint = "余额，例如 100.00"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL }
        layout.addView(nameInput); layout.addView(subInput); layout.addView(balInput)
        AlertDialog.Builder(this).setTitle("添加账户").setView(layout).setPositiveButton("保存") { _, _ ->
            val name = nameInput.text.toString().trim().ifEmpty { "新账户" }
            val sub = subInput.text.toString().trim().ifEmpty { "账户余额" }
            val d = balInput.text.toString().toDoubleOrNull() ?: 0.0
            DbHelper(this).addAccount(name, sub, (d * 100).roundToLong()); showTab(2)
        }.setNegativeButton("取消", null).show()
    }

    private fun showEditBalanceDialog(acc: AccountItem) {
        val input = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText("%.2f".format(acc.balanceCents / 100.0)) }
        AlertDialog.Builder(this).setTitle("修改 ${acc.name} 余额").setView(input).setPositiveButton("保存") { _, _ ->
            val d = input.text.toString().toDoubleOrNull() ?: return@setPositiveButton
            DbHelper(this).updateAccountBalance(acc.id, (d * 100).roundToLong()); showTab(2)
        }.setNegativeButton("取消", null).show()
    }

    private fun showAddSubscriptionDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 10) }
        val nameInput = EditText(this).apply { hint = "订阅名，如 视频会员" }
        val amtInput = EditText(this).apply { hint = "金额，例如 25.00"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL }
        val cycleInput = EditText(this).apply { hint = "周期天数，默认30"; inputType = InputType.TYPE_CLASS_NUMBER; setText("30") }
        val noteInput = EditText(this).apply { hint = "备注" }
        layout.addView(nameInput); layout.addView(amtInput); layout.addView(cycleInput); layout.addView(noteInput)
        AlertDialog.Builder(this).setTitle("添加订阅").setView(layout).setPositiveButton("保存") { _, _ ->
            val name = nameInput.text.toString().trim().ifEmpty { "订阅" }
            val amt = (amtInput.text.toString().toDoubleOrNull() ?: 0.0).let { (it * 100).roundToLong() }
            val days = cycleInput.text.toString().toIntOrNull() ?: 30
            val note = noteInput.text.toString().trim()
            DbHelper(this).addSubscription(name, amt, days, System.currentTimeMillis() + days * 86400000L, note); showTab(2)
        }.setNegativeButton("取消", null).show()
    }

    private fun showCategoryHelpDialog() {
        AlertDialog.Builder(this).setTitle("分类管理")
            .setMessage("内置分类（支出）：\n" + PaymentParser.allCategories.joinToString("、") + "\n\n收入分类：\n" + PaymentParser.incomeCategories.joinToString("、"))
            .setPositiveButton("知道了", null).show()
    }

    private fun showTagDialog() {
        val input = EditText(this).apply { hint = "输入标签备注，例如 报销、出差" }
        AlertDialog.Builder(this).setTitle("标签管理").setView(input).setPositiveButton("存为备注") { _, _ ->
            val tag = input.text.toString().trim()
            if (tag.isNotEmpty()) { DbHelper(this).insert(0, "expense", "标签备注", tag, "手动", "其他", tag = tag); Toast.makeText(this, "已记录", Toast.LENGTH_SHORT).show() }
        }.setNegativeButton("取消", null).show()
    }

    private fun showYearSummaryDialog() {
        val cal = Calendar.getInstance(); cal.set(Calendar.DAY_OF_YEAR, 1); cal.set(Calendar.HOUR_OF_DAY, 0)
        val start = cal.timeInMillis; cal.add(Calendar.YEAR, 1)
        val s = DbHelper(this).monthSummary(start, cal.timeInMillis, ledgerName)
        AlertDialog.Builder(this).setTitle("${Calendar.getInstance().get(Calendar.YEAR)} 年度总结")
            .setMessage("全年支出：¥%.2f\n全年收入：¥%.2f\n全年结余：¥%.2f".format(s.totalExpense / 100.0, s.totalIncome / 100.0, (s.totalIncome - s.totalExpense) / 100.0))
            .setPositiveButton("知道了", null).show()
    }

    private fun showSavingGoalDialog(balance: Long) {
        AlertDialog.Builder(this).setTitle("攒点儿").setMessage("当前本月结余：¥%.2f\n可以转出存起来，养成攒钱习惯。".format(balance / 100.0))
            .setPositiveButton("知道了", null).show()
    }

    private fun pickAlipayFile() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }, REQ_ALIPAY)
    }

    private fun exportCsv() {
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "text/csv"; putExtra(Intent.EXTRA_TITLE, "autoledger_export.csv") }, REQ_EXPORT)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == REQ_ALIPAY) {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null || bytes.isEmpty()) { Toast.makeText(this, "读取失败", Toast.LENGTH_SHORT).show(); return }
                val result = AlipayBillParser.parseBytes(bytes)
                val db = DbHelper(this); var inserted = 0; var duplicate = 0
                for (ev in result.events) {
                    val ok = db.insert(ev.amountCents, ev.direction, ev.merchant, ev.note, ev.source, ev.category, ledger = ledgerName, createdAt = ev.createdAt, dedupKey = ev.dedupKey)
                    if (ok) inserted++ else duplicate++
                }
                AlertDialog.Builder(this).setTitle("导入完成").setMessage("新增：$inserted 条\n重复跳过：$duplicate 条\n解析跳过：${result.skipped} 条\n${result.message}")
                    .setPositiveButton("知道了") { _, _ -> showTab(0) }.show()
            } catch (e: Exception) { Toast.makeText(this, "导入失败：${e.message}", Toast.LENGTH_LONG).show() }
        }
        if (requestCode == REQ_EXPORT) {
            try {
                val sb = StringBuilder("时间,类型,分类,金额,商户,备注,来源,账本\n")
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
                for (r in DbHelper(this).listAll()) {
                    val type = if (r.direction == "income") "收入" else "支出"
                    val cols = listOf(fmt.format(Date(r.createdAt)), type, r.category, "%.2f".format(r.amountCents / 100.0), r.merchant, r.note, r.source, r.ledger).map { "\"${it.replace("\"", "\"\"")}\"" }
                    sb.append(cols.joinToString(",")).append("\n")
                }
                contentResolver.openOutputStream(uri)?.use { out -> out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())); out.write(sb.toString().toByteArray(Charsets.UTF_8)) }
                Toast.makeText(this, "导出成功", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { Toast.makeText(this, "导出失败：${e.message}", Toast.LENGTH_LONG).show() }
        }
    }
}
