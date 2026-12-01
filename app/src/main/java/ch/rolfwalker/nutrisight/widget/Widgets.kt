package ch.rolfwalker.nutrisight.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import ch.rolfwalker.nutrisight.NutriSightApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/*
 * Widgets (port of NutriSightWidgetBundle: TodayWidget, WaterWidget, FastingWidget).
 * iOS: one widget kind per topic with several families. Android: the home screen widgets are resizable and switch
 * between the small / medium / large layouts by size; the lock screen accessories (circular, rectangular) are
 * own widgets with the "keyguard" category (Android 16+ lock screen, and home screen everywhere).
 * accessoryInline has no Android counterpart. The fasting Live Activity is the fasting notification (fasting module).
 */

internal enum class WidgetKind { TODAY, TODAY_LOCK_RECT, TODAY_LOCK_CIRCLE, WATER, WATER_LOCK_CIRCLE, FASTING, FASTING_LOCK_RECT, FASTING_LOCK_CIRCLE }

// Each kind has its own GlanceAppWidget class: Glance finds the placed widgets of a kind by that class.
class TodayWidget : NutriWidget(WidgetKind.TODAY)
class TodayLockRectWidget : NutriWidget(WidgetKind.TODAY_LOCK_RECT)
class TodayLockCircleWidget : NutriWidget(WidgetKind.TODAY_LOCK_CIRCLE)
class WaterWidget : NutriWidget(WidgetKind.WATER)
class WaterLockCircleWidget : NutriWidget(WidgetKind.WATER_LOCK_CIRCLE)
class FastingWidget : NutriWidget(WidgetKind.FASTING)
class FastingLockRectWidget : NutriWidget(WidgetKind.FASTING_LOCK_RECT)
class FastingLockCircleWidget : NutriWidget(WidgetKind.FASTING_LOCK_CIRCLE)

/** Receivers make sure the app's stores are loaded before Glance renders. */
abstract class NutriWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NutriSightApp.ensureInit(context)
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        Widgets.scheduleTick(context)
    }
}

class TodayWidgetReceiver : NutriWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TodayWidget() }
class TodayLockRectWidgetReceiver : NutriWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TodayLockRectWidget() }
class TodayLockCircleWidgetReceiver : NutriWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TodayLockCircleWidget() }
class WaterWidgetReceiver : NutriWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WaterWidget() }
class WaterLockCircleWidgetReceiver : NutriWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WaterLockCircleWidget() }
class FastingWidgetReceiver : NutriWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = FastingWidget() }
class FastingLockRectWidgetReceiver : NutriWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = FastingLockRectWidget() }
class FastingLockCircleWidgetReceiver : NutriWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = FastingLockCircleWidget() }

open class NutriWidget internal constructor(private val kind: WidgetKind) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    private val isLock get() = kind in setOf(WidgetKind.TODAY_LOCK_RECT, WidgetKind.TODAY_LOCK_CIRCLE, WidgetKind.WATER_LOCK_CIRCLE, WidgetKind.FASTING_LOCK_RECT, WidgetKind.FASTING_LOCK_CIRCLE)
    private val isCircle get() = kind in setOf(WidgetKind.TODAY_LOCK_CIRCLE, WidgetKind.WATER_LOCK_CIRCLE, WidgetKind.FASTING_LOCK_CIRCLE)
    private val isFasting get() = kind in setOf(WidgetKind.FASTING, WidgetKind.FASTING_LOCK_RECT, WidgetKind.FASTING_LOCK_CIRCLE)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        NutriSightApp.ensureInit(context)
        provideContent {
            // Read inside the composition: Widgets.refresh bumps the tick, Store changes recompose by themselves.
            Widgets.tick.intValue
            val fasting = if (isFasting) WidgetFasting.load() else null
            val day = if (isFasting) null else WidgetDay.load()
            // widgetURL: today / fasting. The idle fasting widget starts the fast directly (iOS opens the app there).
            val tap: Action = when {
                fasting != null && fasting.state == null -> actionRunCallback<StartFastAction>()
                fasting != null -> actionStartActivity(QuickActions.openIntent(context, "nutrisight://fasting"))
                else -> actionStartActivity(QuickActions.openIntent(context, "nutrisight://today"))
            }
            Box(
                GlanceModifier.fillMaxSize().appWidgetBackground()
                    .background(if (isLock) LockBackground else WBackground)
                    .cornerRadius(if (isCircle) 200.dp else 20.dp)
                    .clickable(tap),
            ) {
                when (kind) {
                    WidgetKind.TODAY -> TodayHome(day!!)
                    WidgetKind.TODAY_LOCK_RECT -> TodayLockRect(day!!)
                    WidgetKind.TODAY_LOCK_CIRCLE -> TodayLockCircle(day!!)
                    WidgetKind.WATER -> WaterHome(day!!)
                    WidgetKind.WATER_LOCK_CIRCLE -> WaterLockCircle(day!!)
                    WidgetKind.FASTING -> FastingHome(fasting!!)
                    WidgetKind.FASTING_LOCK_RECT -> FastingLockRect(fasting!!)
                    WidgetKind.FASTING_LOCK_CIRCLE -> FastingLockCircle(fasting!!)
                }
            }
        }
    }
}

