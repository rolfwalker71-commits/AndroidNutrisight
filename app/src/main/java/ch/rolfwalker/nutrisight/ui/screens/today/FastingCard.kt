package ch.rolfwalker.nutrisight.ui.screens.today

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.nutrisight.core.FastingEngine
import ch.rolfwalker.nutrisight.core.FastingMilestone
import ch.rolfwalker.nutrisight.core.FastingPlan
import ch.rolfwalker.nutrisight.core.FastingState
import ch.rolfwalker.nutrisight.core.FastingStore
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.services.FastingService
import ch.rolfwalker.nutrisight.services.Reminders
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.CalorieRing
import ch.rolfwalker.nutrisight.ui.Card
import ch.rolfwalker.nutrisight.ui.LocalNav
import ch.rolfwalker.nutrisight.ui.Tok

private const val HOUR = FastingEngine.HOUR

/** Intermittent fasting on «Heute»: fasting phase, stages, eating window plan and controls (FastingCard.swift). */
@Composable
fun FastingCard() {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val now = rememberNow()
    val state = FastingStore.state
    var expanded by rememberSaveable { mutableStateOf(false) }
    var editingStart by remember { mutableStateOf(false) }
    var confirmEnd by remember { mutableStateOf(false) }
    val s = Settings.data
    val goal = s.fastingGoalHours
    val plan = if (s.fastingWindowEnabled) FastingPlan(goal, s.fastingWindowStartMinutes) else null
    val suggested = remember(state, now / 60_000) { FastingService.suggestedStart(now) }

    LaunchedEffect(Unit) { FastingService.resume(ctx) }

    fun begin(at: Long) {
        FastingService.start(ctx, goal, at)
        ctx.findActivity()?.let { Reminders.requestPermission(it) }
    }
    fun finish() = FastingService.finishFast(ctx)
    fun stopAll() = FastingService.endEatingWindow(ctx)

    Card {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Header(state, now) { if (state == null) expanded = !expanded }
            when {
                state == null -> Idle(now, plan, suggested, expanded, goal, ::begin)
                state.phase == FastingState.Phase.fasting -> Fasting(state, now, onFinish = { if (state.isOver(now)) finish() else confirmEnd = true }, onEditStart = { editingStart = true })
                else -> Eating(state, now, onStart = { begin(suggested ?: System.currentTimeMillis()) }, onStop = ::stopAll)
            }
            if (state != null || expanded) {
                HorizontalDivider(thickness = 0.5.dp, color = Tok.separator)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinkLabel("Anleitung", Icons.AutoMirrored.Filled.MenuBook) { nav.push { FastingGuideScreen() } }
                    Spacer(Modifier.weight(1f))
                    LinkLabel("Verlauf", Icons.Filled.BarChart) { nav.push { FastingHistoryScreen() } }
                }
            }
        }
    }

    if (confirmEnd && state != null) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text("Fasten jetzt beenden?") },
            text = { Text("Du hast ${FastingEngine.clock(state.elapsed(System.currentTimeMillis()))} von ${state.goalHours} Stunden gefastet. Die Phase wird als vorzeitig beendet gespeichert.") },
            confirmButton = { TextButton(onClick = { confirmEnd = false; finish() }) { Text("Jetzt beenden", color = Brand.over) } },
            dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Weiterfasten") } },
        )
    }
    if (editingStart && state != null) {
        val n = System.currentTimeMillis()
        DateTimeDialog(
            title = "Startzeit ändern",
            initial = state.start,
            min = n - 48 * HOUR,
            max = n,
            footer = "Zum Beispiel, wenn du schon früher aufgehört hast zu essen. Ziel und Mitteilung passen sich an.",
            onDismiss = { editingStart = false },
            onConfirm = { editingStart = false; FastingService.updateStart(ctx, it) },
        )
    }
}

@Composable
private fun LinkLabel(text: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = Brand.accent, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Title row with a status pill: always clear whether an interval is running. */
@Composable
private fun Header(state: FastingState?, now: Long, onTap: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Filled.Timer, null, tint = Brand.areaStats, modifier = Modifier.size(20.dp))
        Text("Intervallfasten", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Brand.areaStats, modifier = Modifier.weight(1f))
        when {
            state == null -> StatusPill("Gestoppt", Tok.secondary, running = false)
            state.phase == FastingState.Phase.fasting -> StatusPill(if (state.isOver(now)) "Ziel erreicht" else "Fasten läuft", Brand.areaStats, running = true)
            else -> StatusPill("Essfenster läuft", Brand.accent, running = true)
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color, running: Boolean) {
    val alpha = if (running) {
        val t = rememberInfiniteTransition(label = "pulse")
        t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "pulse").value
    } else 1f
    Row(
        Modifier.clip(CircleShape).background(color.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).alpha(alpha).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color)
    }
}

// ---- States -------------------------------------------------------------------------------------------------------

