package com.example.autoledger

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToLong

class MainActivity : Activity() {

    private lateinit var rootFrame: FrameLayout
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
    private var currentTheme: GlassTheme = GlassTheme.LIQUID
    private val prefs by lazy { getSharedPreferences("ledger_prefs", Context.MODE_PRIVATE) }

    private val REQ_IMPORT = 1001
    private val REQ_EXPORT = 1002
    private val REQ_VOICE = 2001
    private val REQ_GALLERY = 2002
    private val REQ_CAMERA = 2003
    private val navTitles = listOf("记录", "统计", "资产", "我的")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        budgetCents = prefs.getLong("budget_cents", 300000L)
        ledgerName = prefs.getString("ledger_name", "日常账本") ?: "日常账本"
        currentTheme = GlassTheme.from(prefs.getString("theme", GlassTheme.LIQUID.key))
        buildRoot()
    }

    private fun buildRoot() {
        rootFrame = FrameLayout(this)
        rootFrame.addView(BackdropView(this, currentTheme), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contentContainer = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        root.addView(contentContainer)
        navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(ColorUtils.blend(currentTheme.cardColor, Color.WHITE, 0.35f))
            setPadding(0, Ui.dp(this@MainActivity, 8), 0, Ui.dp(this@MainActivity, 12))
            elevation = Ui.dp(this@MainActivity, 10).toFloat()
        }
        root.addView(navBar)
        rootFrame.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(rootFrame)
        buildNavBar()
        showTab(currentTab)
    }

    override fun onResume() { super.onResume(); showTab(currentTab) }

    private fun buildNavBar() {
        navBar.removeAllViews()
        for (i in navTitles.indices) {
            val active = currentTab == i
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { v -> Ui.haptic(v); currentTab = i; showTab(i) }
            }
            item.addView(NavIconView(this, i, active, currentTheme.textSub, currentTheme.accent).apply {
                layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 22), Ui.dp(this@MainActivity, 22))
            })
            item.addView(Ui.text(this, navTitles[i], 11f, if (active) currentTheme.accent else currentTheme.textSub, active).apply {
                setPadding(0, Ui.dp(this@MainActivity, 4), 0, 0)
            })
            navBar.addView(item)
        }
    }

    private fun showTab(tab: Int) {
        currentTab = tab
        buildNavBar()
        contentContainer.removeAllViews()
        when (tab) {
            0 -> contentContainer.addView(buildRecordPage())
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

    private fun statsRange(): Pair<Long, Long> = when (statsMode) {
        "周" -> {
            val c = currentCalendar.clone() as Calendar
            c.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
            val start = c.timeInMillis; c.add(Calendar.DAY_OF_YEAR, 7); Pair(start, c.timeInMillis)
        }
        "年" -> {
            val c = currentCalendar.clone() as Calendar
            c.set(Calendar.DAY_OF_YEAR, 1); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
            val start = c.timeInMillis; c.add(Calendar.YEAR, 1); Pair(start, c.timeInMillis)
        }
        else -> monthRange(currentCalendar)
    }

    private fun glassCard(topDp: Int = 12, padDp: Int = 16): LinearLayout =
        Ui.card(this, currentTheme, padDp, 24).apply { layoutParams = Ui.lpMatch(this@MainActivity, topDp) }

    private fun buildRecordPage(): View {
        val wrapper = FrameLayout(this)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 110))
        }
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(Ui.text(this, "记录", 22f, currentTheme.textMain, true))
        topRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        topRow.addView(Ui.pill(this, "统计报表 ›", currentTheme.cardColor, currentTheme.textMain) { currentTab = 1; showTab(1) })
        page.addView(topRow)

        val (startMs, endMs) = monthRange(currentCalendar)
        val db = DbHelper(this)
        val summary = db.monthSummary(startMs, endMs, ledgerName)
        val balance = summary.totalIncome - summary.totalExpense
        val remain = budgetCents - summary.totalExpense
        val percent = if (budgetCents <= 0) 0 else (remain * 100 / budgetCents).toInt().coerceIn(0, 100)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = if (currentTheme == GlassTheme.CREAM) Ui.grad(this@MainActivity, intArrayOf(0xFFFFF7E2.toInt(), 0xFFFFF2D6.toInt()), 26)
            else Ui.glassBg(this@MainActivity, currentTheme, 26)
            setPadding(Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 14))
            layoutParams = Ui.lpMatch(this@MainActivity, 14)
            elevation = Ui.dp(this@MainActivity, 4).toFloat()
        }
        val hTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hTop.addView(Ui.text(this, "${currentCalendar.get(Calendar.YEAR)}年${currentCalendar.get(Calendar.MONTH) + 1}月 ▾", 15f, currentTheme.textMain, true))
        hTop.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        hTop.addView(Ui.text(this, "$ledgerName ▾", 13f, currentTheme.textSub).apply { setOnClickListener { showLedgerDialog() } })
        hero.addView(hTop)

        val hBody = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, Ui.dp(this@MainActivity, 12), 0, Ui.dp(this@MainActivity, 8)) }
        val leftBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        leftBox.addView(Ui.text(this, "本月支出", 12f, currentTheme.textSub))
        leftBox.addView(Ui.text(this, "¥%.2f".format(summary.totalExpense / 100.0), 30f, currentTheme.textMain, true).apply { setPadding(0, Ui.dp(this@MainActivity, 4), 0, Ui.dp(this@MainActivity, 6)) })
        leftBox.addView(Ui.text(this, "收入 ¥%.2f   结余 ¥%.2f".format(summary.totalIncome / 100.0, balance / 100.0), 13f, currentTheme.textSub))
        hBody.addView(leftBox)
        val ringColor = if (remain < 0) 0xFFE5484D.toInt() else currentTheme.accent
        hBody.addView(RingProgressView(this, percent, ringColor, (if (remain < 0) "-¥%.2f" else "¥%.2f").format(abs(remain) / 100.0), if (remain < 0) "已超支" else "预算可用").apply {
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 92), Ui.dp(this@MainActivity, 92))
        })
        hero.addView(hBody)
        page.addView(hero)

        val statusCard = glassCard(12, 14)
        val stRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        stRow.addView(Ui.text(this, "⚡ 自动记账与快捷入口", 14f, currentTheme.textMain, true).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        stRow.addView(Ui.pill(this, "去设置权限", currentTheme.accent, Color.WHITE) { openPermissionSettings() })
        statusCard.addView(stRow)
        statusCard.addView(Ui.text(this, "支付宝读屏弹窗 / 微信通知弹窗 / 语音、拍照、AI 记账 / 多 App 账单导入", 12f, currentTheme.textSub).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0) })
        page.addView(statusCard)

        val records = db.listByRange(startMs, endMs, ledgerName)
        if (records.isEmpty()) {
            val emptyCard = glassCard(14, 20)
            emptyCard.addView(Ui.text(this, "这个月还没有记录", 16f, currentTheme.textMain, true))
            emptyCard.addView(Ui.text(this, "点下方“点击这里记一笔”，可选择手动、语音、拍照 OCR、AI 智能记账或导入其他 App 账单。", 13f, currentTheme.textSub).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
            page.addView(emptyCard)
        } else {
            val grouped = LinkedHashMap<String, MutableList<RecordItem>>()
            val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
            for (r in records) grouped.getOrPut(dayFmt.format(Date(r.createdAt))) { mutableListOf() }.add(r)
            val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
            for ((dayKey, items) in grouped) {
                val dayDate = dayFmt.parse(dayKey) ?: Date()
                val dayExp = items.filter { it.direction != "income" }.sumOf { it.amountCents }
                val dayInc = items.filter { it.direction == "income" }.sumOf { it.amountCents }
                val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 6)) }
                header.addView(Ui.text(this, SimpleDateFormat("MM月dd日 (EEE)", Locale.CHINA).format(dayDate), 16f, currentTheme.textMain, true))
                header.addView(Ui.text(this, "支 ¥%.2f | 收 ¥%.2f".format(dayExp / 100.0, dayInc / 100.0), 12f, currentTheme.textSub))
                page.addView(header)

                val card = glassCard(0, 14)
                for ((idx, item) in items.withIndex()) {
                    if (idx > 0) card.addView(Ui.hline(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 1)).apply { topMargin = Ui.dp(this@MainActivity, 8); bottomMargin = Ui.dp(this@MainActivity, 8) } })
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 6))
                        setOnClickListener { confirmDelete(item) }
                    }
                    row.addView(Ui.text(this, timeFmt.format(Date(item.createdAt)), 12f, currentTheme.textSub).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 42), LinearLayout.LayoutParams.WRAP_CONTENT) })
                    val mid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                    val icon = PaymentParser.categoryIcons[item.category] ?: "📦"
                    mid.addView(Ui.text(this, "$icon ${item.category} ›", 14f, currentTheme.textMain, true))
                    val noteStr = item.note.takeIf { it.isNotBlank() } ?: item.merchant
                    if (noteStr.isNotBlank() && noteStr != item.category) mid.addView(Ui.text(this, noteStr.take(26), 13f, currentTheme.textMain).apply { setPadding(0, Ui.dp(this@MainActivity, 4), 0, 0) })
                    mid.addView(Ui.text(this, item.source.ifBlank { "手动" }, 11f, currentTheme.textSub).apply { setPadding(0, Ui.dp(this@MainActivity, 4), 0, 0) })
                    row.addView(mid)
                    val sign = if (item.direction == "income") "+" else "-"
                    row.addView(Ui.text(this, "$sign¥%.2f".format(item.amountCents / 100.0), 16f, if (item.direction == "income") 0xFF2E9E5B.toInt() else currentTheme.textMain, true))
                    card.addView(row)
                }
                page.addView(card)
            }
        }
        scroll.addView(page)
        wrapper.addView(scroll, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = Ui.grad(this@MainActivity, intArrayOf(0xFF3A3D45.toInt(), 0xFF2B2D33.toInt()), 99)
            setPadding(Ui.dp(this@MainActivity, 10), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 10), Ui.dp(this@MainActivity, 8))
            elevation = Ui.dp(this@MainActivity, 10).toFloat()
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 54)).apply {
                gravity = Gravity.BOTTOM; leftMargin = Ui.dp(this@MainActivity, 14); rightMargin = Ui.dp(this@MainActivity, 14); bottomMargin = Ui.dp(this@MainActivity, 14)
            }
        }
        bottomBar.addView(Ui.text(this, "＋", 20f, Color.WHITE, true).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 34), Ui.dp(this@MainActivity, 34)) })
        bottomBar.addView(Ui.text(this, "点击这里记一笔", 15f, Color.WHITE, true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { v -> Ui.haptic(v); showEntrySheet() }
        })
        bottomBar.addView(Ui.text(this, "🎤", 18f, Color.WHITE).apply { setPadding(Ui.dp(this@MainActivity, 10), 0, Ui.dp(this@MainActivity, 10), 0); setOnClickListener { v -> Ui.haptic(v); startVoiceEntry() } })
        bottomBar.addView(Ui.text(this, "📷", 18f, Color.WHITE).apply { setPadding(Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 6), 0); setOnClickListener { v -> Ui.haptic(v); openPhotoEntry() } })
        bottomBar.addView(Ui.text(this, "✨AI", 14f, Color.WHITE, true).apply { setPadding(Ui.dp(this@MainActivity, 10), 0, Ui.dp(this@MainActivity, 10), 0); setOnClickListener { v -> Ui.haptic(v); showAiEntryDialog() } })
        wrapper.addView(bottomBar)
        return wrapper
    }

    private fun showEntrySheet() {
        val items = arrayOf("✍️ 手动记一笔", "🎤 语音记账（提取关键词）", "📷 拍照/照片记账（OCR）", "✨ AI 智能记账（一句话多笔）", "📥 导入其他记账 App 账单")
        AlertDialog.Builder(this).setTitle("选择记账方式").setItems(items) { _, which ->
            when (which) {
                0 -> showDraftDialog(SmartBookkeeping.Draft(0, "expense", "三餐", "", "", "手动"))
                1 -> startVoiceEntry()
                2 -> openPhotoEntry()
                3 -> showAiEntryDialog()
                4 -> showImportSheet()
            }
        }.show()
    }

    private fun startVoiceEntry() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "例如：中午吃牛肉面花了18块5")
            }
            startActivityForResult(intent, REQ_VOICE)
        } catch (e: Exception) {
            Toast.makeText(this, "没有语音识别服务，改用文字输入", Toast.LENGTH_SHORT).show()
            showAiEntryDialog()
        }
    }

    private fun openPhotoEntry() {
        AlertDialog.Builder(this).setTitle("拍照/照片记账").setItems(arrayOf("📷 直接拍照识别", "🖼️ 从相册选图识别")) { _, which ->
            if (which == 0) {
                try { startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE), REQ_CAMERA) }
                catch (e: Exception) { Toast.makeText(this, "无法打开相机", Toast.LENGTH_SHORT).show() }
            } else {
                startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE) }, REQ_GALLERY)
            }
        }.show()
    }

    private fun showAiEntryDialog() {
        val input = EditText(this).apply { hint = "例如：昨晚打车35.6，便利店买水3块，牛肉面18.5"; minLines = 3 }
        AlertDialog.Builder(this).setTitle("✨ AI 智能记账").setView(input)
            .setPositiveButton("智能识别") { _, _ ->
                val drafts = SmartBookkeeping.parseNatural(input.text.toString().trim(), "AI记账")
                if (drafts.isEmpty()) Toast.makeText(this, "没有识别到金额", Toast.LENGTH_SHORT).show()
                else if (drafts.size == 1) showDraftDialog(drafts.first())
                else confirmBatchDrafts(drafts)
            }.setNegativeButton("取消", null).show()
    }

    private fun confirmBatchDrafts(drafts: List<SmartBookkeeping.Draft>) {
        val msg = drafts.joinToString("\n") { d ->
            val s = if (d.direction == "income") "+" else "-"
            "$s¥%.2f [${d.category}] ${d.merchant}".format(d.amountCents / 100.0)
        }
        AlertDialog.Builder(this).setTitle("识别到 ${drafts.size} 笔").setMessage(msg)
            .setPositiveButton("全部保存") { _, _ ->
                val db = DbHelper(this); var ok = 0
                for (d in drafts) if (db.insert(d.amountCents, d.direction, d.merchant, d.note, d.source, d.category, ledger = ledgerName, dedupKey = d.dedupKey)) ok++
                Toast.makeText(this, "已保存 $ok 笔", Toast.LENGTH_SHORT).show(); showTab(0)
            }.setNegativeButton("取消", null).show()
    }

    private fun showDraftDialog(draft: SmartBookkeeping.Draft) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(this@MainActivity, 20), 8, Ui.dp(this@MainActivity, 20), 0) }
        var direction = draft.direction
        val dirBtn = Ui.pill(this, if (direction == "income") "当前：收入" else "当前：支出", currentTheme.pillBg, currentTheme.textMain) {}
        dirBtn.setOnClickListener { direction = if (direction == "expense") "income" else "expense"; dirBtn.text = if (direction == "income") "当前：收入" else "当前：支出" }
        box.addView(dirBtn)
        val amtInput = EditText(this).apply { hint = "金额"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; if (draft.amountCents > 0) setText("%.2f".format(draft.amountCents / 100.0)) }
        val merInput = EditText(this).apply { hint = "商户/关键词"; setText(draft.merchant) }
        val noteInput = EditText(this).apply { hint = "备注"; setText(draft.note) }
        box.addView(amtInput); box.addView(merInput); box.addView(noteInput)
        val cats = if (direction == "income") PaymentParser.incomeCategories else PaymentParser.allCategories
        val spinner = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, cats).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) } }
        val idx = cats.indexOf(draft.category); if (idx >= 0) spinner.setSelection(idx)
        box.addView(spinner)
        AlertDialog.Builder(this).setTitle("确认记账（${draft.source}）").setView(box)
            .setPositiveButton("保存") { _, _ ->
                val amount = amtInput.text.toString().toDoubleOrNull() ?: return@setPositiveButton
                if (amount <= 0) return@setPositiveButton
                val cents = (amount * 100).roundToLong()
                var cat = cats.getOrElse(spinner.selectedItemPosition) { "其他" }
                if (direction == "income" && !PaymentParser.incomeCategories.contains(cat)) cat = "收入"
                DbHelper(this).insert(cents, direction, merInput.text.toString().trim().ifEmpty { cat }, noteInput.text.toString().trim(), draft.source, cat, ledger = ledgerName, dedupKey = draft.dedupKey)
                showTab(0)
            }.setNegativeButton("取消", null).show()
    }

    private fun segment(tabs: List<String>, current: String, onSelect: (String) -> Unit): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; background = Ui.rounded(this@MainActivity, currentTheme.pillBg, 99); setPadding(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 4)) }
        for (t in tabs) {
            val active = t == current
            box.addView(Ui.text(this, t, 13f, if (active) currentTheme.accent else currentTheme.textSub, active).apply {
                gravity = Gravity.CENTER; setPadding(0, Ui.dp(this@MainActivity, 7), 0, Ui.dp(this@MainActivity, 7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                if (active) { background = Ui.rounded(this@MainActivity, Color.WHITE, 99); elevation = Ui.dp(this@MainActivity, 1).toFloat() }
                setOnClickListener { v -> Ui.haptic(v); onSelect(t) }
            })
        }
        return box
    }

    private fun buildStatsPage(): View {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 32)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(Ui.text(this, "统计", 22f, currentTheme.textMain, true).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        top.addView(Ui.text(this, "$ledgerName ▾", 14f, currentTheme.textSub, true).apply { setOnClickListener { showLedgerDialog() } })
        root.addView(top)
        root.addView(segment(listOf("周", "月", "年"), statsMode) { statsMode = it; showTab(1) }.apply { layoutParams = Ui.lpMatch(this@MainActivity, 14) })

        val (startMs, endMs) = statsRange()
        val db = DbHelper(this)
        val summary = db.monthSummary(startMs, endMs, ledgerName)
        val sumCard = glassCard(14)
        val cols = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addCol(lbl: String, v: String, c: Int) {
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            col.addView(Ui.text(this, v, 18f, currentTheme.textMain, true))
            col.addView(Ui.text(this, "● $lbl", 12f, c).apply { setPadding(0, Ui.dp(this@MainActivity, 4), 0, 0) })
            cols.addView(col)
        }
        addCol("支出", "%.2f".format(summary.totalExpense / 100.0), currentTheme.accent)
        addCol("收入", "%.2f".format(summary.totalIncome / 100.0), 0xFFF0A84B.toInt())
        addCol("结余", "%.2f".format((summary.totalIncome - summary.totalExpense) / 100.0), 0xFF2E9E5B.toInt())
        sumCard.addView(cols); root.addView(sumCard)

        val trendCard = glassCard(14)
        val th = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        th.addView(Ui.text(this, "每日趋势", 16f, currentTheme.textMain, true).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        th.addView(segment(listOf("支出", "收入"), trendMode) { trendMode = it; showTab(1) }.apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 120), LinearLayout.LayoutParams.WRAP_CONTENT) })
        trendCard.addView(th)
        val daily = db.dailyStats(startMs, endMs, if (trendMode == "收入") "income" else "expense", ledgerName)
        trendCard.addView(TrendChartView(this, daily, currentCalendar.getActualMaximum(Calendar.DAY_OF_MONTH), currentTheme.accent).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 180)).apply { topMargin = Ui.dp(this@MainActivity, 10) }
        })
        root.addView(trendCard)

        val catCard = glassCard(14)
        val ch = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ch.addView(Ui.text(this, "分类构成", 16f, currentTheme.textMain, true).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        ch.addView(segment(listOf("支出", "收入"), categoryMode) { categoryMode = it; showTab(1) }.apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 120), LinearLayout.LayoutParams.WRAP_CONTENT) })
        catCard.addView(ch)
        val catStats = db.categoryStats(startMs, endMs, if (categoryMode == "收入") "income" else "expense", ledgerName)
        catCard.addView(DonutChartView(this, catStats).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 160)).apply { topMargin = Ui.dp(this@MainActivity, 8) } })
        val totalCat = catStats.sumOf { it.amountCents }.coerceAtLeast(1L)
        for (s in catStats) {
            val ratio = (s.amountCents * 100 / totalCat).toInt()
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) }
            r.addView(Ui.text(this, "${PaymentParser.categoryIcons[s.category] ?: "📦"} ${s.category}", 13f, currentTheme.textMain).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            r.addView(Ui.text(this, "¥%.2f  $ratio%%".format(s.amountCents / 100.0), 13f, currentTheme.textSub, true))
            catCard.addView(r)
            catCard.addView(RoundedProgressView(this, ratio, currentTheme.accent).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 6)).apply { topMargin = Ui.dp(this@MainActivity, 4) } })
        }
        root.addView(catCard)
        scroll.addView(root); return scroll
    }

    private fun buildAssetsPage(): View {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 32)) }
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((idx, title) in listOf("资金资产", "物品与订阅").withIndex()) {
            val active = assetSubTab == idx
            tabRow.addView(Ui.text(this, title, 18f, if (active) currentTheme.accent else currentTheme.textSub, active).apply {
                setPadding(0, Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 8))
                setOnClickListener { v -> Ui.haptic(v); assetSubTab = idx; showTab(2) }
            })
        }
        root.addView(tabRow)
        val db = DbHelper(this)
        if (assetSubTab == 0) {
            val accounts = db.listAccounts()
            val totalAssets = accounts.sumOf { if (it.balanceCents > 0) it.balanceCents else 0L }
            val totalDebt = accounts.sumOf { if (it.balanceCents < 0) -it.balanceCents else 0L }
            val netCard = glassCard(10)
            netCard.addView(Ui.text(this, "净资产（元）", 13f, currentTheme.textSub))
            netCard.addView(Ui.text(this, "¥%.2f".format((totalAssets - totalDebt) / 100.0), 32f, currentTheme.textMain, true).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 12)) })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(Ui.text(this, "资产\n%.2f".format(totalAssets / 100.0), 14f, 0xFFD99A26.toInt(), true).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            row.addView(Ui.text(this, "负债\n%.2f".format(totalDebt / 100.0), 14f, currentTheme.accent, true).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            netCard.addView(row); root.addView(netCard)
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, Ui.dp(this@MainActivity, 18), 0, Ui.dp(this@MainActivity, 8)) }
            head.addView(Ui.text(this, "我的账户  ${accounts.size}个", 16f, currentTheme.textMain, true).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            head.addView(Ui.pill(this, "+ 添加账户", currentTheme.accent, Color.WHITE) { showAddAccountDialog() })
            root.addView(head)
            val accCard = glassCard(0)
            for ((idx, acc) in accounts.withIndex()) {
                if (idx > 0) accCard.addView(Ui.hline(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 1)).apply { topMargin = Ui.dp(this@MainActivity, 10); bottomMargin = Ui.dp(this@MainActivity, 10) } })
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 6)); setOnClickListener { showEditBalanceDialog(acc) } }
                r.addView(Ui.text(this, acc.name.take(1), 14f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = Ui.rounded(this@MainActivity, currentTheme.accent, 99); layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 38), Ui.dp(this@MainActivity, 38)) })
                val mid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(this@MainActivity, 12), 0, 6, 0); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                mid.addView(Ui.text(this, acc.name + if (acc.isDefault) " · 默认" else "", 15f, currentTheme.textMain, true))
                mid.addView(Ui.text(this, acc.subtitle, 12f, currentTheme.textSub))
                r.addView(mid); r.addView(Ui.text(this, "¥%.2f >".format(acc.balanceCents / 100.0), 15f, currentTheme.textMain, true))
                accCard.addView(r)
            }
            root.addView(accCard)
        } else {
            val subs = db.listSubscriptions()
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, Ui.dp(this@MainActivity, 14), 0, Ui.dp(this@MainActivity, 8)) }
            head.addView(Ui.text(this, "我的订阅  ${subs.size}项", 16f, currentTheme.textMain, true).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            head.addView(Ui.pill(this, "+ 添加订阅", currentTheme.accent, Color.WHITE) { showAddSubDialog() })
            root.addView(head)
            val subCard = glassCard(0)
            if (subs.isEmpty()) subCard.addView(Ui.text(this, "暂无订阅记录", 13f, currentTheme.textSub))
            for (s in subs) {
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, Ui.dp(this@MainActivity, 8), 0, Ui.dp(this@MainActivity, 8)) }
                val mid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                mid.addView(Ui.text(this, s.name, 15f, currentTheme.textMain, true))
                mid.addView(Ui.text(this, "每${s.cycleDays}天续费", 12f, currentTheme.textSub))
                r.addView(mid); r.addView(Ui.text(this, "¥%.2f ".format(s.amountCents / 100.0), 15f, currentTheme.textMain, true))
                r.addView(Ui.pill(this, "删", currentTheme.pillBg, currentTheme.textSub) { db.deleteSubscription(s.id); showTab(2) })
                subCard.addView(r)
            }
            root.addView(subCard)
        }
        scroll.addView(root); return scroll
    }

    private fun buildMinePage(): View {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 36)) }
        val db = DbHelper(this); val count = db.totalCount()
        val nickName = prefs.getString("nickname", "记账用户") ?: "记账用户"
        val avatar = prefs.getString("avatar", "🐱") ?: "🐱"

        val profileCard = glassCard(0, 16)
        val pRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setOnClickListener { v -> Ui.haptic(v); showEditProfileDialog() } }
        pRow.addView(Ui.text(this, avatar, 24f).apply { gravity = Gravity.CENTER; background = Ui.rounded(this@MainActivity, currentTheme.pillBg, 99); layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 52), Ui.dp(this@MainActivity, 52)) })
        val pMid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(this@MainActivity, 14), 0, 0, 0); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        pMid.addView(Ui.text(this, nickName, 18f, currentTheme.textMain, true))
        pMid.addView(Ui.text(this, "已记录 $count 笔 · 点此修改资料", 12f, currentTheme.textSub).apply { setPadding(0, 3, 0, 0) })
        pRow.addView(pMid); pRow.addView(Ui.text(this, "›", 20f, currentTheme.textSub))
        profileCard.addView(pRow); root.addView(profileCard)

        val themeCard = glassCard(12, 16)
        themeCard.addView(Ui.text(this, "界面玻璃质感", 15f, currentTheme.textMain, true))
        val themeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0) }
        for (t in GlassTheme.values()) {
            val active = t == currentTheme
            themeRow.addView(Ui.pill(this, t.title, if (active) currentTheme.accent else currentTheme.pillBg, if (active) Color.WHITE else currentTheme.textMain) {
                prefs.edit().putString("theme", t.key).apply(); currentTheme = t; buildRoot(); showTab(3)
            }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f); textSize = 11.5f })
        }
        themeCard.addView(themeRow); root.addView(themeCard)

        val calCard = glassCard(12, 16)
        calCard.addView(Ui.text(this, "收支日历（共 $count 笔）", 15f, currentTheme.textMain, true))
        calCard.addView(HeatmapView(this, db.listAll()).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 130)).apply { topMargin = Ui.dp(this@MainActivity, 10) } })
        root.addView(calCard)

        val funcCard = glassCard(12, 16)
        funcCard.addView(Ui.text(this, "常用功能", 15f, currentTheme.textMain, true).apply { setPadding(0, 0, 0, Ui.dp(this@MainActivity, 10)) })
        val funcs = listOf(
            "图表统计" to { currentTab = 1; showTab(1) },
            "我的资产" to { currentTab = 2; showTab(2) },
            "导入导出" to { showImportSheet() },
            "自动记账" to { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            "定时订阅" to { assetSubTab = 1; currentTab = 2; showTab(2) },
            "我的账单" to { startActivity(Intent(this@MainActivity, RecordListActivity::class.java)) },
            "分类管理" to { AlertDialog.Builder(this).setTitle("内置分类").setMessage(PaymentParser.allCategories.joinToString("、")).setPositiveButton("知道了", null).show() },
            "账本管理" to { showLedgerDialog() },
            "预算管理" to { showBudgetDialog() }
        )
        for (rowIdx in 0 until 3) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in 0 until 3) {
                val idx = rowIdx * 3 + col
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setPadding(0, Ui.dp(this@MainActivity, 10), 0, Ui.dp(this@MainActivity, 10))
                    setOnClickListener { v -> Ui.haptic(v); funcs[idx].second() }
                }
                cell.addView(FeatureIconView(this, idx, currentTheme.accent).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 44), Ui.dp(this@MainActivity, 44)) })
                cell.addView(Ui.text(this, funcs[idx].first, 12.5f, currentTheme.textMain).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0) })
                r.addView(cell)
            }
            funcCard.addView(r)
        }
        root.addView(funcCard)

        val moreCard = glassCard(12, 16)
        moreCard.addView(Ui.text(this, "更多功能", 15f, currentTheme.textMain, true).apply { setPadding(0, 0, 0, Ui.dp(this@MainActivity, 10)) })
        val moreRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val mores = listOf<Pair<String, () -> Unit>>(
            "我的物品" to { showTextSaveDialog("我的物品") },
            "心愿单" to { showTextSaveDialog("心愿单") },
            "分享给朋友" to { shareApp() }
        )
        for ((title, action) in mores) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setPadding(0, Ui.dp(this@MainActivity, 8), 0, Ui.dp(this@MainActivity, 8))
                setOnClickListener { v -> Ui.haptic(v); action() }
            }
            cell.addView(FeatureIconView(this, 6, currentTheme.accent).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 44), Ui.dp(this@MainActivity, 44)) })
            cell.addView(Ui.text(this, title, 12.5f, currentTheme.textMain).apply { setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0) })
            moreRow.addView(cell)
        }
        moreCard.addView(moreRow)
        moreCard.addView(Ui.pill(this, "权限设置与清空数据", currentTheme.pillBg, currentTheme.textSub) { openPermissionSettings() }.apply { layoutParams = Ui.lpMatch(this@MainActivity, 10) })
        root.addView(moreCard)

        scroll.addView(root); return scroll
    }

    private fun showEditProfileDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 16, 40, 0) }
        val nickInput = EditText(this).apply { hint = "昵称"; setText(prefs.getString("nickname", "记账用户")) }
        val avatarInput = EditText(this).apply { hint = "头像表情 🐱🐶🦊🐼"; setText(prefs.getString("avatar", "🐱")) }
        box.addView(nickInput); box.addView(avatarInput)
        AlertDialog.Builder(this).setTitle("个人资料").setView(box).setPositiveButton("保存") { _, _ ->
            prefs.edit().putString("nickname", nickInput.text.toString().ifBlank { "记账用户" }).putString("avatar", avatarInput.text.toString().ifBlank { "🐱" }).apply()
            showTab(3)
        }.setNegativeButton("取消", null).show()
    }

    private fun shareApp() {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "推荐免费无广告的「点点账本」自动记账 App")
        }, "分享给朋友"))
    }

    private fun showLedgerDialog() {
        val list = arrayOf("日常账本", "旅行账本", "宠物账本", "工作账本")
        AlertDialog.Builder(this).setTitle("选择账本").setItems(list) { _, w ->
            ledgerName = list[w]; prefs.edit().putString("ledger_name", ledgerName).apply(); showTab(currentTab)
        }.show()
    }

    private fun showBudgetDialog() {
        val input = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText("%.2f".format(budgetCents / 100.0)) }
        AlertDialog.Builder(this).setTitle("本月预算（元）").setView(input).setPositiveButton("保存") { _, _ ->
            val v = input.text.toString().toDoubleOrNull()
            if (v != null && v >= 0) { budgetCents = (v * 100).roundToLong(); prefs.edit().putLong("budget_cents", budgetCents).apply(); showTab(currentTab) }
        }.setNegativeButton("取消", null).show()
    }

    private fun showTextSaveDialog(title: String) {
        val input = EditText(this).apply { hint = "记下内容" }
        AlertDialog.Builder(this).setTitle(title).setView(input).setPositiveButton("保存") { _, _ ->
            val s = input.text.toString().trim()
            if (s.isNotEmpty()) {
                val old = prefs.getString("extra_$title", "") ?: ""
                prefs.edit().putString("extra_$title", old + "· " + s + "\n").apply()
                Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show()
            }
        }.setNegativeButton("取消", null).show()
    }

    private fun showImportSheet() {
        val items = arrayOf("📥 导入账单 (支付宝/微信/其他App CSV/ZIP/JSON)", "📤 导出全部账单 CSV")
        AlertDialog.Builder(this).setTitle("导入 / 导出").setItems(items) { _, which ->
            when (which) {
                0 -> startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }, REQ_IMPORT)
                1 -> startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "text/csv"; putExtra(Intent.EXTRA_TITLE, "diandian_export.csv") }, REQ_EXPORT)
            }
        }.show()
    }

    private fun openPermissionSettings() {
        val items = arrayOf("开启无障碍（支付宝自动弹窗）", "开启通知使用权（微信弹窗）", "开启悬浮窗权限", "清空所有账单")
        AlertDialog.Builder(this).setTitle("权限与设置").setItems(items) { _, which ->
            when (which) {
                0 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                1 -> startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                2 -> startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                3 -> AlertDialog.Builder(this).setTitle("清空账单").setMessage("不可恢复，确定？").setPositiveButton("清空") { _, _ -> DbHelper(this).clearAll(); showTab(0) }.setNegativeButton("取消", null).show()
            }
        }.show()
    }

    private fun confirmDelete(item: RecordItem) {
        AlertDialog.Builder(this).setTitle("删除这笔？").setMessage("${item.category} ¥%.2f".format(item.amountCents / 100.0))
            .setPositiveButton("删除") { _, _ -> DbHelper(this).delete(item.id); showTab(currentTab) }
            .setNegativeButton("取消", null).show()
    }

    private fun showAddAccountDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 16, 40, 0) }
        val nameInput = EditText(this).apply { hint = "账户名" }
        val subInput = EditText(this).apply { hint = "说明" }
        val balInput = EditText(this).apply { hint = "余额"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL }
        box.addView(nameInput); box.addView(subInput); box.addView(balInput)
        AlertDialog.Builder(this).setTitle("添加账户").setView(box).setPositiveButton("保存") { _, _ ->
            val bal = (balInput.text.toString().toDoubleOrNull() ?: 0.0).let { (it * 100).roundToLong() }
            DbHelper(this).addAccount(nameInput.text.toString().ifBlank { "新账户" }, subInput.text.toString().ifBlank { "账户余额" }, bal)
            showTab(2)
        }.setNegativeButton("取消", null).show()
    }

    private fun showEditBalanceDialog(acc: AccountItem) {
        val input = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText("%.2f".format(acc.balanceCents / 100.0)) }
        AlertDialog.Builder(this).setTitle("修改 ${acc.name} 余额").setView(input).setPositiveButton("保存") { _, _ ->
            val d = input.text.toString().toDoubleOrNull() ?: return@setPositiveButton
            DbHelper(this).updateAccountBalance(acc.id, (d * 100).roundToLong()); showTab(2)
        }.setNegativeButton("取消", null).show()
    }

    private fun showAddSubDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 16, 40, 0) }
        val nameInput = EditText(this).apply { hint = "订阅名" }
        val amtInput = EditText(this).apply { hint = "金额"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL }
        val cycleInput = EditText(this).apply { hint = "周期天数"; inputType = InputType.TYPE_CLASS_NUMBER; setText("30") }
        box.addView(nameInput); box.addView(amtInput); box.addView(cycleInput)
        AlertDialog.Builder(this).setTitle("添加订阅").setView(box).setPositiveButton("保存") { _, _ ->
            val amt = (amtInput.text.toString().toDoubleOrNull() ?: 0.0).let { (it * 100).roundToLong() }
            val days = cycleInput.text.toString().toIntOrNull() ?: 30
            DbHelper(this).addSubscription(nameInput.text.toString().ifBlank { "订阅" }, amt, days, System.currentTimeMillis() + days * 86400000L, "自动续费")
            showTab(2)
        }.setNegativeButton("取消", null).show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            REQ_VOICE -> {
                val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
                val drafts = SmartBookkeeping.parseNatural(text, "语音记账")
                if (drafts.isEmpty()) Toast.makeText(this, "没识别出金额：$text", Toast.LENGTH_LONG).show()
                else if (drafts.size == 1) showDraftDialog(drafts.first())
                else confirmBatchDrafts(drafts)
            }
            REQ_GALLERY -> {
                val uri = data?.data ?: return
                Toast.makeText(this, "正在识别图片…", Toast.LENGTH_SHORT).show()
                SmartBookkeeping.recognizePhoto(this, uri) { text ->
                    val drafts = SmartBookkeeping.parseNatural(text, "照片记账")
                    if (drafts.isNotEmpty()) showDraftDialog(drafts.first())
                    else Toast.makeText(this, "未识别到金额", Toast.LENGTH_SHORT).show()
                }
            }
            REQ_CAMERA -> {
                val bmp = data?.extras?.get("data") as? Bitmap ?: return
                Toast.makeText(this, "正在识别小票…", Toast.LENGTH_SHORT).show()
                SmartBookkeeping.recognizeBitmap(this, bmp) { text ->
                    val drafts = SmartBookkeeping.parseNatural(text, "拍照记账")
                    if (drafts.isNotEmpty()) showDraftDialog(drafts.first())
                    else Toast.makeText(this, "未识别到金额，请重拍清晰小票", Toast.LENGTH_SHORT).show()
                }
            }
            REQ_IMPORT -> {
                val uri = data?.data ?: return
                try {
                    val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
                    val res = SmartBookkeeping.importAnyBill(bytes, uri.lastPathSegment ?: "bill")
                    val db = DbHelper(this); var ok = 0; var dup = 0
                    for (d in res.drafts) {
                        if (db.insert(d.amountCents, d.direction, d.merchant, d.note, d.source, d.category, ledger = ledgerName, createdAt = d.createdAt, dedupKey = d.dedupKey)) ok++ else dup++
                    }
                    AlertDialog.Builder(this).setTitle("导入完成").setMessage("新增：$ok 条\n重复跳过：$dup 条\n${res.summary}")
                        .setPositiveButton("查看账单") { _, _ -> currentTab = 0; showTab(0) }.show()
                } catch (e: Exception) { Toast.makeText(this, "导入失败：${e.message}", Toast.LENGTH_LONG).show() }
            }
            REQ_EXPORT -> {
                val uri = data?.data ?: return
                try {
                    val sb = StringBuilder("时间,类型,分类,金额,商户,备注,来源,账本\n")
                    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
                    for (r in DbHelper(this).listAll()) {
                        val cols = listOf(fmt.format(Date(r.createdAt)), if (r.direction == "income") "收入" else "支出", r.category, "%.2f".format(r.amountCents / 100.0), r.merchant, r.note, r.source, r.ledger).map { "\"${it.replace("\"", "\"\"")}\"" }
                        sb.append(cols.joinToString(",")).append("\n")
                    }
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                        out.write(sb.toString().toByteArray(Charsets.UTF_8))
                    }
                    Toast.makeText(this, "导出成功", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) { Toast.makeText(this, "导出失败：${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }
}
