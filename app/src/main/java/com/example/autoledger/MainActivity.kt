package com.example.autoledger

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        layout.addView(TextView(this).apply { text = "AutoLedger 自动记账"; textSize = 22f })

        val status = TextView(this).apply { textSize = 14f; setPadding(0, 24, 0, 24) }
        layout.addView(status)

        fun refresh() {
            val enabled = (Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: "").contains(packageName)
            val overlay = Settings.canDrawOverlays(this)
            status.text = "通知使用权：${if (enabled) "已开启" else "未开启"}\n悬浮窗权限：${if (overlay) "已开启" else "未开启"}\n\n开启后，微信支付成功通知会自动弹出记账卡片。"
        }

        layout.addView(Button(this).apply {
            text = "开启通知使用权"
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        })
        layout.addView(Button(this).apply {
            text = "开启悬浮窗权限"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        })
        layout.addView(Button(this).apply {
            text = "查看已记录账单"
            setOnClickListener { startActivity(Intent(this@MainActivity, RecordListActivity::class.java)) }
        })
        refresh()
        setContentView(layout)
    }

    override fun onResume() { super.onResume() }
}
