package com.priceraahi.app.overlay

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.graphics.drawable.GradientDrawable
import com.priceraahi.app.MainActivity

class FloatingAssistantService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = TextView(this).apply {
            text = "₹"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; colors = intArrayOf(0xFF2679D8.toInt(), 0xFF172D65.toInt()); setStroke(2, 0x887DD3FC.toInt()) }
            elevation = 12f
        }
        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val params = WindowManager.LayoutParams(58, 58, type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.END; x = 8; y = 260 }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragged = false
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; startX = params.x; startY = params.y; dragged = false; true }
                MotionEvent.ACTION_MOVE -> { val dx = (downX - event.rawX).toInt(); val dy = (event.rawY - downY).toInt(); if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > 8) dragged = true; params.x = (startX + dx).coerceAtLeast(0); params.y = (startY + dy).coerceAtLeast(0); wm.updateViewLayout(view, params); true }
                MotionEvent.ACTION_UP -> { if (!dragged) { val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i) }; true }
                else -> false
            }
        }
        bubble = view
        wm.addView(view, params)
    }
    override fun onDestroy() { bubble?.let { runCatching { wm.removeView(it) } }; bubble = null; super.onDestroy() }
}