object Widgets {
    internal const val ACTION_TICK = "ch.rolfwalker.nutrisight.widget.TICK"

    /** Bumped on every refresh so running Glance sessions recompose with the current time and data. */
    internal val tick = mutableIntStateOf(0)
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun all(): List<NutriWidget> = listOf(
        TodayWidget(), TodayLockRectWidget(), TodayLockCircleWidget(), WaterWidget(), WaterLockCircleWidget(),
        FastingWidget(), FastingLockRectWidget(), FastingLockCircleWidget(),
    )

    /** Refreshes every placed widget (SyncCoordinator hook after every data change, actions, tick). */
    fun updateAll(context: Context) {
        val ctx = context.applicationContext
        scope.launch { refresh(ctx) }
    }

    internal suspend fun refresh(ctx: Context) {
        NutriSightApp.ensureInit(ctx)
        WidgetArt.clear()
        Snapshot.withMutableSnapshot { tick.intValue++ }
        all().forEach { runCatching { it.updateAll(ctx) } }
        runCatching { scheduleNext(ctx) }
    }

    /** (Re)schedules the next refresh without redrawing now. */
    internal fun scheduleTick(context: Context) {
        val ctx = context.applicationContext
        scope.launch { runCatching { NutriSightApp.ensureInit(ctx); scheduleNext(ctx) } }
    }

    /**
     * Like the iOS timelines: the day widgets reload every 15 minutes (activity bonus from Health Connect) and just
     * after midnight; fasting widgets show the remaining time as hh:mm, so while a phase runs they tick every
     * minute (and at the phase end). RTC alarms don't wake the device; widgets aren't visible while it sleeps.
     */
    private suspend fun scheduleNext(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx, 0, Intent(ctx, WidgetTickReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val manager = GlanceAppWidgetManager(ctx)
        val placed = all().filter { w -> runCatching { manager.getGlanceIds(w.javaClass).isNotEmpty() }.getOrDefault(false) }
        if (placed.isEmpty()) {
            am.cancel(pi)
            return
        }
        val now = System.currentTimeMillis()
        val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 30_000
        var next = minOf(midnight, now + 15 * 60_000)
        val fastingPlaced = placed.any { it is FastingWidget || it is FastingLockRectWidget || it is FastingLockCircleWidget }
        val state = WidgetFasting.load(now).state
        if (fastingPlaced && state != null) {
            val nextMinute = (now / 60_000 + 1) * 60_000 + 1_000
            next = minOf(next, nextMinute)
            if (state.end > now) next = minOf(next, state.end + 1_000)
        }
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExact(AlarmManager.RTC, next, pi) else am.set(AlarmManager.RTC, next, pi)
        }.onFailure { am.set(AlarmManager.RTC, next, pi) }
    }
}

/** Minute / quarter-hour / midnight tick, time and time zone changes, reboot, app update: refresh all widgets. */
class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        NutriSightApp.ensureInit(ctx)
        val pending = goAsync()
        Widgets.scope.launch {
            try {
                Widgets.refresh(ctx)
            } finally {
                pending.finish()
            }
        }
    }
}
