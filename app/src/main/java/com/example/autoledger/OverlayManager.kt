package com.example.autoledger

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*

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

            var selectedCategory = event.category
            var selectedDirection = event.direction
            var selectedAccountId = 1L

            val layout = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(36, 32, 36, 32)
                background = roundedBg(0xFFFFFFFF.toInt(), 28f)
            }
            val dirLabel = TextView(context).apply { text = if (selectedDirection == "income") "收入" else "支出"; textSize = 14f; setTextColor(0xFF666666.toInt()) }
            layout.addView(dirLabel)
            layout.addView(TextView(context).apply { text = "¥%.2f".format(event.amountCents / 100.0); textSize = 28f; setTextColor(0xFF1A1A1A.toInt()); setPadding(0, 6, 0, 4) })
            layout.addView(TextView(context).apply { text = "${event.merchant} · ${event.source}"; textSize = 15f; setTextColor(0xFF555555.toInt()) })

            val catLabel = TextView(context).apply { text = "分类：$selectedCategory"; textSize = 14f; setPadding(0, 14, 0, 6) }
            layout.addView(catLabel)
            val scroll = HorizontalScrollView(context)
            val catRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val cats = if (selectedDirection == "income") PaymentParser.incomeCategories else PaymentParser.allCategories
            for (cat in cats) {
                val icon = PaymentParser.categoryIcons[cat] ?: "📦"
                catRow.addView(Button(context).apply {
                    text = "$icon$cat"; textSize = 12f
                    setOnClickListener { selectedCategory = cat; catLabel.text = "分类：$selectedCategory" }
                })
            }
            scroll.addView(catRow); layout.addView(scroll)

            val toggleRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 6, 0, 6) }
            toggleRow.addView(Button(context).apply {
                text = "支出"; setOnClickListener {
                    selectedDirection = "expense"
                    if (!PaymentParser.allCategories.contains(selectedCategory)) selectedCategory = "其他"
                    dirLabel.text = "支出"; catLabel.text = "分类：$selectedCategory"
                }
            })
            toggleRow.addView(Button(context).apply {
                text = "收入"; setOnClickListener {
                    selectedDirection = "income"; selectedCategory = "收入"
                    dirLabel.text = "收入"; catLabel.text = "分类：收入"
                }
            })
            layout.addView(toggleRow)

            val accounts = DbHelper(context).listAccounts()
            val accLabel = TextView(context).apply { text = "账户：${accounts.firstOrNull()?.name ?: "微信"}"; textSize = 13f; setPadding(0, 4, 0, 6) }
            layout.addView(accLabel)
            val accRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (acc in accounts.take(4)) {
                accRow.addView(Button(context).apply {
                    text = acc.name.take(4); textSize = 11f
                    setOnClickListener { selectedAccountId = acc.id; accLabel.text = "账户：${acc.name}" }
                })
            }
            layout.addView(accRow)

            val btnRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(Button(context).apply {
                text = "保存"; setOnClickListener {
                    val ok = DbHelper(context).insert(
                        amountCents = event.amountCents, direction = selectedDirection,
                        merchant = event.merchant, note = event.note, source = event.source,
                        category = selectedCategory, ledger = "日常账本",
                        accountId = selectedAccountId, createdAt = event.createdAt
                    )
                    Toast.makeText(context, if (ok) "已记账：$selectedCategory" else "重复记录已跳过", Toast.LENGTH_SHORT).show()
                    dismiss()
                }
            })
            btnRow.addView(Button(context).apply { text = "忽略"; setOnClickListener { dismiss() } })
            layout.addView(btnRow)

            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
            val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.CENTER }
            try {
                windowManager.addView(layout, params); view = layout
                dismissRunnable = Runnable { dismiss() }; handler.postDelayed(dismissRunnable!!, 25000)
            } catch (ex: Exception) { Toast.makeText(context, "悬浮窗失败：${ex.message}", Toast.LENGTH_LONG).show() }
        }
    }

    private fun roundedBg(color: Int, radius: Float) = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; setColor(color); cornerRadius = radius }
    private fun dismiss() {
        dismissRunnable?.let { handler.removeCallbacks(it) }; dismissRunnable = null
        view?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; view = null
    }
}
