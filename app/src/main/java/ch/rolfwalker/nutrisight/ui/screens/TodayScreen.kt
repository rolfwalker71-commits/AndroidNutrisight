package ch.rolfwalker.nutrisight.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.CalorieRing
import ch.rolfwalker.nutrisight.ui.Screen
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.dayTitle
import ch.rolfwalker.nutrisight.ui.screens.today.DayContent
import java.time.LocalDate

/** «Heute» (TodayView.swift): week strip to switch the day, then the cards of the selected day. */
@Composable
fun TodayScreen() {
    var epochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val date = LocalDate.ofEpochDay(epochDay)
    val isToday = date == LocalDate.now()
    Screen(
        dayTitle(date),
        actions = { if (!isToday) TextButton(onClick = { epochDay = LocalDate.now().toEpochDay() }) { Text("Heute", color = Brand.accent) } },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { WeekStrip(date) { epochDay = it.toEpochDay() } }
            item { DayContent(date) }
        }
    }
}

/** The last 14 days with a small calorie ring each (WeekStrip). */
@Composable
private fun WeekStrip(selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val days = (0 until 14).map { today.minusDays((13 - it).toLong()) }
    val kcal = Store.meals(days.first(), today.plusDays(1)).groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.totals.calories } }
    val goal = maxOf(Settings.goals.calories, 1.0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = days.lastIndex)
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
        items(days, key = { it.toEpochDay() }) { day ->
            val isSelected = day == selected
            val bg = if (isSelected) Brush.verticalGradient(listOf(Brand.accentLight, Brand.accent)) else Brush.verticalGradient(listOf(Tok.card, Tok.card))
            Column(
                Modifier.width(52.dp).clip(RoundedCornerShape(18.dp)).background(bg).clickable { onSelect(day) }
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(Fmt.weekdayShort(day), style = MaterialTheme.typography.labelSmall, color = if (isSelected) Color.White else Tok.secondary)
                Box(contentAlignment = Alignment.Center) {
                    CalorieRing((kcal[day] ?: 0.0) / goal, Modifier.size(34.dp), lineWidth = 4.dp, tint = if (isSelected) Color.White else null)
                    Text("${day.dayOfMonth}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = if (isSelected) Color.White else Tok.label)
                }
            }
        }
    }
}
