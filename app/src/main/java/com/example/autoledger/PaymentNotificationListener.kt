package com.example.autoledger

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class PaymentNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != "com.tencent.mm") return
        val e = sbn.notification.extras ?: return
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val big = e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: ""
        val combined = "$title $text $big"
        Log.d("AutoLedger", "微信通知: $combined")
        val parsed = PaymentParser.parse(combined) ?: return
        if (parsed.amountCents <= 0) return
        val key = "${parsed.amountCents}|${parsed.merchant}|${System.currentTimeMillis() / 60000}"
        if (key == lastKey) return
        lastKey = key
        OverlayManager.show(this, parsed)
    }

    companion object { private var lastKey: String? = null }
}
