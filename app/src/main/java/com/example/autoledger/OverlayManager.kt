package com.example.autoledger

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

object OverlayManager {
    private var view: View? = null
    private var wm: WindowManager? = null
    private val handler = Handler(Looper.getMainLooper())
    private var dismissRunnable: Runnable? = null
    private var lastKey = ""
    private var lastTime = 0L

    fun show(context: Context, event: PaymentEvent) {
        val now = System.currentTimeMillis()
        val key = "${event.amountCents}|${event.merchant}|${event.source}"
        if (key == lastKey && now - lastTime < 60_000) return
        lastKey = key; lastTime = now

        handler.post {
            dismiss()
            val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm = windowManager
            val prefs = context.getSharedPreferences("ledger_prefs", Context.MODE_PRIVATE)
            val theme = GlassTheme.from(prefs.getString("theme", GlassTheme.LIQUID.key))

            var selectedCategory = event.category
            var selectedDirection = event.direction
            var selectedAccountId = 1L

            val layout = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(Ui.dp(context, 20), Ui.dp(context, 18), Ui.dp(context, 20), Ui.dp(context, 18))
                background = Ui.glassBg(context, theme, 26)
                elevation = Ui.dp(context, 10).toFloat()
            }
            layout.addView(Ui.text(context, if (selectedDirection == "income") "收入识别" else "支出识别", 12f, theme.accent, true))
            layout.addView(Ui.text(context, "¥%.2f".format(event.amountCents / 100.0), 28f, theme.textMain, true).apply {
                setPadding(0, Ui.dp(context, 6), 0, Ui.dp(context, 2))
            })
            layout.addView(Ui.text(context, "${event.merchant} · ${event.source}", 13f, theme.textSub))
            val catLabel = Ui.text(context, "分类：$selectedCategory", 13f, theme.textMain, true).apply {
                setPadding(0, Ui.dp(context, 12), 0, Ui.dp(context, 6))
            }
            layout.addView(catLabel)

            val scroll = HorizontalScrollView(context)
            val catRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val cats = if (selectedDirection == "income") PaymentParser.incomeCategories else PaymentParser.allCategories
            for (cat in cats) {
                val icon = PaymentParser.categoryIcons[cat] ?: "📦"
                catRow.addView(Ui.pill(context, "$icon$cat", theme.pillBg, theme.textMain) {
                    selectedCategory = cat
                    catLabel.text = "分类：$selectedCategory"
                }.apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = Ui.dp(context, 6) } })
            }
            scroll.addView(catRow); layout.addView(scroll)

            val toggleRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(context, 10), 0, Ui.dp(context, 6)) }
            toggleRow.addView(Ui.pill(context, "支出", if (selectedDirection == "expense") theme.accent else theme.pillBg, if (selectedDirection == "expense") Color.WHITE else theme.textMain) {
                selectedDirection = "expense"
                if (!PaymentParser.allCategories.contains(selectedCategory)) selectedCategory = "其他"
                catLabel.text = "分类：$selectedCategory"
            }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = Ui.dp(context, 6) } })
            toggleRow.addView(Ui.pill(context, "收入", if (selectedDirection == "income") theme.accent else theme.pillBg, if (selectedDirection == "income") Color.WHITE else theme.textMain) {
                selectedDirection = "income"; selectedCategory = "收入"
                catLabel.text = "分类：收入"
            }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            layout.addView(toggleRow)

            val accounts = DbHelper(context).listAccounts()
            val accLabel = Ui.text(context, "账户：${accounts.firstOrNull()?.name ?: "默认账户"}", 12f, theme.textSub).apply {
                setPadding(0, Ui.dp(context, 4), 0, Ui.dp(context, 4))
            }
            layout.addView(accLabel)
            val accScroll = HorizontalScrollView(context)
            val accRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (acc in accounts.take(6)) {
                accRow.addView(Ui.pill(context, acc.name.take(6), theme.pillBg, theme.textMain) {
                    selectedAccountId = acc.id; accLabel.text = "账户：${acc.name}"
                }.apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = Ui.dp(context, 6) } })
            }
            accScroll.addView(accRow); layout.addView(accScroll)

            val btnRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, Ui.dp(context, 12), 0, 0) }
            btnRow.addView(Ui.pill(context, "保存记账", theme.accent, Color.WHITE) {
                val ok = DbHelper(context).insert(
                    amountCents = event.amountCents, direction = selectedDirection,
                    merchant = event.merchant, note = event.note, source = event.source,
                    category = selectedCategory, ledger = prefs.getString("ledger_name", "日常账本") ?: "日常账本",
                    accountId = selectedAccountId, createdAt = event.createdAt
                )
                Toast.makeText(context, if (ok) "已保存：$selectedCategory" else "重复记录已跳过", Toast.LENGTH_SHORT).show()
                dismiss()
            }.apply { layoutParams = LinearLayout.LayoutParams(0, Ui.dp(context, 42), 1f).apply { rightMargin = Ui.dp(context, 8) } })
            btnRow.addView(Ui.pill(context, "忽略", theme.pillBg, theme.textSub) { dismiss() }.apply {
                layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 76), Ui.dp(context, 42))
            })
            layout.addView(btnRow)

            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.CENTER }
            try {
                windowManager.addView(layout, params); view = layout
                dismissRunnable = Runnable { dismiss() }; handler.postDelayed(dismissRunnable!!, 25000)
            } catch (ex: Exception) { Toast.makeText(context, "悬浮窗失败：${ex.message}", Toast.LENGTH_LONG).show() }
        }
    }

    private fun dismiss() {
        dismissRunnable?.let { handler.removeCallbacks(it) }; dismissRunnable = null
        view?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; view = null
    }
}
