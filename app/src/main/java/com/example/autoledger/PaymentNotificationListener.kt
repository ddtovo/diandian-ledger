package com.example.autoledger

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class PaymentNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val source = when (sbn.packageName) {
            "com.tencent.mm" -> "微信"
            "com.eg.android.AlipayGphone" -> "支付宝"
            else -> return
        }
        val e = sbn.notification?.extras ?: return
        val combined = listOf(
            e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "",
            e.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "",
            e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: "",
            e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""
        ).joinToString(" ").trim()
        Log.d("AutoLedger", "$source 通知: $combined")
        val parsed = PaymentParser.parse(combined, source) ?: return
        OverlayManager.show(this, parsed)
    }
}
