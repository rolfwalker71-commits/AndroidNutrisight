package ch.rolfwalker.nutrisight.health

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ch.rolfwalker.nutrisight.NutriSightApp
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.services.SyncCoordinator
import ch.rolfwalker.nutrisight.ui.AppLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Wiring of the Health Connect port: write hook, foreground refresh, background worker (HealthBackground.swift). */
object HealthModule {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private const val WORK = "health-refresh"

    fun install(context: Context) {
        SyncCoordinator.register { ctx ->
            HealthWriter.hook(ctx)
            scheduleBackground(ctx)
        }
        AppLifecycle.foreground += { ctx ->
            if (Settings.data.healthReadEnabled && HealthSync.isAvailable(ctx)) {
                scope.launch { runCatching { HealthSync.refreshToday(ctx.applicationContext) } }
            }
        }
    }

    /** Hourly background refresh while reading is on (HealthKit background delivery on iOS). */
    fun scheduleBackground(context: Context) {
        val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        val on = Settings.data.healthReadEnabled
        if (on == scheduled) return
        scheduled = on
        if (on) {
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<HealthRefreshWorker>(1, TimeUnit.HOURS).build())
        } else {
            wm.cancelUniqueWork(WORK)
        }
    }

    private var scheduled: Boolean? = null
}

/** Background refresh: new weights of the last 14 days and today's values, then widgets etc. via SyncCoordinator. */
class HealthRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        withContext(Dispatchers.Main) { NutriSightApp.ensureInit(ctx) }
        if (!Settings.data.healthReadEnabled || !HealthSync.isAvailable(ctx)) return Result.success()
        runCatching {
            HealthSync.importWeights(ctx, 14)
            HealthSync.refreshToday(ctx)
        }
        withContext(Dispatchers.Main) { SyncCoordinator.run(ctx) }
        return Result.success()
    }
}
