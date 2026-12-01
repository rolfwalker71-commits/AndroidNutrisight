package ch.rolfwalker.nutrisight.widget

import androidx.compose.ui.graphics.Color
import ch.rolfwalker.nutrisight.core.DayStatus
import ch.rolfwalker.nutrisight.core.FastingMilestone
import ch.rolfwalker.nutrisight.core.FastingState
import ch.rolfwalker.nutrisight.core.FastingStore
import ch.rolfwalker.nutrisight.core.Lang
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import java.time.LocalDate
import java.time.format.TextStyle

/*
 * Widget data (DaySnapshot.swift / SnapshotService.refresh on iOS). On Android the widgets run in the app process,
 * so they read DayStatus, Store and FastingStore directly instead of an App Group snapshot.
 */

internal data class DayPoint(val date: LocalDate, val calories: Double) {
    /** Narrow weekday ("M", "D" …) like `.weekday(.narrow)`. */
    val narrow: String get() = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Lang.locale)
}

internal data class WidgetDay(val status: DayStatus, val week: List<DayPoint>) {
    val s get() = status

    companion object {
        fun load(today: LocalDate = LocalDate.now()): WidgetDay {
            val status = DayStatus.of(today)
            // Journal.dailyTotals(days: 7): the last seven days including today.
            val week = (6 downTo 0).map { back ->
                val d = today.minusDays(back.toLong())
                DayPoint(d, Store.totals(d).calories)
            }
            return WidgetDay(status, week)
        }
    }
}

/** Look of a fasting phase (FastingLook in FastingLiveActivity.swift). */
internal data class FastingLook(val phase: FastingState.Phase) {
    val isFasting get() = phase == FastingState.Phase.fasting
    /** Light tones, readable on the dark lock screen. */
    val tint: Color get() = if (isFasting) Color(0xFFBDA8FF) else Color(0xFF5CE69E)
    val icon: Int get() = if (isFasting) ch.rolfwalker.nutrisight.R.drawable.ic_widget_timer else ch.rolfwalker.nutrisight.R.drawable.ic_widget_fork
    val title: String get() = if (isFasting) "Fastenphase" else "Essfenster"
    /** Stage (while fasting) or «Essfenster». */
    fun stage(start: Long, at: Long): String =
        if (isFasting) FastingMilestone.stageTitle(maxOf(0L, at - start) / 3_600_000.0) else title
    val untilText: String get() = if (isFasting) "bis zum Ziel" else "bis es schliesst"
}

internal data class WidgetFasting(val state: FastingState?, val goalHours: Int, val now: Long) {
    companion object {
        fun load(now: Long = System.currentTimeMillis()) =
            WidgetFasting(FastingStore.state, Settings.data.fastingGoalHours, now)
    }
}
