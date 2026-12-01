package ch.rolfwalker.nutrisight.services

import android.content.Context
import ch.rolfwalker.nutrisight.core.FastingPlan
import ch.rolfwalker.nutrisight.core.FastingState
import ch.rolfwalker.nutrisight.core.FastingStore

/**
 * Intermittent fasting actions (FastingService.swift). CONTRACT STUB – the fasting port replaces the bodies;
 * the signatures are used by Today, Settings, widgets and quick settings tiles and must stay.
 */
object FastingService {
    val state: FastingState? get() = FastingStore.state

    /** Suggested start: end of the last meal today, if any (epoch ms). */
    fun suggestedStart(now: Long = System.currentTimeMillis()): Long? = null

    fun start(context: Context, goalHours: Int, at: Long = System.currentTimeMillis()) {}
    fun finishFast(context: Context, at: Long = System.currentTimeMillis()) {}
    fun stopEverything(context: Context) {}
    fun endEatingWindow(context: Context) {}
    fun updateStart(context: Context, newStart: Long) {}
    fun addPast(start: Long, end: Long, goalHours: Int) {}
    fun resume(context: Context) {}
    /** Called after a meal was saved: ends a running fast (iOS: "Fasten endet bei jeder erfassten Mahlzeit"). */
    fun mealLogged(context: Context, at: Long) {}
    fun schedulePlan(context: Context, plan: FastingPlan?) {}
    /** Start when idle, otherwise finish the fast (tile / widget toggle). */
    fun toggle(context: Context) {}
}
