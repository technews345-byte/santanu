package com.priceraahi.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.priceraahi.app.core.Money
import com.priceraahi.app.core.PriceAnalytics
import com.priceraahi.app.core.PricePoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Line chart of verified observations only. Marks the highest (amber), lowest (green), current
 * (cyan) points and every price drop (small dots). Tap to read a point.
 */
@Composable
fun PriceChart(points: List<PricePoint>, modifier: Modifier = Modifier) {
    val sorted = remember(points) { points.sortedBy { it.time } }
    var selected by remember(points) { mutableStateOf<PricePoint?>(null) }
    val fmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }
    Column(modifier) {
        if (sorted.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(150.dp)) {
                Text("No verified prices in this period. History starts with the first verified price.", color = PR.TextFaint, fontSize = 13.sp)
            }
            return@Column
        }
        val lo = sorted.minOf { it.price }; val hi = sorted.maxOf { it.price }
        val drops = PriceAnalytics.dropEvents(sorted).toSet()
        val t0 = sorted.first().time; val t1 = sorted.last().time
        Canvas(Modifier.fillMaxWidth().height(170.dp)
            .semantics { contentDescription = "Price history chart, lowest ${Money.format(lo)}, highest ${Money.format(hi)}, current ${Money.format(sorted.last().price)}" }
            .pointerInput(sorted) {
                detectTapGestures { tap ->
                    val w = size.width.toFloat()
                    selected = sorted.minByOrNull { p -> abs(xFor(p.time, t0, t1, w, sorted.size, sorted.indexOf(p)) - tap.x) }
                }
            }) {
            val w = size.width; val h = size.height; val pad = 14f
            val span = (hi - lo).takeIf { it > 0 } ?: (hi * 0.05).coerceAtLeast(1.0)
            fun y(v: Double) = (pad + (1 - (v - lo) / span) * (h - 2 * pad)).toFloat().let { if (hi == lo) h / 2 else it }
            fun x(i: Int) = xFor(sorted[i].time, t0, t1, w, sorted.size, i)
            // grid
            for (k in 0..3) {
                val gy = pad + k * (h - 2 * pad) / 3
                drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, gy), Offset(w, gy), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            }
            // stepped line: a price holds until the next observation
            val line = Path().apply {
                moveTo(x(0), y(sorted[0].price))
                for (i in 1 until sorted.size) { lineTo(x(i), y(sorted[i - 1].price)); lineTo(x(i), y(sorted[i].price)) }
                if (sorted.size == 1) lineTo(w, y(sorted[0].price))
            }
            val fill = Path().apply { addPath(line); lineTo(if (sorted.size == 1) w else x(sorted.lastIndex), h); lineTo(x(0), h); close() }
            drawPath(fill, Brush.verticalGradient(listOf(PR.Azure.copy(alpha = 0.28f), Color.Transparent)))
            drawPath(line, Brush.horizontalGradient(listOf(PR.Azure, PR.Cyan)), style = Stroke(width = 4f))
            sorted.forEachIndexed { i, p -> if (p in drops) drawCircle(PR.Good.copy(alpha = 0.8f), 5f, Offset(x(i), y(p.price))) }
            val iLo = sorted.indexOfLast { it.price == lo }; val iHi = sorted.indexOfLast { it.price == hi }
            drawCircle(PR.Warn, 8f, Offset(x(iHi), y(hi)))
            drawCircle(PR.Good, 8f, Offset(x(iLo), y(lo)))
            drawCircle(Color.White, 9f, Offset(x(sorted.lastIndex), y(sorted.last().price)))
            drawCircle(PR.Cyan, 6f, Offset(x(sorted.lastIndex), y(sorted.last().price)))
            selected?.let { s -> val i = sorted.indexOf(s); drawLine(Color.White.copy(alpha = 0.5f), Offset(x(i), 0f), Offset(x(i), h), 2f) }
        }
        val s = selected
        Text(
            if (s != null) "${fmt.format(Date(s.time))} · ${Money.format(s.price)}"
            else "High ${Money.format(hi)}  ·  Low ${Money.format(lo)}  ·  ${sorted.size} verified prices",
            color = PR.TextMuted, fontSize = 12.sp,
        )
    }
}

/** Time-proportional x; falls back to even spacing when all points share a timestamp. */
private fun xFor(t: Long, t0: Long, t1: Long, w: Float, n: Int, i: Int): Float {
    val pad = 12f
    return if (t1 > t0) pad + (t - t0).toFloat() / (t1 - t0) * (w - 2 * pad) else if (n <= 1) pad else pad + i.toFloat() / (n - 1) * (w - 2 * pad)
}
