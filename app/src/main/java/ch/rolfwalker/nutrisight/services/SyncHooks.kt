package ch.rolfwalker.nutrisight.services

import android.content.Context

/** Central list of side-effect hooks (one line per feature), so features stay independent. */
object SyncHooks {
    fun installAll(context: Context) {
        // e.g. SyncCoordinator.register { WidgetUpdater.updateAll(it) }
        SyncCoordinator.register {
            ch.rolfwalker.nutrisight.widget.Widgets.updateAll(it)
            ch.rolfwalker.nutrisight.tiles.Tiles.refresh(it)
        }
        ch.rolfwalker.nutrisight.capture.CaptureModule.install()
        FastingFeature.install(context) // reminders, fasting notifications, meal ends fast
    }
}