/** Stopped: no interval running. Start with one tap, start time selectable afterwards. */
@Composable
private fun Idle(now: Long, plan: FastingPlan?, suggested: Long?, expanded: Boolean, goal: Int, begin: (Long) -> Unit) {
    var startMenu by remember { mutableStateOf(false) }
    var goalMenu by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(idleText(now, plan), style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(Brand.areaStats.copy(alpha = 0.85f), Brand.areaStats)))
                        .clickable { startMenu = true }.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text("Fasten starten", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                DropdownMenu(startMenu, onDismissRequest = { startMenu = false }) {
                    if (suggested != null && now - suggested < 20 * HOUR) {
                        DropdownMenuItem({ Text("Seit letzter Mahlzeit (${Fmt.time(suggested)})") }, onClick = { startMenu = false; begin(suggested) })
                    }
                    if (plan != null) {
                        val planStart = plan.lastWindowEnd(now)
                        if (now - planStart < 20 * HOUR) {
                            DropdownMenuItem({ Text("Seit Plan-Beginn (${Fmt.time(planStart)})") }, onClick = { startMenu = false; begin(planStart) })
                        }
                    }
                    DropdownMenuItem({ Text("Jetzt starten") }, onClick = { startMenu = false; begin(System.currentTimeMillis()) })
                }
            }
            Box {
                TextButton(onClick = { goalMenu = true }) {
                    Text("$goal h", color = Brand.areaStats)
                    Icon(Icons.Filled.ArrowDropDown, null, tint = Brand.areaStats)
                }
                DropdownMenu(goalMenu, onDismissRequest = { goalMenu = false }) {
                    for (g in FastingEngine.allowedGoals) {
                        DropdownMenuItem({ Text("$g h") }, onClick = { goalMenu = false; Settings.update { it.copy(fastingGoalHours = g) } })
                    }
                }
            }
        }
        if (expanded && plan != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Schedule, null, tint = Tok.label, modifier = Modifier.size(16.dp))
                Text("Plan: Essfenster ${plan.windowText}, danach Fasten", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun idleText(now: Long, plan: FastingPlan?): String {
    if (plan != null) {
        return if (plan.isEatingWindow(now)) "Es läuft kein Intervall. Laut Plan ist jetzt Essfenster, das Fasten beginnt um ${plan.fastStartText}."
        else "Es läuft kein Intervall. Laut Plan öffnet das Essfenster um ${Fmt.time(plan.nextWindowStart(now))}."
    }
    return "Es läuft kein Intervall. Starte das Fasten, sobald du fertig gegessen hast. Eine erfasste Mahlzeit beendet es wieder."
}

@Composable
private fun RingCenter(big: String, small: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
        Text(big, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center)
        Text(small, style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
    }
}

@Composable
private fun Fasting(s: FastingState, now: Long, onFinish: () -> Unit, onEditStart: () -> Unit) {
    val over = s.isOver(now)
    val elapsedH = s.elapsed(now) / HOUR.toDouble()
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            CalorieRing(s.progress(now), Modifier.size(112.dp), lineWidth = 12.dp, tint = Brand.areaStats) {
                RingCenter(if (over) "Ziel" else FastingEngine.clock(s.remaining(now)), if (over) "erreicht" else "noch")
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Info("Seit", Fmt.time(s.start))
                Info("Ziel", Fmt.time(s.end))
                Info("Gefastet", FastingEngine.clock(s.elapsed(now)) + " h")
                Info("Etappe", FastingMilestone.stageTitle(elapsedH))
            }
        }
        Milestones(elapsedH)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onFinish, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = if (over) Brand.accent else Brand.areaStats),
            ) {
                Icon(Icons.Filled.Stop, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (over) "Fasten abschliessen" else "Fasten beenden", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            OutlinedButton(onClick = onEditStart, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Icon(Icons.Filled.History, null, modifier = Modifier.size(18.dp), tint = Brand.areaStats)
                Spacer(Modifier.width(4.dp))
                Text("Startzeit", color = Brand.areaStats)
            }
        }
    }
}

/** Stages as orientation: reached ones, hint to the next. */
@Composable
private fun Milestones(elapsed: Double) {
    val reached = FastingMilestone.reached(elapsed)
    val next = FastingMilestone.next(elapsed)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in FastingMilestone.all) {
                val done = m in reached
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(
                        if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                        tint = if (done) Brand.areaStats else Tok.secondary.copy(alpha = 0.5f), modifier = Modifier.size(20.dp),
                    )
                    Text("${m.hours} h", style = MaterialTheme.typography.labelSmall, color = if (done) Tok.label else Tok.secondary)
                }
            }
        }
        val last = reached.lastOrNull()
        if (last != null) {
            Text("${last.title}: ${last.text}", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
        } else if (next != null) {
            Text("Erste Etappe in ${FastingEngine.clock(((next.hours - elapsed) * HOUR).toLong())} h.", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
        }
        Text("Grobe Orientierung, individuell verschieden – keine medizinische Aussage.", style = MaterialTheme.typography.labelSmall, color = Tok.tertiary)
    }
}

@Composable
private fun Eating(s: FastingState, now: Long, onStart: () -> Unit, onStop: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        CalorieRing(s.progress(now), Modifier.size(112.dp), lineWidth = 12.dp, tint = Brand.accent) {
            RingCenter(if (s.isOver(now)) "Zu Ende" else FastingEngine.clock(s.remaining(now)), "Essfenster")
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Info("Offen seit", Fmt.time(s.start))
            Info("Schliesst", Fmt.time(s.end))
            Button(onClick = onStart, colors = ButtonDefaults.buttonColors(containerColor = Brand.areaStats)) {
                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Fasten starten", fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onStop, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("Intervall stoppen", style = MaterialTheme.typography.bodySmall, color = Brand.accent)
            }
        }
    }
}

@Composable
private fun Info(title: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = Tok.secondary, modifier = Modifier.width(64.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
