package ch.rolfwalker.nutrisight.services

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ch.rolfwalker.nutrisight.R
import ch.rolfwalker.nutrisight.core.FastingEngine
import ch.rolfwalker.nutrisight.core.FastingMilestone
import ch.rolfwalker.nutrisight.core.FastingState
import ch.rolfwalker.nutrisight.core.FastingStore
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.notify.Channels
import ch.rolfwalker.nutrisight.notify.FastingLiveReceiver
import ch.rolfwalker.nutrisight.notify.openLinkIntent

/**
 * Ongoing notification of the running fast or eating window – port of FastingLiveActivity.swift (Lock Screen /
 * Dynamic Island). Android 16+: promoted "Live Update" with ProgressStyle (milestones as points on the bar, status bar
 * chip with the countdown). Shows the stage title, remaining time as running countdown, start → end and «Beenden»
 * while fasting. Refreshed every few minutes and at each milestone while the device is awake; removed when the
 * eating window is over or fasting is stopped.
 */
object FastingNotification {
    private const val TAG = "FastingNotification"
    const val ID = 500
    const val ACTION_TICK = "ch.rolfwalker.nutrisight.FASTING_TICK"
    const val ACTION_END = "ch.rolfwalker.nutrisight.FASTING_END"
    private const val TICK_MS = 5 * 60_000L
    private val fastingTint = 0xFF805EF2.toInt()   // Theme.areaStats
    private val eatingTint = 0xFF1FB878.toInt()    // Theme.accent

    /** Shows, updates or removes the notification to match [FastingStore.state]. Idempotent, main thread. */
    fun sync(context: Context) {
        val ctx = context.applicationContext
        val now = System.currentTimeMillis()
        val s = FastingStore.state
        val visible = s != null && !(s.phase == FastingState.Phase.eating && s.isOver(now)) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        if (!visible) {
            cancelTick(ctx)
            NotificationManagerCompat.from(ctx).cancel(ID)
            return
        }
        Channels.create(ctx)
        runCatching { post(ctx, s!!, now) }.onFailure { Log.w(TAG, "post", it) }
        scheduleTick(ctx, s!!, now)
    }

    /** From [FastingLiveReceiver]. */
    fun handle(context: Context, action: String?) {
        when (action) {
            ACTION_END -> FastingService.finishFast(context)
            else -> sync(context)
        }
    }

    private fun post(ctx: Context, s: FastingState, now: Long) {
        val fasting = s.phase == FastingState.Phase.fasting
        val over = s.isOver(now)
        val tint = if (fasting) fastingTint else eatingTint
        val elapsedHours = s.elapsed(now) / 3_600_000.0
        val title = if (fasting) FastingMilestone.stageTitle(elapsedHours) else "Essfenster"
        val line = "${Fmt.time(s.start)} → ${Fmt.time(s.end)} · ${s.goalHours}:${24 - s.goalHours}"
        val detail = if (fasting) {
            val reached = FastingMilestone.reached(elapsedHours).lastOrNull()
            val next = FastingMilestone.next(elapsedHours)
            when {
                over -> "Fastenziel erreicht. ${s.goalHours} Stunden sind geschafft."
                reached != null -> "${reached.title}: ${reached.text}"
                next != null -> "Erste Etappe in ${FastingEngine.clock(next.hours * FastingEngine.HOUR - s.elapsed(now))} h."
                else -> null
            }
        } else "Offen seit ${Fmt.time(s.start)}, schliesst um ${Fmt.time(s.end)}."

        val totalMin = ((s.end - s.start) / 60_000L).toInt().coerceAtLeast(1)
        val elapsedMin = ((now - s.start) / 60_000L).toInt().coerceIn(0, totalMin)
        val progress = NotificationCompat.ProgressStyle()
            .setProgressSegments(listOf(NotificationCompat.ProgressStyle.Segment(totalMin).setColor(tint)))
            .setProgress(elapsedMin)
            .setStyledByProgress(true)
        if (fasting) {
            // Milestones as points on the bar.
            val points = FastingMilestone.all.map { it.hours * 60 }.filter { it in 1 until totalMin }
                .map { NotificationCompat.ProgressStyle.Point(it).setColor(tint) }
            if (points.isNotEmpty()) progress.setProgressPoints(points)
        }

        val b = NotificationCompat.Builder(ctx, Channels.LIVE)
            .setSmallIcon(R.drawable.ic_stat_nutrisight)
            .setContentTitle(title)
            .setContentText(line)
            .setSubText(if (fasting) (if (over) "Ziel erreicht" else "bis zum Ziel") else "bis es schliesst")
            .setColor(tint)
            .setContentIntent(openLinkIntent(ctx, "nutrisight://fasting", ID))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setRequestPromotedOngoing(true)
            .setStyle(progress)
        if (over) {
            // Goal reached: count up the time fasted so far (iOS: relative time since the start).
            b.setWhen(s.start).setChronometerCountDown(false)
        } else {
            b.setWhen(s.end).setChronometerCountDown(true)
        }
        if (detail != null) b.setContentText("$line\n$detail")
        if (fasting) b.addAction(0, "Beenden", liveIntent(ctx, ACTION_END))
        NotificationManagerCompat.from(ctx).notify(ID, b.build())
    }

    private fun scheduleTick(ctx: Context, s: FastingState, now: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        var next = now + TICK_MS
        if (s.phase == FastingState.Phase.fasting) {
            FastingMilestone.next(s.elapsed(now) / 3_600_000.0)?.let { next = minOf(next, s.start + it.hours * FastingEngine.HOUR + 1_000) }
        }
        if (s.end > now) next = minOf(next, s.end + 1_000)
        // Non-waking: refreshes only while the device is awake (when nobody looks, no update is needed).
        am.set(AlarmManager.RTC, next, liveIntent(ctx, ACTION_TICK))
    }

    private fun cancelTick(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(liveIntent(ctx, ACTION_TICK))
    }

    private fun liveIntent(ctx: Context, action: String): PendingIntent {
        val i = Intent(ctx, FastingLiveReceiver::class.java).setAction(action)
        val code = if (action == ACTION_END) ID + 1 else ID + 2
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
