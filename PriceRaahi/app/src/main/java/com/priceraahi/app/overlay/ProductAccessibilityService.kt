package com.priceraahi.app.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.priceraahi.app.data.StoreDetector
import android.provider.Settings

/** Best-effort URL discovery. Does not click, submit forms, or collect passwords/payment data. */
class ProductAccessibilityService : AccessibilityService() {
    private var lastUrl = ""
    private var lastLaunch = 0L
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        val allowed = pkg in setOf("com.amazon.mShop.android.shopping", "com.flipkart.android", "com.myntra.android", "com.meesho.supply", "com.ril.ajio")
        if (!allowed) return
        val root = rootInActiveWindow ?: return
        val found = findUrl(root) ?: return
        if (!StoreDetector.isSupported(found) || found == lastUrl || System.currentTimeMillis() - lastLaunch < 4000) return
        lastUrl = found; lastLaunch = System.currentTimeMillis()
        getSharedPreferences("price_raahi_detection", MODE_PRIVATE).edit().putString("last_url", found).apply()
        if (Settings.canDrawOverlays(this)) startService(Intent(this, FloatingAssistantService::class.java))
        sendBroadcast(Intent("com.priceraahi.PRODUCT_DETECTED").setPackage(packageName).putExtra("url", found))
    }
    private fun findUrl(node: AccessibilityNodeInfo): String? {
        val text = buildString { node.text?.let { append(it).append(' ') }; node.contentDescription?.let { append(it).append(' ') }; node.hintText?.let { append(it).append(' ') } }
        Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE).find(text)?.value?.trimEnd('.', ',', ')', ']')?.let { return it }
        for (i in 0 until node.childCount) node.getChild(i)?.let { child -> findUrl(child)?.let { return it } }
        return null
    }
    override fun onInterrupt() = Unit
}
