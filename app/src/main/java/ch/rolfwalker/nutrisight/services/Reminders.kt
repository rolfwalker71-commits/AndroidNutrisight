package ch.rolfwalker.nutrisight.services

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ch.rolfwalker.nutrisight.R
import ch.rolfwalker.nutrisight.core.Days
import ch.rolfwalker.nutrisight.core.FastingPlan
import ch.rolfwalker.nutrisight.core.FastingState
import ch.rolfwalker.nutrisight.core.FastingStore
import ch.rolfwalker.nutrisight.core.MealType
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.notify.Channels
import ch.rolfwalker.nutrisight.notify.ReminderReceiver
import ch.rolfwalker.nutrisight.notify.openLinkIntent
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Local notifications (ReminderScheduler.swift + the notification part of FastingService.swift):
 * - meal reminders from `Settings.data.reminders`, daily (tap → capture photo),
 * - weekly report on Sunday 18:00 when `weeklyReportEnabled` (tap → statistics),
 * - eating window plan: opens, closes in 30 minutes, time to fast (daily),
 * - end of the current fasting phase / eating window.
 *
 * iOS hands repeating calendar triggers to the system. Android has no notification scheduler: each notification is
 * one exact AlarmManager alarm for its next occurrence; [ReminderReceiver] posts it (checking that it is still wanted)
 * and calls [reschedule] for the next one. [reschedule] is cheap and idempotent and runs on every Settings/Store change
 * (SyncCoordinator), app start and boot.
 */
object Reminders {
    private const val TAG = "Reminders"
    const val ACTION = "ch.rolfwalker.nutrisight.REMIND"
    const val EXTRA_KIND = "kind"
    const val EXTRA_END = "end"
    const val EXTRA_PHASE = "phase"

    const val KIND_REPORT = "report"
    const val KIND_PLAN_OPEN = "plan-open"
    const val KIND_PLAN_CLOSING = "plan-closing"
    const val KIND_PLAN_FAST = "plan-fast"
    const val KIND_PHASE = "phase"
    private const val MEAL_PREFIX = "meal-"

    private const val PERMISSION_REQUEST = 4711

