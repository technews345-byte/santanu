package com.priceraahi.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.priceraahi.app.notify.Notifier
import com.priceraahi.app.overlay.FloatingAssistantService
import com.priceraahi.app.ui.AppRoot
import com.priceraahi.app.ui.MainViewModel
import com.priceraahi.app.ui.PriceRaahiTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val openProduct = MutableSharedFlow<Long>(replay = 1, extraBufferCapacity = 2)
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PriceRaahiTheme { AppRoot(vm, openProduct) } }
        if (savedInstanceState == null) handle(intent)
        val s = container.settings
        if (!s.state.value.onboarded) {
            s.setOnboarded()
            if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Bring the bubble back after an app update or process restart, if the user had it on.
        if (s.state.value.bubbleEnabled && android.provider.Settings.canDrawOverlays(this) && !FloatingAssistantService.bubbleAttached) {
            FloatingAssistantService.start(this)
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(intent: Intent?) {
        intent ?: return
        val productId = intent.getLongExtra(Notifier.EXTRA_PRODUCT_ID, -1L)
        if (productId > 0) { lifecycleScope.launch { openProduct.emit(productId) }; return }
        val shared = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }
        if (!shared.isNullOrBlank()) vm.trackLink(shared)
    }
}
