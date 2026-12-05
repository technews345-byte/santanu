@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.priceraahi.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.priceraahi.app.core.AlertType
import com.priceraahi.app.core.Availability
import com.priceraahi.app.core.Money
import com.priceraahi.app.core.PriceAnalytics
import com.priceraahi.app.core.Period
import com.priceraahi.app.core.Store
import com.priceraahi.app.data.Outcome
import com.priceraahi.app.data.Sources
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

private val dateFmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
private fun fmt(t: Long) = dateFmt.format(Date(t))

@Composable
fun ProductDetailScreen(vm: MainViewModel, id: Long, onBack: () -> Unit, onCompare: () -> Unit) {
    val tracked by vm.tracked.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val t = tracked.firstOrNull { it.product.id == id }
    val context = LocalContext.current
    var period by rememberSaveable { mutableStateOf(Period.D30) }
    var addPrice by remember { mutableStateOf(false) }
    var setTarget by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (t == null) { Box(Modifier.fillMaxSize()) { Text("Product not found.", color = PR.TextMuted) }; return }
    val p = t.product; val latest = t.latest; val stats = t.stats
    val shown = PriceAnalytics.filter(t.points, period)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Pill(t.store.displayName, PR.Azure)
                Spacer(Modifier.weight(1f))
                if (busy) LinearProgressIndicator(Modifier.width(60.dp))
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (p.imageUrl != null) AsyncImage(p.imageUrl, p.title, Modifier.size(84.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f)) {
                        Text(p.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        listOfNotNull(p.brand, p.model, p.variant).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), color = PR.TextFaint, fontSize = 12.sp) }
                        if (p.externalId == null) Text("Identified by title only. Share the product link for an exact match.", color = PR.Warn, fontSize = 11.sp)
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                if (latest?.sellingPrice != null) {
                    SectionLabel("Current verified price")
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(Money.format(latest.sellingPrice), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        latest.mrp?.let { Text("MRP ${Money.format(it)}", color = PR.TextFaint, textDecoration = TextDecoration.LineThrough) }
                    }
                    PriceAnalytics.discount(latest.mrp, latest.sellingPrice)?.let { (amt, pct) ->
                        Text("${Money.format(amt)} off MRP (${"%.1f".format(pct)}%)", color = PR.Good, fontSize = 14.sp)
                    }
                    Text(Availability.byId(latest.availability).label + (latest.deliveryCharge?.let { " · Delivery ${if (it == 0.0) "free" else Money.format(it)}" } ?: ""),
                        color = PR.TextMuted, fontSize = 13.sp)
                    Text("Updated ${fmt(latest.sourceTimestamp ?: latest.recordedAt)} · ${Sources.label(latest.source)}", color = PR.TextFaint, fontSize = 12.sp)
                    Text("Selling price only. Coupon, bank-card and exchange offers depend on you and are not included.", color = PR.TextFaint, fontSize = 11.sp)
                } else {
                    SectionLabel("Price unavailable")
                    Text(vm.repo.unavailableReason(t), color = PR.TextMuted, fontSize = 14.sp)
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionLabel("Deal check")
                Pill(t.deal.label.label, dealColor(t.deal.label))
                Text(t.deal.reason, color = PR.TextMuted, fontSize = 13.sp)
                Text("Based only on prices recorded here, not on the store's advertised discount.", color = PR.TextFaint, fontSize = 11.sp)
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionLabel("Price history")
                ChipRow(Period.entries.map { it.label }, period.ordinal) { period = Period.entries[it] }
                PriceChart(shown)
                stats?.let { s ->
                    StatGrid(listOf(
                        "Lowest" to "${Money.format(s.lowest)}\n${SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(s.lowestAt))}",
                        "Highest" to Money.format(s.highest),
                        "Average" to Money.format(s.average),
                        "Previous" to (s.previous?.let(Money::format) ?: "—"),
                        "Change" to (s.movementPercent?.let { "${if (it > 0) "+" else ""}${"%.1f".format(it)}%" } ?: "—"),
                        "Changes" to "${s.changes} in ${s.observations} prices",
                    ))
                    Text("Tracking since ${fmt(s.firstAt)}. Earlier prices are not shown because they were not recorded.", color = PR.TextFaint, fontSize = 11.sp)
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionLabel("Actions")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (t.store.hasAuthorisedApi) Button(onClick = { vm.refresh(id) }, colors = ButtonDefaults.buttonColors(containerColor = PR.Primary)) {
                        Icon(Icons.Filled.Refresh, null); Spacer(Modifier.width(4.dp)); Text("Refresh")
                    }
                    OutlinedButton(onClick = { addPrice = true }) { Text("Add price I see") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { setTarget = true }) {
                        Icon(Icons.Filled.NotificationsActive, null); Spacer(Modifier.width(4.dp))
                        Text(p.targetPrice?.let { "Target ${Money.format(it)}" } ?: "Set target price")
                    }
                    OutlinedButton(onClick = { vm.loadCompare(id); onCompare() }) { Text("Compare stores") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    p.url?.let { url ->
                        OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }) {
                            Icon(Icons.Filled.ShoppingCart, null); Spacer(Modifier.width(4.dp)); Text("Open store")
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text("Alerts", color = PR.TextMuted, fontSize = 13.sp); Spacer(Modifier.width(6.dp))
                    Switch(checked = p.alertsEnabled, onCheckedChange = { vm.setAlerts(id, it) })
                }
                TextButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, null, tint = PR.Bad); Text("Stop tracking", color = PR.Bad) }
            }
        }
        item { SectionLabel("Recorded prices") }
        items(t.records.reversed().take(20), key = { it.id }) { r ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(fmt(r.sourceTimestamp ?: r.recordedAt), color = Color.White, fontSize = 13.sp)
                    Text(Sources.label(r.source), color = PR.TextFaint, fontSize = 11.sp)
                }
                Text(r.sellingPrice?.let(Money::format) ?: Availability.byId(r.availability).label, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
    if (addPrice) PriceDialog(t.latestPrice, onDismiss = { addPrice = false }) { price, mrp, inStock -> vm.addManualPrice(id, price, mrp, inStock); addPrice = false }
    if (setTarget) TargetDialog(p.targetPrice, t.latestPrice, onDismiss = { setTarget = false }) { vm.setTarget(id, it); setTarget = false }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Stop tracking?") },
        text = { Text("This deletes this product's recorded prices and alerts.") },
        confirmButton = { TextButton(onClick = { vm.delete(id); confirmDelete = false; onBack() }) { Text("Delete", color = PR.Bad) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
}

@Composable
private fun StatGrid(cells: List<Pair<String, String>>) {
    cells.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (k, v) ->
                Column(Modifier.weight(1f)) {
                    Text(k, color = PR.TextFaint, fontSize = 11.sp)
                    Text(v, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PriceDialog(current: Double?, onDismiss: () -> Unit, onSave: (Double, Double?, Boolean) -> Unit) {
    var price by remember { mutableStateOf("") }
    var mrp by remember { mutableStateOf("") }
    var inStock by remember { mutableStateOf(true) }
    val pv = price.replace(",", "").toDoubleOrNull()?.takeIf { it > 0 }
    val mv = mrp.replace(",", "").toDoubleOrNull()?.takeIf { it > 0 }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add the price you see") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter the selling price shown on the product page right now. It is saved as \"entered by you\".", fontSize = 13.sp)
                OutlinedTextField(price, { price = it }, label = { Text("Selling price ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(mrp, { mrp = it }, label = { Text("MRP ₹ (optional)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(inStock, { inStock = it }); Text("In stock") }
                if (mv != null && pv != null && mv < pv) Text("MRP is lower than the price; please check.", color = PR.Warn, fontSize = 12.sp)
                current?.let { Text("Last recorded: ${Money.format(it)}", color = PR.TextFaint, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(pv!!, mv, inStock) }, enabled = pv != null && (mv == null || mv >= pv)) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun TargetDialog(target: Double?, current: Double?, onDismiss: () -> Unit, onSave: (Double?) -> Unit) {
    var text by remember { mutableStateOf(target?.let { "%.0f".format(it) } ?: "") }
    val v = text.replace(",", "").toDoubleOrNull()?.takeIf { it > 0 }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Target price") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("You'll get a notification when a verified price is at or below this.", fontSize = 13.sp)
                current?.let { Text("Current verified price: ${Money.format(it)}", color = PR.TextFaint, fontSize = 12.sp) }
                OutlinedTextField(text, { text = it }, label = { Text("Buy at ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(v) }, enabled = v != null) { Text("Save") } },
        dismissButton = { Row { if (target != null) TextButton(onClick = { onSave(null) }) { Text("Remove") }; TextButton(onClick = onDismiss) { Text("Cancel") } } })
}

@Composable
fun CompareScreen(vm: MainViewModel) {
    val tracked by vm.tracked.collectAsStateWithLifecycle()
    val result by vm.compare.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val selected = tracked.firstOrNull { it.product.id == result?.first }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("Compare stores", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Finds the same model and variant on other stores through their authorised APIs. Different variants are never treated as the same product.", color = PR.TextMuted, fontSize = 13.sp)
        }
        item {
            Box {
                OutlinedButton(onClick = { menu = true }, enabled = tracked.isNotEmpty()) {
                    Text(selected?.product?.title?.take(40) ?: if (tracked.isEmpty()) "Track a product first" else "Choose a product", maxLines = 1)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    tracked.forEach { t -> DropdownMenuItem(text = { Text("${t.product.title.take(50)} · ${t.store.displayName}") }, onClick = { menu = false; vm.loadCompare(t.product.id) }) }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        when (val r = result?.second) {
            null -> {}
            is Outcome.Failed -> item { GlassCard(Modifier.fillMaxWidth()) { SectionLabel("Comparison unavailable"); Text(r.message, color = PR.TextMuted, fontSize = 14.sp) } }
            is Outcome.Ok -> {
                val offers = r.value.offers
                val best = offers.filter { it.sellingPrice != null && it.availability != Availability.OUT_OF_STOCK.id }
                    .minByOrNull { it.sellingPrice!! + (it.deliveryCharge ?: 0.0) }
                if (offers.isEmpty()) item { Text("No exact match with a verified price was found on other stores.", color = PR.TextMuted) }
                items(offers, key = { it.storeId + it.productUrl }) { o ->
                    GlassCard(Modifier.fillMaxWidth().clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(o.productUrl))) } }, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(o.storeName, color = Color.White, fontWeight = FontWeight.Bold)
                                Text(o.title, color = PR.TextMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(o.sellingPrice?.let(Money::format) ?: "Price unavailable", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                o.deliveryCharge?.let { Text(if (it == 0.0) "Free delivery" else "+ ${Money.format(it)} delivery", color = PR.TextFaint, fontSize = 11.sp) }
                            }
                        }
                        Text("${Availability.byId(o.availability).label} · ${o.fetchedAt?.let { s -> runCatching { fmt(Instant.parse(s).toEpochMilli()) }.getOrDefault(s) } ?: ""} · ${Sources.label(o.source)}",
                            color = PR.TextFaint, fontSize = 11.sp)
                        Text("Match: ${o.matchReason}", color = PR.TextFaint, fontSize = 11.sp)
                        if (o == best) Pill("Lowest verified total", PR.Good)
                    }
                }
                if (r.value.unavailable.isNotEmpty()) item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        SectionLabel("Not compared")
                        r.value.unavailable.forEach { g -> Text("${g.storeName}: ${g.reason}", color = PR.TextMuted, fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

@Composable
fun AlertsScreen(vm: MainViewModel, onOpen: (Long) -> Unit) {
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val tracked by vm.tracked.collectAsStateWithLifecycle()
    LaunchedEffect(alerts.size) { if (alerts.any { !it.read }) vm.markAlertsRead() }
    val targets = tracked.filter { it.product.targetPrice != null }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Alerts", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionLabel("Your target prices")
                if (targets.isEmpty()) Text("Open a product and tap \"Set target price\".", color = PR.TextMuted, fontSize = 13.sp)
                targets.forEach { t ->
                    Row(Modifier.fillMaxWidth().clickable { onOpen(t.product.id) }, verticalAlignment = Alignment.CenterVertically) {
                        Text(t.product.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${t.latestPrice?.let(Money::format) ?: "—"} → ${Money.format(t.product.targetPrice!!)}", color = PR.Cyan, fontSize = 13.sp)
                    }
                }
                Text("Checks run every 3 hours for stores with an authorised API (needs the price server). Other stores update when you save a price.", color = PR.TextFaint, fontSize = 11.sp)
            }
        }
        item { SectionLabel("History") }
        if (alerts.isEmpty()) item { Text("No alerts yet.", color = PR.TextFaint) }
        items(alerts, key = { it.id }) { a ->
            val title = tracked.firstOrNull { it.product.id == a.storeProductId }?.product?.title ?: ""
            GlassCard(Modifier.fillMaxWidth().clickable { onOpen(a.storeProductId) }, padding = 14.dp) {
                Text(AlertType.byId(a.type)?.title ?: a.type, color = PR.Cyan, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(title, color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(a.message, color = PR.TextMuted, fontSize = 13.sp)
                Text(fmt(a.createdAt), color = PR.TextFaint, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun ProfileScreen(vm: MainViewModel) {
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var url by remember(settings.serverUrl) { mutableStateOf(settings.serverUrl) }
    var confirmDelete by remember { mutableStateOf(false) }
    var quietMenu by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("Profile & settings", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        item { AssistantStatusCard(vm) }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionLabel("Price server")
                Text("Automatic Amazon and Flipkart prices, scheduled checks and store comparison run on your PriceRaahi server with your own API keys. Without it, prices come from your screen or what you enter.",
                    color = PR.TextMuted, fontSize = 13.sp)
                OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("Server address") }, placeholder = { Text("https://your-server.example.com") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.testServer(url.trim()) }, enabled = url.startsWith("https://") || url.startsWith("http://")) { Text("Connect") }
                    if (settings.serverUrl.isNotBlank()) OutlinedButton(onClick = { vm.settings.setServerUrl(""); url = "" }) { Text("Disconnect") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionLabel("Quiet hours")
                val label = if (settings.quietStartHour == null) "Off" else "%02d:00 – %02d:00 (alerts arrive silently)".format(settings.quietStartHour, settings.quietEndHour)
                Box {
                    OutlinedButton(onClick = { quietMenu = true }) { Text(label) }
                    DropdownMenu(quietMenu, { quietMenu = false }) {
                        DropdownMenuItem(text = { Text("Off") }, onClick = { vm.settings.setQuietHours(null, null); quietMenu = false })
                        listOf(22 to 7, 23 to 7, 21 to 8, 0 to 6).forEach { (s, e) ->
                            DropdownMenuItem(text = { Text("%02d:00 – %02d:00".format(s, e)) }, onClick = { vm.settings.setQuietHours(s, e); quietMenu = false })
                        }
                    }
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionLabel("Where prices come from")
                Store.entries.forEach { s ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(s.displayName, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(s.apiName ?: "Your screen / manual", color = if (s.hasAuthorisedApi) PR.Cyan else PR.TextFaint, fontSize = 12.sp)
                    }
                }
                Text("PriceRaahi never scrapes stores, bypasses logins or CAPTCHAs, or makes up prices.", color = PR.TextFaint, fontSize = 11.sp)
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionLabel("Privacy")
                Text("Your tracked products and prices are stored on this phone. If you connect a price server, product links and the prices you save are sent to it, nothing else. " +
                    "The accessibility feature reads only the product page you tap the bubble on, in supported shopping apps; it never reads passwords, payment details or other apps, and never records the screen.",
                    color = PR.TextMuted, fontSize = 12.sp)
                TextButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, null, tint = PR.Bad); Text("Delete my data and account", color = PR.Bad) }
            }
        }
        item { Text("PriceRaahi 1.0.0", color = PR.TextFaint, fontSize = 11.sp) }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete everything?") },
        text = { Text("Deletes all tracked products, price history, alerts and settings on this phone, and your account on the price server if connected.") },
        confirmButton = { TextButton(onClick = { vm.deleteEverything(); confirmDelete = false }) { Text("Delete", color = PR.Bad) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
}
