package com.priceraahi.app.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.priceraahi.app.core.ProductLinkParser
import com.priceraahi.app.core.ScreenPriceParser
import com.priceraahi.app.core.ScreenReading
import com.priceraahi.app.core.Store
import kotlinx.coroutines.flow.MutableStateFlow

/** Which app is in front, shared with the bubble so it only shows over shopping apps. */
object ShoppingContext {
    val foregroundPackage = MutableStateFlow<String?>(null)
    val accessibilityConnected = MutableStateFlow(false)

    fun isShoppingPackage(pkg: String?) = pkg != null && (pkg in Store.allAppPackages || pkg in Store.browserPackages)

    fun accessibilityEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any { it.startsWith(context.packageName + "/") }
    }
}

data class ScreenInspection(val store: Store?, val url: String?, val reading: ScreenReading?, val message: String?)

/**
 * Privacy rules this service follows:
 *  - From window events it keeps only the package name of the app in front (to show or hide the bubble).
 *  - It reads screen text only when the user taps the bubble, and only in supported shopping apps,
 *    or in a browser whose address bar shows a supported store. Anything else is not read.
 *  - Password fields and text inputs are skipped. Nothing is clicked or typed, and nothing is uploaded
 *    except a price the user explicitly saves.
 */
class ProductAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile var instance: ProductAccessibilityService? = null
            private set
        private const val MAX_NODES = 1500
    }

    override fun onServiceConnected() { instance = this; ShoppingContext.accessibilityConnected.value = true }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("keyboard")) return
        ShoppingContext.foregroundPackage.value = pkg
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() { instance = null; ShoppingContext.accessibilityConnected.value = false; super.onDestroy() }

    fun inspect(): ScreenInspection {
        val root = rootInActiveWindow ?: return ScreenInspection(null, null, null, "Couldn't read this screen. Open a product page and try again.")
        val pkg = root.packageName?.toString()
        var url: String? = null
        val store: Store? = when {
            pkg in Store.browserPackages -> {
                url = findAddressBar(root)?.let { if (it.startsWith("http")) it else "https://$it" }
                url?.let { ProductLinkParser.parse(it)?.store }
                    ?: return ScreenInspection(null, url, null, "This page isn't from a supported store.")
            }
            else -> Store.forPackage(pkg) ?: return ScreenInspection(null, null, null, "Open Amazon, Flipkart, Myntra, Meesho or another supported shopping app first.")
        }
        val texts = ArrayList<String>(256)
        collect(root, texts, intArrayOf(0), 0)
        if (url == null) url = texts.firstNotNullOfOrNull { t -> ProductLinkParser.extractUrl(t)?.takeIf { ProductLinkParser.parse(it)?.store == store } }
        val reading = ScreenPriceParser.parse(texts)
        val msg = if (!reading.hasPrice) "No price found on this screen. Open the product's own page (not a list) and tap again." else null
        return ScreenInspection(store, url, reading, msg)
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<String>, count: IntArray, depth: Int) {
        if (count[0]++ > MAX_NODES || depth > 45) return
        if (node.isPassword || node.isEditable) return
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let(out::add)
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() && it != node.text?.toString() }?.let(out::add)
        for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, out, count, depth + 1) }
    }

    private fun findAddressBar(root: AccessibilityNodeInfo): String? {
        val ids = listOf("url_bar", "location_bar_edit_text", "mozac_browser_toolbar_url_view", "url")
        for (id in ids) root.findAccessibilityNodeInfosByViewId("${root.packageName}:id/$id")?.firstOrNull()?.text?.toString()?.let { return it }
        return null
    }
}
