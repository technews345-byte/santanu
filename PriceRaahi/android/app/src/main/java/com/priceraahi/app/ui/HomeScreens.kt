@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.priceraahi.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.priceraahi.app.core.DealLabel
import com.priceraahi.app.core.Money
import com.priceraahi.app.data.TrackedProduct
import com.priceraahi.app.overlay.FloatingAssistantService
import com.priceraahi.app.overlay.ShoppingContext
import java.util.Calendar

@Composable
fun HomeScreen(vm: MainViewModel, onOpen: (Long) -> Unit, onTab: (String) -> Unit) {
    val tracked by vm.tracked.collectAsStateWithLifecycle()
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    val busy by vm.busy.collectAsStateWithLifecycle()
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }
    val results = if (query.isBlank()) emptyList() else tracked.filter { it.product.title.contains(query, true) || it.store.displayName.contains(query, true) }
    val drops = tracked.filter { (it.stats?.movementPercent ?: 0.0) < 0 }
    val deals = tracked.filter { it.deal.label == DealLabel.EXCELLENT || it.deal.label == DealLabel.GOOD }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text("PRICERAAHI", color = PR.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(greeting, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("Shop Smart. Track Prices. Save More.", color = PR.TextMuted, fontSize = 15.sp)
        }
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Search your tracked products") })
            results.forEach { ProductRow(it, vm, onOpen) }
            if (query.isNotBlank() && results.isEmpty()) Text("No tracked product matches. Add it with a product link.", color = PR.TextFaint, fontSize = 13.sp)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Tracked", "${tracked.size}", Modifier.weight(1f)) { onTab("track") }
                StatTile("Price drops", "${drops.size}", Modifier.weight(1f)) { onTab("track") }
                StatTile("Alerts", "${alerts.count { !it.read }}", Modifier.weight(1f)) { onTab("alerts") }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionLabel("Track a product")
                Text("Paste a product link, use Share → PriceRaahi in a shopping app, or tap the ₹ bubble on a product page.", color = PR.TextMuted, fontSize = 13.sp)
                Button(onClick = { adding = true }, colors = ButtonDefaults.buttonColors(containerColor = PR.Primary)) {
                    Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Add product link")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        item { AssistantStatusCard(vm) }
        if (alerts.any { !it.read }) item {
            GlassCard(Modifier.fillMaxWidth().clickable { onTab("alerts") }) {
                SectionLabel("Price alerts")
                alerts.filter { !it.read }.take(3).forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.NotificationsActive, null, tint = PR.Cyan, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(a.message, color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (deals.isNotEmpty()) item { SectionLabel("Best observed deals") }
        items(deals.take(5), key = { "deal" + it.product.id }) { ProductRow(it, vm, onOpen) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Recently tracked"); Spacer(Modifier.weight(1f))
                if (tracked.isNotEmpty()) TextButton(onClick = { onTab("compare") }) { Text("Compare stores") }
            }
        }
        if (tracked.isEmpty()) item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Nothing tracked yet", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("PriceRaahi only shows prices it has verified: from an authorised store API, or read from your screen and confirmed by you. History starts from your first verified price; earlier prices are never invented.",
                    color = PR.TextMuted, fontSize = 13.sp)
            }
        }
        items(tracked.take(6), key = { "recent" + it.product.id }) { ProductRow(it, vm, onOpen) }
    }
    if (adding) AddLinkDialog(onDismiss = { adding = false }) { vm.trackLink(it); adding = false }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    GlassCard(modifier.clickable(onClick = onClick), padding = 14.dp) {
        Text(value, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(label, color = PR.TextMuted, fontSize = 12.sp)
    }
}

@Composable
fun ProductRow(t: TrackedProduct, vm: MainViewModel, onOpen: (Long) -> Unit) {
    val s = t.stats
    GlassCard(Modifier.fillMaxWidth().clickable { onOpen(t.product.id) }, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.product.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(t.store.displayName + (t.product.targetPrice?.let { " · target ${Money.format(it)}" } ?: ""), color = PR.TextFaint, fontSize = 12.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(t.latestPrice?.let(Money::format) ?: "Price unavailable", color = if (t.latestPrice != null) Color.White else PR.TextFaint,
                    fontWeight = FontWeight.Bold, fontSize = if (t.latestPrice != null) 18.sp else 13.sp)
                s?.movementPercent?.let { m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (m < 0) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward, null, tint = if (m < 0) PR.Good else PR.Warn, modifier = Modifier.size(14.dp))
                        Text("${"%.1f".format(kotlin.math.abs(m))}% vs ${Money.format(s.previous!!)}", color = if (m < 0) PR.Good else PR.Warn, fontSize = 12.sp)
                    }
                }
                s?.let { Text("Lowest ${Money.format(it.lowest)}", color = PR.TextFaint, fontSize = 11.sp) }
            }
        }
        if (t.latestPrice != null) Pill(t.deal.label.label, dealColor(t.deal.label))
    }
}

