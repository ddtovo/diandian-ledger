package com.example.autoledger

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.*

class RecordListActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        val items = DbHelper(this).listAll()
        if (items.isEmpty()) layout.addView(TextView(this).apply { text = "暂无记录"; textSize = 16f })
        else for (item in items) {
            val sign = if (item.direction == "income") "+" else "-"
            layout.addView(TextView(this).apply {
                text = "%s¥%.2f  [%s]  %s  %s  %s".format(sign, item.amountCents / 100.0, item.category, item.merchant, item.source, fmt.format(Date(item.createdAt)))
                textSize = 15f; setPadding(0, 16, 0, 16)
            })
        }
        scroll.addView(layout); setContentView(scroll)
    }
}
