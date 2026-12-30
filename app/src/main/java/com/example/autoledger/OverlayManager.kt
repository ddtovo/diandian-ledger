package com.example.autoledger

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

object OverlayManager {
    private var view: View? = null
    private var wm: WindowManager? = null
    private val handler = Handler(Looper.getMainLooper())
    private var dismissRunnable: Runnable? = null

    fun show(context: Context, event: PaymentEvent) {
        handler.post {
            dismiss()
            val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm = windowManager
            val layout = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(40, 40, 40, 40)
                setBackgroundColor(0xFFFFFFFF.toInt())
            }
            layout.addView(TextView(context).apply {
                text = "¥%.2f".format(event.amountCents / 100.0); textSize = 24f
            })
            layout.addView(TextView(context).apply {
                text = "${event.merchant} · ${event.source}"; textSize = 16f
            })
            layout.addView(Button(context).apply {
                text = "保存"
                setOnClickListener {
                    DbHelper(context).insert(event.amountCents, event.merchant, event.source)
                    Toast.makeText(context, "已记账", Toast.LENGTH_SHORT).show()
                    dismiss()
                }
            })
            layout.addView(Button(context).apply {
                text = "忽略"; setOnClickListener { dismiss() }
            })

            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.CENTER }

            try {
                windowManager.addView(layout, params)
                view = layout
                dismissRunnable = Runnable { dismiss() }
                handler.postDelayed(dismissRunnable!!, 15000)
            } catch (ex: Exception) {
                Toast.makeText(context, "悬浮窗失败：${ex.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun dismiss() {
        dismissRunnable?.let { handler.removeCallbacks(it) }
        dismissRunnable = null
        view?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        view = null
    }
}
