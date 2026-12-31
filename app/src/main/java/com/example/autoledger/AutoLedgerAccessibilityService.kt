package com.example.autoledger

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AutoLedgerAccessibilityService : AccessibilityService() {
    private var lastEventTime = 0L
    private var lastKey = ""
    private var lastTime = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != "com.eg.android.AlipayGphone" && pkg != "com.tencent.mm") return

        val now = System.currentTimeMillis()
        if (now - lastEventTime < 300) return
        lastEventTime = now

        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return

        val root = rootInActiveWindow ?: return
        val text = collectText(root)
        if (text.isBlank()) return

        val isSuccess = listOf("支付成功", "付款成功", "交易成功", "已支付", "已付款").any { text.contains(it) }
        if (!isSuccess) return

        val source = if (pkg == "com.eg.android.AlipayGphone") "支付宝" else "微信"
        val parsed = PaymentParser.parse(text, source) ?: return

        val key = "${parsed.amountCents}|${parsed.merchant}|$source"
        if (key == lastKey && now - lastTime < 60_000) return
        lastKey = key
        lastTime = now

        OverlayManager.show(this, parsed)
    }

    private fun collectText(node: AccessibilityNodeInfo?): String {
        if (node == null) return ""
        val sb = StringBuilder()
        if (!node.text.isNullOrBlank()) sb.append(node.text).append(" ")
        if (!node.contentDescription.isNullOrBlank()) sb.append(node.contentDescription).append(" ")
        for (i in 0 until node.childCount) {
            sb.append(collectText(node.getChild(i)))
        }
        return sb.toString()
    }

    override fun onInterrupt() {}
}
