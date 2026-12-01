package ch.rolfwalker.nutrisight.services

import android.content.Context
import ch.rolfwalker.nutrisight.core.FastingEngine
import ch.rolfwalker.nutrisight.core.FastingPlan
import ch.rolfwalker.nutrisight.core.FastingRecord
import ch.rolfwalker.nutrisight.core.FastingState
import ch.rolfwalker.nutrisight.core.FastingStore
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store

/**
 * Intermittent fasting actions (FastingService.swift + FastingRemote.swift): change phases, keep the history,
 * drive the ongoing notification ([FastingNotification], the Live Activity on iOS) and the phase/plan notifications
 * ([Reminders]). Everything runs in the app process on the main thread (receivers, tiles, widgets included), so the
 * iOS queue of fasts ended outside the app is not needed: records go straight into the [Store].
 */
object FastingService {
    val state: FastingState? get() = FastingStore.state

    private const val HOUR = FastingEngine.HOUR

    /** Time of the last meal in the past 24 hours (sensible start of the fast), epoch ms. */
    fun suggestedStart(now: Long = System.currentTimeMillis()): Long? =
        Store.data.meals.asSequence().filter { it.date >= now - 24 * HOUR && it.date <= now }.maxOfOrNull { it.date }

    // ---- Transitions ------------------------------------------------------------------------------------------------

    fun start(context: Context, goalHours: Int, at: Long = System.currentTimeMillis()) {
        val s = FastingEngine.begin(minOf(at, System.currentTimeMillis()), goalHours)
        FastingStore.save(s)
        apply(context)
    }

    /** End the fast → the eating window begins. Stores the phase in the history. */
    fun finishFast(context: Context, at: Long = System.currentTimeMillis()) {
        val current = state ?: return
        if (current.phase != FastingState.Phase.fasting) return
        val end = maxOf(at, current.start)
        val (_, eating) = FastingEngine.finishFast(current, end)
        Store.addFastingRecord(FastingRecord(start = current.start, end = end, goalHours = current.goalHours))
        FastingStore.save(eating)
        apply(context)
    }

    /** Switch fasting off: finish a running fast, remove the eating window and the plan notifications. */
    fun stopEverything(context: Context) {
        if (state?.phase == FastingState.Phase.fasting) finishFast(context)
        endEatingWindow(context)
        schedulePlan(context, null)
    }

    fun endEatingWindow(context: Context) {
        FastingStore.save(null)
        apply(context)
    }

    /** Whoever logs a meal while fasting ends the fast with it (only new meals, only with fasting on). */
    fun mealLogged(context: Context, at: Long) {
        if (!Settings.data.fastingEnabled) return
        val current = state ?: return
        if (current.phase != FastingState.Phase.fasting) return
        val now = System.currentTimeMillis()
        // Meal before the start of the fast (logged afterwards): still end the fast, as eating happens now.
        val end = if (at < current.start) now else minOf(at, now)
        finishFast(context, end)
    }

    /** Corrects the start of the running fast (e.g. "I already stopped eating at 19:30"). */
    fun updateStart(context: Context, newStart: Long) {
        val current = state ?: return
        if (current.phase != FastingState.Phase.fasting) return
        FastingStore.save(FastingEngine.begin(minOf(newStart, System.currentTimeMillis()), current.goalHours))
        apply(context)
    }

    /** Adds a past fasting phase. */
    fun addPast(start: Long, end: Long, goalHours: Int) {
        if (end <= start) return
        Store.addFastingRecord(FastingRecord(start = start, end = end, goalHours = goalHours))
    }

    /** Matches the notifications with the stored state at app start; cleans up old eating windows. */
    fun resume(context: Context) {
        val s = state
        if (s != null && s.phase == FastingState.Phase.eating && s.end < System.currentTimeMillis() - 12 * HOUR) {
            FastingStore.save(null)
            Store.changed()
        }
        FastingNotification.sync(context)
    }

    /**
     * Daily notifications matching the eating window plan: opens, closes in 30 minutes, time to fast. The plan itself
     * comes from the settings ([Reminders] reads it on every sync); `null` removes the plan notifications right away.
     */
    fun schedulePlan(context: Context, plan: FastingPlan?) {
        if (plan == null) Reminders.cancelPlan(context) else Reminders.reschedule(context)
    }

    /** Start when idle, otherwise finish the fast (tile / widget toggle). */
    fun toggle(context: Context) {
        if (state?.phase == FastingState.Phase.fasting) finishFast(context)
        else start(context, Settings.data.fastingGoalHours)
    }

    /** Phase notification, ongoing notification and widgets follow the new state. */
    private fun apply(context: Context) {
        val ctx = context.applicationContext
        Reminders.reschedule(ctx)
        FastingNotification.sync(ctx)
        // Widgets and other hooks read FastingStore as well.
        Store.changed()
    }
}
