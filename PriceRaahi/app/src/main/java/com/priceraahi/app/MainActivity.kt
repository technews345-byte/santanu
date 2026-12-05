package com.priceraahi.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.priceraahi.app.data.PriceStore
import com.priceraahi.app.data.StoreDetector
import com.priceraahi.app.overlay.FloatingAssistantService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var store: PriceStore
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = PriceStore(this)
        val shared = intent?.getStringExtra(Intent.EXTRA_TEXT) ?: intent?.dataString ?: getSharedPreferences("price_raahi_detection", MODE_PRIVATE).getString("last_url", null)
        setContent { PriceRaahiScreen(shared) }
    }

    @Composable private fun PriceRaahiScreen(shared: String?) {
        var url by remember { mutableStateOf(shared?.let(::extractUrl).orEmpty()) }
        var price by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("Track a product link or share one from a shopping app.") }
        var showPrice by remember { mutableStateOf(false) }
        var saved by remember { mutableStateOf(0) }
        val points = remember(url, saved) { if (url.isNotBlank()) store.history(url) else emptyList() }
        val bg = Brush.verticalGradient(listOf(Color(0xFF102B58), Color(0xFF080F25), Color(0xFF050817)))
        MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF63C8FF), background = Color(0xFF080F25), surface = Color(0xFF152544))) {
            Box(Modifier.fillMaxSize().background(bg)) {
                LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("PRICERA AHI".replace(" ", ""), color = Color(0xFF78D7FF), fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                                Text("Shop smarter.", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                                Text("Know when the price is right.", color = Color(0xFFB8C7E3))
                            }
                            Surface(shape = RoundedCornerShape(18.dp), color = Color.White.copy(.10f), modifier = Modifier.size(54.dp)) { Box(contentAlignment = Alignment.Center) { Text("₹", color = Color(0xFF7DD3FC), fontSize = 30.sp, fontWeight = FontWeight.Bold) } }
                        }
                    }
                    item {
                        GlassCard {
                            Text("PRODUCT TRACKER", color = Color(0xFF80D8FF), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Paste product URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { val clean = extractUrl(url); url = clean; message = if (StoreDetector.isSupported(clean)) "${StoreDetector.storeFor(clean)} product link recognised. Add a verified price to start its history." else "Link saved locally. Store adapter support may be needed." }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("Track product") }
                                OutlinedButton(onClick = { if (Settings.canDrawOverlays(this@MainActivity)) startService(Intent(this@MainActivity, FloatingAssistantService::class.java)) else startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }) { Text("Enable bubble") }
                            }
                            Text(message, color = Color(0xFFB8C7E3), fontSize = 12.sp)
                        }
                    }
                    item {
                        GlassCard {
                            Text("PRICE HISTORY", color = Color(0xFF80D8FF), fontWeight = FontWeight.Bold, letterSpacing = 2.sp, fontSize = 11.sp)
                            if (url.isBlank() || points.isEmpty()) {
                                Text("Your chart will appear here", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                Text("PriceRaahi never invents old prices. History begins with verified price checks.", color = Color(0xFFB8C7E3), fontSize = 13.sp)
                            } else {
                                val low = points.minOf { it.price }; val high = points.maxOf { it.price }
                                Text("₹${"%.2f".format(low)}  –  ₹${"%.2f".format(high)}", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                                points.takeLast(8).forEach { p -> Text("${SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(p.timestamp))}     ₹${"%.2f".format(p.price)}", color = Color(0xFFB8C7E3), fontSize = 12.sp) }
                            }
                            OutlinedButton(onClick = { showPrice = true }, enabled = url.isNotBlank()) { Text("Add verified price point") }
                        }
                    }
                    item {
                        GlassCard {
                            Text("SUPPORTED STORES", color = Color(0xFF80D8FF), fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp)
                            Text("Amazon  •  Flipkart  •  Myntra  •  Meesho  •  AJIO  •  Tata CLiQ  •  Nykaa  •  Croma", color = Color.White, fontSize = 14.sp)
                            Text("Store price feeds require approved APIs, affiliate feeds or user-confirmed prices. Automatic screen detection is best-effort and only reads the listed shopping apps when you enable Android Accessibility access.", color = Color(0xFFB8C7E3), fontSize = 12.sp)
                        }
                    }
                    item {
                        GlassCard {
                            Text("QUICK SETUP", color = Color(0xFF80D8FF), fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp)
                            Text("1. Allow display over other apps for the floating bubble.\n2. Enable PriceRaahi under Android Accessibility settings for supported-app detection.\n3. Share any product page to PriceRaahi to track it.", color = Color.White, fontSize = 13.sp)
                            OutlinedButton(onClick = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Open accessibility settings") }
                        }
                    }
                }
                if (showPrice) AlertDialog(onDismissRequest = { showPrice = false }, title = { Text("Save current price") }, text = { OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Price in ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) }, confirmButton = { TextButton(onClick = { price.toDoubleOrNull()?.takeIf { it > 0 }?.let { store.add(url, it); saved++; message = "Price point saved." }; price = ""; showPrice = false }) { Text("Save") } }, dismissButton = { TextButton(onClick = { showPrice = false }) { Text("Cancel") } })
            }
        }
    }

    private fun extractUrl(text: String): String = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE).find(text)?.value?.trimEnd('.', ',', ')', ']') ?: text.trim()

    @Composable private fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
        Surface(color = Color.White.copy(.075f), shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth().border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.32f), Color.White.copy(.04f))), RoundedCornerShape(26.dp))) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}