@Composable
fun AssistantStatusCard(vm: MainViewModel) {
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    val overlay = remember(tick) { Settings.canDrawOverlays(context) }
    val accessibility = remember(tick) { ShoppingContext.accessibilityEnabled(context) }
    val notifications = remember(tick) {
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionLabel("Floating assistant")
                Text(if (settings.bubbleEnabled && overlay) "On" + (if (accessibility) " · shows in shopping apps" else " · shows everywhere") else "Off",
                    color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Switch(checked = settings.bubbleEnabled && overlay, onCheckedChange = { on ->
                if (on && !overlay) {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    vm.settings.setBubbleEnabled(true)
                } else {
                    vm.settings.setBubbleEnabled(on)
                    if (on) FloatingAssistantService.start(context) else FloatingAssistantService.stop(context)
                }
            })
        }
        StatusLine(Icons.Filled.Layers, "Display over other apps", overlay) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
        }
        StatusLine(Icons.Filled.Accessibility, "Read product pages when you tap (optional)", accessibility) {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        StatusLine(Icons.Filled.NotificationsActive, "Price alert notifications", notifications) {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }
}

@Composable
private fun StatusLine(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, ok: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = !ok, onClick = onFix), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = PR.TextMuted, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp))
        Text(label, color = PR.TextMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (ok) Icon(Icons.Filled.CheckCircle, "Allowed", tint = PR.Good, modifier = Modifier.size(18.dp))
        else Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Allow", color = PR.Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.RadioButtonUnchecked, "Not allowed", tint = PR.TextFaint, modifier = Modifier.size(18.dp))
        }
    }
}

enum class SortBy(val label: String) { RECENT("Recent"), DROP("Biggest drop"), PRICE("Price"), NAME("Name") }
enum class FilterBy(val label: String) { ALL("All"), DROPPED("Price dropped"), TARGET("Target set"), UNAVAILABLE("No price") }

@Composable
fun TrackScreen(vm: MainViewModel, onOpen: (Long) -> Unit) {
    val tracked by vm.tracked.collectAsStateWithLifecycle()
    var sort by rememberSaveable { mutableStateOf(SortBy.RECENT) }
    var filter by rememberSaveable { mutableStateOf(FilterBy.ALL) }
    var adding by remember { mutableStateOf(false) }
    val shown = tracked.filter {
        when (filter) {
            FilterBy.ALL -> true
            FilterBy.DROPPED -> (it.stats?.movementPercent ?: 0.0) < 0
            FilterBy.TARGET -> it.product.targetPrice != null
            FilterBy.UNAVAILABLE -> it.latestPrice == null
        }
    }.let { list ->
        when (sort) {
            SortBy.RECENT -> list.sortedByDescending { it.product.createdAt }
            SortBy.DROP -> list.sortedBy { it.stats?.movementPercent ?: 0.0 }
            SortBy.PRICE -> list.sortedBy { it.latestPrice ?: Double.MAX_VALUE }
            SortBy.NAME -> list.sortedBy { it.product.title.lowercase() }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tracked products", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, null); Text("Add") }
            }
        }
        item { ChipRow(FilterBy.entries.map { it.label }, filter.ordinal) { filter = FilterBy.entries[it] } }
        item { ChipRow(SortBy.entries.map { "Sort: " + it.label }, sort.ordinal) { sort = SortBy.entries[it] } }
        if (shown.isEmpty()) item { Text(if (tracked.isEmpty()) "Add a product link to start tracking." else "No products match this filter.", color = PR.TextFaint) }
        items(shown, key = { it.product.id }) { ProductRow(it, vm, onOpen) }
        item { Spacer(Modifier.height(40.dp)) }
    }
    if (adding) AddLinkDialog(onDismiss = { adding = false }) { vm.trackLink(it); adding = false }
}

@Composable
fun ChipRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(labels.size) { i ->
            FilterChip(selected = i == selected, onClick = { onSelect(i) }, label = { Text(labels[i]) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PR.Primary.copy(alpha = 0.6f), selectedLabelColor = Color.White, labelColor = PR.TextMuted))
        }
    }
}

@Composable
fun AddLinkDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Track a product") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it }, label = { Text("Product link") }, placeholder = { Text("https://www.amazon.in/dp/…") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                Text("Amazon, Flipkart, Myntra, Meesho, AJIO, Tata CLiQ, Nykaa, Croma, Reliance Digital, Vijay Sales", color = PR.TextFaint, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(text) }, enabled = text.isNotBlank()) { Text("Track") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
