package com.priceraahi.app.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.priceraahi.app.MainActivity
import com.priceraahi.app.R
import com.priceraahi.app.container
import com.priceraahi.app.notify.Notifier
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The floating ₹ bubble. Runs as a foreground service (required on Android 8+ for a persistent
 * overlay) only while the user has switched it on. Shows over supported shopping apps when the
 * accessibility service is on, otherwise everywhere until switched off.
 */
class FloatingAssistantService : LifecycleService() {
    companion object {
        @Volatile var bubbleAttached = false
            private set
        @Volatile var bubbleVisible = false
            private set
        private const val NOTIFICATION_ID = 41

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, FloatingAssistantService::class.java))
        fun stop(context: Context) { context.stopService(Intent(context, FloatingAssistantService::class.java)) }
    }

    private lateinit var wm: WindowManager
    private var bubble: BubbleView? = null
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private var card: ComposeView? = null
    private var cardOwner: OverlayOwner? = null

    override fun onCreate() {
        super.onCreate()
        startInForeground()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        addBubble()
        lifecycleScope.launch {
            combine(ShoppingContext.foregroundPackage, ShoppingContext.accessibilityConnected) { pkg, connected ->
                !connected || ShoppingContext.isShoppingPackage(pkg)
            }.collect { show -> setBubbleVisible(show) }
        }
    }

    private fun startInForeground() {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, Notifier.CHANNEL_BUBBLE)
            .setSmallIcon(R.drawable.ic_stat_price)
            .setContentTitle("PriceRaahi assistant is on")
            .setContentText("Tap the ₹ bubble on a product page to see its price.")
            .setOngoing(true).setContentIntent(open).setPriority(NotificationCompat.PRIORITY_MIN).build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, n, type)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    @SuppressLint("ClickableViewAccessibility")
    private fun addBubble() {
        val size = dp(64)
        val settings = container.settings
        val (x, y) = settings.bubblePosition(defaultY = resources.displayMetrics.heightPixels / 2 - size / 2)
        bubbleParams = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.END; this.x = x; this.y = y
        }
        val view = BubbleView(this).apply { contentDescription = "PriceRaahi price assistant" }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragged = false
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = bubbleParams.x; startY = bubbleParams.y; dragged = false
                    v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).start(); true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (downX - e.rawX).roundToInt(); val dy = (e.rawY - downY).roundToInt()
                    if (abs(dx) + abs(dy) > dp(6)) dragged = true
                    if (dragged) {
                        bubbleParams.x = (startX + dx).coerceIn(0, resources.displayMetrics.widthPixels - size)
                        bubbleParams.y = (startY + dy).coerceIn(0, resources.displayMetrics.heightPixels - size)
                        runCatching { wm.updateViewLayout(v, bubbleParams) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    if (dragged) settings.saveBubblePosition(bubbleParams.x, bubbleParams.y)
                    else if (e.actionMasked == MotionEvent.ACTION_UP) { v.performClick(); onBubbleTapped() }
                    true
                }
                else -> false
            }
        }
        wm.addView(view, bubbleParams)
        bubble = view
        bubbleAttached = true
        bubbleVisible = true
        view.alpha = 0f; view.animate().alpha(1f).setDuration(250).start()
    }

    private fun setBubbleVisible(show: Boolean) {
        val v = bubble ?: return
        if (show == bubbleVisible) return
        bubbleVisible = show
        if (show) { v.visibility = View.VISIBLE; v.animate().alpha(1f).setDuration(200).start() }
        else { v.animate().alpha(0f).setDuration(150).withEndAction { v.visibility = View.GONE }.start(); closeCard() }
    }

    private fun onBubbleTapped() {
        if (card != null) { closeCard(); return }
        val service = ProductAccessibilityService.instance
        val state: CardState = if (service == null) CardState.NeedsAccessibility else {
            val i = service.inspect()
            if (i.store == null || i.reading == null) CardState.Message(i.message ?: "Nothing to show.") else CardState.Reading(i)
        }
        showCard(state)
    }

    private fun showCard(initial: CardState) {
        val owner = OverlayOwner().also { it.start() }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner); setViewTreeSavedStateRegistryOwner(owner); setViewTreeViewModelStoreOwner(owner)
            setContent {
                OverlayCard(initial, container.repository,
                    onOpenApp = { productId ->
                        startActivity(Intent(this@FloatingAssistantService, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            .apply { productId?.let { putExtra(Notifier.EXTRA_PRODUCT_ID, it) } })
                        closeCard()
                    },
                    onOpenAccessibility = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); closeCard()
                    },
                    onClose = { closeCard() })
            }
        }
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.BOTTOM
        }
        view.setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { closeCard(); true } else false }
        wm.addView(view, params)
        card = view; cardOwner = owner
    }

    private fun closeCard() {
        card?.let { runCatching { wm.removeView(it) } }
        cardOwner?.stop()
        card = null; cardOwner = null
    }

    override fun onDestroy() {
        closeCard()
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null; bubbleAttached = false; bubbleVisible = false
        super.onDestroy()
    }
}

/** Glass ₹ bubble: blue-to-cyan gradient, light rim, soft glow. */
private class BubbleView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.TRANSPARENT; setShadowLayer(9 * d, 0f, 2 * d, Color.argb(150, 34, 211, 238)) }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * d; color = Color.argb(150, 255, 255, 255) }
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; textSize = 24 * d }

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f; val cy = height / 2f; val r = 26 * d
        glow.color = Color.argb(200, 10, 60, 255)
        canvas.drawCircle(cx, cy, r, glow)
        fill.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, Color.rgb(10, 60, 255), Color.rgb(34, 211, 238), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, fill)
        shine.shader = RadialGradient(cx - r * 0.35f, cy - r * 0.45f, r * 0.9f, Color.argb(110, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, shine)
        canvas.drawCircle(cx, cy, r - rim.strokeWidth / 2, rim)
        canvas.drawText("₹", cx, cy - (text.descent() + text.ascent()) / 2, text)
    }
}

/** Minimal lifecycle so Compose can run inside a window that is not an Activity. */
internal class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store
    fun start() { savedState.performRestore(null); registry.currentState = Lifecycle.State.RESUMED }
    fun stop() { registry.currentState = Lifecycle.State.DESTROYED; store.clear() }
}
