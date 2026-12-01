package ch.rolfwalker.nutrisight.services

import android.content.Context

/** Central list of side-effect hooks (one line per feature), so features stay independent. */
object SyncHooks {
    fun installAll(context: Context) {
        // e.g. SyncCoordinator.register { WidgetUpdater.updateAll(it) }
        ch.rolfwalker.nutrisight.health.HealthModule.install(context)   // Health Connect write hook, refresh, worker
        ch.rolfwalker.nutrisight.data.DataModule.install(context)       // auto backup, incoming backup files
    }
}
