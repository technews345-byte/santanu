@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.priceraahi.app.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.priceraahi.app.core.Money
import com.priceraahi.app.core.PriceAnalytics
import com.priceraahi.app.core.ProductLinkParser
import com.priceraahi.app.data.Outcome
import com.priceraahi.app.data.TrackedProduct
import com.priceraahi.app.data.TrackingRepository
import com.priceraahi.app.ui.GlassCard
import com.priceraahi.app.ui.PR
import com.priceraahi.app.ui.Pill
import com.priceraahi.app.ui.PriceRaahiTheme
import com.priceraahi.app.ui.SectionLabel
import com.priceraahi.app.ui.dealColor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface CardState {
    data object NeedsAccessibility : CardState
    data class Message(val text: String) : CardState
    data class Reading(val inspection: ScreenInspection) : CardState
}

/** Compact price card shown over the shopping app when the bubble is tapped. */
@Composable
fun OverlayCard(state: CardState, repo: TrackingRepository, onOpenApp: (Long?) -> Unit, onOpenAccessibility: () -> Unit, onClose: () -> Unit) {
    PriceRaahiTheme {
        Box(Modifier.fillMaxWidth().padding(12.dp)) {
            Column(Modifier.background(Brush.verticalGradient(listOf(Color(0xF00B1E6B), Color(0xF5050B2E))), androidx.compose.foundation.shape.RoundedCornerShape(28.dp))) {
                GlassCard(Modifier.fillMaxWidth()) {
                    when (state) {
                        CardState.NeedsAccessibility -> {
                            SectionLabel("PriceRaahi")
                            Text("Let PriceRaahi read this product page", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("Turn on PriceRaahi in Accessibility settings. It reads the price shown on supported shopping pages only when you tap the bubble, and never reads passwords or payment details. Or share the product link to PriceRaahi instead.",
                                color = PR.TextMuted, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onOpenAccessibility) { Text("Open settings") }
                                OutlinedButton(onClick = onClose) { Text("Not now") }
                            }
                        }
                        is CardState.Message -> {
                            SectionLabel("PriceRaahi")
                            Text(state.text, color = Color.White, fontSize = 15.sp)
                            OutlinedButton(onClick = onClose) { Text("Close") }
                        }
                        is CardState.Reading -> ReadingCard(state.inspection, repo, onOpenApp, onClose)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingCard(i: ScreenInspection, repo: TrackingRepository, onOpenApp: (Long?) -> Unit, onClose: () -> Unit) {
    val store = i.store!!; val r = i.reading!!
    val scope = rememberCoroutineScope()
    var savedId by remember { mutableStateOf<Long?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var known by remember { mutableStateOf<TrackedProduct?>(null) }
    val key = ProductLinkParser.identityKey(store, i.url?.let { ProductLinkParser.parse(it)?.externalId }, r.title ?: "")
    LaunchedEffect(key, savedId) { known = repo.observeTracked().first().firstOrNull { it.product.identityKey == key || it.product.id == savedId } }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("On screen · ${store.displayName}")
    }
    Text(r.title ?: "Product title not found", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(r.sellingPrice?.let(Money::format) ?: "Price unavailable", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 28.sp)
        r.mrp?.let { Text("MRP ${Money.format(it)}", color = PR.TextFaint, fontSize = 14.sp, textDecoration = TextDecoration.LineThrough) }
    }
    PriceAnalytics.discount(r.mrp, r.sellingPrice)?.let { (amt, pct) ->
        Text("You save ${Money.format(amt)} (${"%.0f".format(pct)}% off MRP) · ${r.availability.label}", color = PR.Good, fontSize = 13.sp)
    } ?: Text(r.availability.label, color = PR.TextMuted, fontSize = 13.sp)
    Text("Read from this screen at ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())}. Check it matches the page before saving. Coupon, bank and exchange offers are not included.",
        color = PR.TextFaint, fontSize = 11.sp)

    known?.let { k ->
        val s = k.stats
        if (s != null) {
            Text("Your history: lowest ${Money.format(s.lowest)} · average ${Money.format(s.average)} · ${s.observations} prices recorded", color = PR.TextMuted, fontSize = 12.sp)
        }
        Pill(k.deal.label.label, dealColor(k.deal.label))
    }
    status?.let { Text(it, color = PR.Cyan, fontSize = 13.sp) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (savedId == null && r.sellingPrice != null) {
            Button(onClick = {
                scope.launch {
                    when (val res = repo.saveScreenReading(store, r, i.url)) {
                        is Outcome.Ok -> { savedId = res.value; status = "Saved to your price history." }
                        is Outcome.Failed -> status = res.message
                    }
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = PR.Primary)) { Text("Price is right · Save") }
        }
        OutlinedButton(onClick = { onOpenApp(savedId ?: known?.product?.id) }) { Text(if (savedId != null || known != null) "Details" else "Open app") }
        OutlinedButton(onClick = onClose) { Text("Close") }
    }
}
