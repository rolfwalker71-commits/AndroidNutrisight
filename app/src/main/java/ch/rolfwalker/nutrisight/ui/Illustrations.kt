package ch.rolfwalker.nutrisight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Illustrations of the iOS app (Illustrations.swift). */
enum class IllustrationKind { plate, chart, scale, key, heart, camera, search, water, barcode, text, empty, generated }

/**
 * Illustration for empty states, onboarding and headers. PLACEHOLDER: to be ported faithfully from
 * Components/Illustrations.swift (owned by the Today/Fasting port). Signature must stay.
 */
@Composable
fun Illustration(kind: IllustrationKind, size: Dp = 120.dp, modifier: Modifier = Modifier) {
    val icon = when (kind) {
        IllustrationKind.plate, IllustrationKind.empty -> Icons.Filled.Restaurant
        IllustrationKind.chart -> Icons.Filled.BarChart
        IllustrationKind.scale -> Icons.Filled.MonitorWeight
        IllustrationKind.key -> Icons.Filled.Key
        IllustrationKind.heart -> Icons.Filled.Favorite
        IllustrationKind.camera -> Icons.Filled.CameraAlt
        IllustrationKind.search -> Icons.Filled.Search
        IllustrationKind.water -> Icons.Filled.WaterDrop
        IllustrationKind.barcode -> Icons.Filled.QrCodeScanner
        IllustrationKind.text -> Icons.Filled.ChatBubble
        IllustrationKind.generated -> Icons.Filled.AutoAwesome
    }
    Box(modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(Brand.accentLight, Brand.accent, Brand.accentDeep))), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.45f))
    }
}

/** Empty state with illustration, title and text (EmptyStateView). */
@Composable
fun EmptyStateView(kind: IllustrationKind, title: String, text: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
        Illustration(kind, 110.dp)
        androidx.compose.material3.Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
        androidx.compose.material3.Text(text, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = Tok.secondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
