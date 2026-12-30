package com.example.autoledger

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordListActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        DbHelper(this).list().forEach { (cents, merchant, time) ->
            layout.addView(TextView(this).apply {
                text = "¥%.2f  %s  %s".format(cents / 100.0, merchant, fmt.format(Date(time)))
                textSize = 16f; setPadding(0, 16, 0, 16)
            })
        }
        scroll.addView(layout)
        setContentView(scroll)
    }
}
