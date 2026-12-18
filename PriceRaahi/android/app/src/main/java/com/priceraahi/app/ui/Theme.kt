package com.priceraahi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.priceraahi.app.core.DealLabel

object PR {
    val Background = Color(0xFF050B2E)
    val BackgroundDeep = Color(0xFF030720)
    val Primary = Color(0xFF0A3CFF)
    val Azure = Color(0xFF4DA3FF)
    val Cyan = Color(0xFF22D3EE)
    val Violet = Color(0xFFA855F7)
    val Glass = Color.White.copy(alpha = 0.08f)
    val GlassStrong = Color.White.copy(alpha = 0.12f)
    val TextMuted = Color(0xFFB4C2E3)
    val TextFaint = Color(0xFF7D8BB0)
    val Good = Color(0xFF34D399)
    val Warn = Color(0xFFFBBF24)
    val Bad = Color(0xFFF87171)

    val screen = Brush.verticalGradient(listOf(Color(0xFF0B1E6B), Background, BackgroundDeep))
    val accent = Brush.linearGradient(listOf(Primary, Azure, Cyan))
}

@Composable
fun PriceRaahiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = PR.Azure, onPrimary = Color.White, secondary = PR.Cyan, tertiary = PR.Violet,
            background = PR.Background, surface = Color(0xFF0C1745), surfaceVariant = Color(0xFF14215A),
            onSurface = Color.White, onSurfaceVariant = PR.TextMuted, outline = Color.White.copy(alpha = 0.18f),
            error = PR.Bad,
        ),
        content = content,
    )
}

/** Frosted glass card: translucent fill, light gradient rim. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, padding: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.11f), Color.White.copy(alpha = 0.05f))))
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.34f), PR.Cyan.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))), shape)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String) =
    Text(text.uppercase(), color = PR.Cyan.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.18f)).border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
        .padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

fun dealColor(label: DealLabel): Color = when (label) {
    DealLabel.EXCELLENT -> PR.Good
    DealLabel.GOOD -> PR.Cyan
    DealLabel.AVERAGE -> PR.Azure
    DealLabel.EXPENSIVE -> PR.Warn
    DealLabel.UNAVAILABLE -> PR.TextFaint
    DealLabel.LEARNING -> PR.Violet
}
