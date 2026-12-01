package ch.rolfwalker.nutrisight.ui.screens.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ListRow
import ch.rolfwalker.nutrisight.ui.Tok
import java.math.BigDecimal

/** Colored rounded square with a white symbol (IconBadge in Components.swift). */
@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Dp = 30.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(color), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.58f))
    }
}

/** The app mark (BrandMark in Components.swift): gradient tile, white ring at 72 % and a leaf. */
@Composable
fun BrandMark(size: Dp = 58.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.26f))
            .background(Brush.linearGradient(listOf(Brand.accentLight, Brand.accent, Brand.accentDeep))),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(size)) {
            val w = this.size.minDimension * 0.09f
            val d = this.size.minDimension * 0.62f
            val tl = androidx.compose.ui.geometry.Offset((this.size.width - d) / 2, (this.size.height - d) / 2)
            val ring = androidx.compose.ui.geometry.Size(d, d)
            drawArc(Color.White.copy(alpha = 0.35f), 0f, 360f, false, tl, ring, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawArc(Color.White, -90f, 360f * 0.72f, false, tl, ring,
                style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            // Leaf: two quadratic curves, rotated -28°
            val lw = this.size.minDimension * 0.2f
            val lh = this.size.minDimension * 0.3f
            val cx = this.size.width / 2
            val cy = this.size.height / 2
            val leaf = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, cy - lh / 2)
                quadraticTo(cx + lw, cy, cx, cy + lh / 2)
                quadraticTo(cx - lw, cy, cx, cy - lh / 2)
                close()
            }
            rotate(-28f, androidx.compose.ui.geometry.Offset(cx, cy)) { drawPath(leaf, Color.White) }
        }
    }
}

/** Section with an icon header in normal case (sectionHeader in SettingsView.swift). */
@Composable
fun IconSection(
    title: String? = null,
    icon: ImageVector? = null,
    color: Color = Brand.accent,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (title != null) Row(
            Modifier.padding(start = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) IconBadge(icon, color, 24.dp)
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Tok.label)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Tok.card), content = content)
        if (footer != null) Text(footer, style = MaterialTheme.typography.bodySmall, color = Tok.secondary, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp))
    }
}

/** Number as typed on iOS with `.number.grouping(.never)`: "175", "72.5". */
fun plainNumber(v: Double?): String = when {
    v == null -> ""
    v == Math.floor(v) && kotlin.math.abs(v) < 1e15 -> v.toLong().toString()
    else -> BigDecimal(v.toString()).stripTrailingZeros().toPlainString()
}

fun parseNumber(text: String): Double? = text.trim().replace(',', '.').replace("'", "").toDoubleOrNull()

/** Right-aligned number field inside a row (TextField with `value:` binding). Empty text = null. */
@Composable
fun NumberField(
    value: Double?,
    placeholder: String,
    onValue: (Double?) -> Unit,
    decimal: Boolean = true,
    width: Dp = 90.dp,
    enabled: Boolean = true,
) {
    var text by remember { mutableStateOf(plainNumber(value)) }
    // External changes (recalculation, health import) update the text, typing in progress ("72.") stays.
    LaunchedEffect(value) { if (parseNumber(text) != value) text = plainNumber(value) }
    val style = TextStyle(color = if (enabled) Tok.label else Tok.secondary, textAlign = TextAlign.End, fontSize = MaterialTheme.typography.bodyLarge.fontSize)
    Box(Modifier.widthIn(min = width, max = width), contentAlignment = Alignment.CenterEnd) {
        if (text.isEmpty()) Text(placeholder, color = Tok.tertiary, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
        BasicTextField(
            value = text,
            onValueChange = { new ->
                val filtered = new.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }
                text = filtered
                onValue(parseNumber(filtered))
            },
            enabled = enabled,
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(Brand.accent),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** "Title ...... [field] unit" row. */
@Composable
fun NumberRow(
    title: String,
    value: Double?,
    placeholder: String,
    unit: String? = null,
    decimal: Boolean = true,
    unitWidth: Dp = 0.dp,
    onValue: (Double?) -> Unit,
) {
    ListRow(title, trailing = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NumberField(value, placeholder, onValue, decimal)
            if (unit != null) Text(unit, color = Tok.secondary, modifier = if (unitWidth > 0.dp) Modifier.widthIn(min = unitWidth) else Modifier)
        }
    })
}

/** Picker row (Picker in a Form): current label on the right, menu with all options. */
@Composable
fun <T> PickerRow(title: String, options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ListRow(title, onClick = if (enabled) ({ open = true }) else null, trailing = {
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(options.firstOrNull { it.first == selected }?.second ?: "–", color = Tok.secondary, style = MaterialTheme.typography.bodyLarge)
                Icon(Icons.Filled.UnfoldMore, null, tint = Tok.tertiary, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = { Text(label, fontWeight = if (value == selected) FontWeight.SemiBold else FontWeight.Normal) },
                        onClick = { open = false; onSelect(value) },
                    )
                }
            }
        }
    })
}

/** Time button (DatePicker .hourAndMinute): shows HH:mm, opens a 24 h time picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeButton(minutes: Int, enabled: Boolean = true, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(
        Modifier.clip(RoundedCornerShape(8.dp)).background(Tok.fill).clickable(enabled = enabled) { open = true }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) { Text(Fmt.clock(minutes), color = if (enabled) Tok.label else Tok.tertiary, style = MaterialTheme.typography.bodyLarge) }
    if (open) {
        val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false; onChange(state.hour * 60 + state.minute) }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Abbrechen") } },
            text = { TimePicker(state) },
        )
    }
}

/** Button row with icon (Label in a Button), optional spinner. */
@Composable
fun ActionRow(icon: ImageVector?, title: String, color: Color = Tok.accent, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    ListRow(
        title,
        titleColor = if (enabled) color else Tok.tertiary,
        leading = icon?.let { { Icon(it, null, tint = if (enabled) color else Tok.tertiary, modifier = Modifier.size(22.dp)) } },
        trailing = if (busy) ({ CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }) else null,
        onClick = if (enabled && !busy) onClick else null,
    )
}

/** A row with only text (Text or Label inside a Form section). */
@Composable
fun TextRow(text: String, color: Color = Tok.label, icon: ImageVector? = null, iconTint: Color = color) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
        Text(text, color = color, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Asks for POST_NOTIFICATIONS (Android 13+) – ReminderScheduler.requestAuthorization. */
@Composable
fun rememberNotificationPermission(): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return remember(launcher) {
        {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}