    /** Notifications are allowed (POST_NOTIFICATIONS granted and not switched off for the app). */
    fun isAuthorized(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Asks for POST_NOTIFICATIONS (Android 13+) when not granted yet (ReminderScheduler.requestAuthorization). */
    fun requestPermission(activity: Activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), PERMISSION_REQUEST)
    }

    /** Plans all notifications anew. Main thread (reads Settings and FastingStore). */
    fun reschedule(context: Context) {
        val ctx = context.applicationContext
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        Channels.create(ctx)
        val authorized = isAuthorized(ctx)
        val s = Settings.data
        val now = System.currentTimeMillis()

        // Meal reminders
        for (type in MealType.entries) {
            val r = s.reminders.firstOrNull { it.mealType == type && it.enabled }
            val kind = MEAL_PREFIX + type.name
            if (authorized && r != null) set(ctx, am, kind, nextDaily(r.hour * 60 + r.minute, now)) else cancel(ctx, am, kind)
        }

        // Weekly report, Sunday 18:00
        if (authorized && s.weeklyReportEnabled) set(ctx, am, KIND_REPORT, nextSunday18(now)) else cancel(ctx, am, KIND_REPORT)

        // Eating window plan
        val plan = planIfEnabled()
        if (authorized && plan != null) {
            set(ctx, am, KIND_PLAN_OPEN, nextDaily(plan.windowStartMinutes, now))
            set(ctx, am, KIND_PLAN_CLOSING, nextDaily((plan.windowEndMinutes - 30 + 1440) % 1440, now))
            set(ctx, am, KIND_PLAN_FAST, nextDaily(plan.windowEndMinutes, now))
        } else cancelPlan(ctx)

        // End of the current phase
        val state = FastingStore.state
        if (authorized && state != null && state.end > now) {
            set(ctx, am, KIND_PHASE, state.end) { it.putExtra(EXTRA_END, state.end).putExtra(EXTRA_PHASE, state.phase.name) }
        } else cancel(ctx, am, KIND_PHASE)
    }

    fun cancelPlan(context: Context) {
        val ctx = context.applicationContext
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        for (k in listOf(KIND_PLAN_OPEN, KIND_PLAN_CLOSING, KIND_PLAN_FAST)) cancel(ctx, am, k)
    }

    private fun planIfEnabled(): FastingPlan? {
        val s = Settings.data
        return if (s.fastingEnabled && s.fastingWindowEnabled) FastingPlan.fromSettings(s) else null
    }

    // ---- Posting (from ReminderReceiver) ----------------------------------------------------------------------------

    /** A notification is due: post it if it is still wanted, then plan the next one. */
    fun fire(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val kind = intent.getStringExtra(EXTRA_KIND) ?: return
        runCatching { post(ctx, kind, intent) }.onFailure { Log.w(TAG, "post $kind", it) }
        reschedule(ctx)
    }

    private fun post(ctx: Context, kind: String, intent: Intent) {
        if (!isAuthorized(ctx)) return
        val s = Settings.data
        val b: NotificationCompat.Builder = when {
            kind.startsWith(MEAL_PREFIX) -> {
                val type = MealType.of(kind.removePrefix(MEAL_PREFIX))
                if (s.reminders.none { it.mealType == type && it.enabled }) return
                builder(ctx, Channels.REMINDERS, type.label, mealBody(type))
                    .setContentIntent(openLinkIntent(ctx, "nutrisight://capture/photo", requestCode(kind)))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
            }
            kind == KIND_REPORT -> {
                if (!s.weeklyReportEnabled) return
                builder(ctx, Channels.REPORT, "Dein Wochenbericht ist bereit", "Schau dir an, wie die Woche war: Kalorien, Protein, Gewicht und mehr.")
                    .setContentIntent(openLinkIntent(ctx, "nutrisight://stats", requestCode(kind)))
            }
            kind == KIND_PLAN_OPEN || kind == KIND_PLAN_CLOSING || kind == KIND_PLAN_FAST -> {
                val plan = planIfEnabled() ?: return
                val (title, body) = when (kind) {
                    KIND_PLAN_OPEN -> "Essfenster ist offen" to "Bis ${plan.fastStartText} darfst du essen."
                    KIND_PLAN_CLOSING -> "Essfenster schliesst in 30 Minuten" to "Iss in Ruhe fertig, danach beginnt das Fasten."
                    else -> "Zeit zu fasten" to "Das Essfenster ist zu Ende. Starte das Fasten mit einem Tipp in NutriSight."
                }
                builder(ctx, Channels.FASTING, title, body)
                    .setContentIntent(openLinkIntent(ctx, "nutrisight://fasting", requestCode(kind)))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
            }
            kind == KIND_PHASE -> {
                val state = FastingStore.state ?: return
                // Only if the phase this alarm was planned for is still the current one.
                if (state.end != intent.getLongExtra(EXTRA_END, -1) || state.phase.name != intent.getStringExtra(EXTRA_PHASE)) return
                val (title, body) = when (state.phase) {
                    FastingState.Phase.fasting -> "Fastenziel erreicht" to "${state.goalHours} Stunden sind geschafft. Du kannst jetzt essen."
                    FastingState.Phase.eating -> "Essfenster schliesst" to "Das Essfenster ist zu Ende. Zeit, das Fasten zu starten."
                }
                builder(ctx, Channels.FASTING, title, body)
                    .setContentIntent(openLinkIntent(ctx, "nutrisight://fasting", requestCode(kind)))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
            }
            else -> return
        }
        NotificationManagerCompat.from(ctx).notify(requestCode(kind), b.build())
        // The ongoing notification changes at the end of a phase ("Ziel erreicht", window over).
        if (kind == KIND_PHASE) FastingNotification.sync(ctx)
    }

    private fun builder(ctx: Context, channel: String, title: String, body: String) =
        NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_nutrisight)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setColor(0xFF1FB878.toInt())
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)

    private fun mealBody(type: MealType) = when (type) {
        MealType.breakfast -> "Guten Morgen – halte dein Frühstück kurz mit einem Foto fest."
        MealType.lunch -> "Zeit fürs Mittagessen. Ein Foto genügt zum Erfassen."
        MealType.dinner -> "Guten Appetit! Erfasse dein Abendessen mit einem Foto."
        MealType.snack -> "Etwas Kleines gegessen? Erfasse es kurz."
    }

    // ---- Alarms -----------------------------------------------------------------------------------------------------

    /** Next time of day (minutes since midnight) after [now]. */
    private fun nextDaily(minutes: Int, now: Long): Long {
        val today = Days.of(now)
        val t = Days.at(today, (minutes / 60) % 24, minutes % 60)
        return if (t > now) t else Days.at(today.plusDays(1), (minutes / 60) % 24, minutes % 60)
    }

    private fun nextSunday18(now: Long): Long {
        val today: LocalDate = Days.of(now)
        val sunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        val t = Days.at(sunday, 18, 0)
        return if (t > now) t else Days.at(sunday.plusWeeks(1), 18, 0)
    }

    private fun requestCode(kind: String): Int = when {
        kind.startsWith(MEAL_PREFIX) -> 100 + MealType.of(kind.removePrefix(MEAL_PREFIX)).ordinal
        kind == KIND_REPORT -> 200
        kind == KIND_PLAN_OPEN -> 300
        kind == KIND_PLAN_CLOSING -> 301
        kind == KIND_PLAN_FAST -> 302
        else -> 400
    }

    private fun pending(ctx: Context, kind: String, extras: (Intent) -> Intent = { it }): PendingIntent {
        val i = extras(Intent(ctx, ReminderReceiver::class.java).setAction(ACTION).putExtra(EXTRA_KIND, kind))
        return PendingIntent.getBroadcast(ctx, requestCode(kind), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun set(ctx: Context, am: AlarmManager, kind: String, at: Long, extras: (Intent) -> Intent = { it }) {
        runCatching { setExact(am, at, pending(ctx, kind, extras)) }.onFailure { Log.w(TAG, "schedule $kind", it) }
    }

    private fun cancel(ctx: Context, am: AlarmManager, kind: String) = am.cancel(pending(ctx, kind))

    internal fun setExact(am: AlarmManager, at: Long, pi: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}
