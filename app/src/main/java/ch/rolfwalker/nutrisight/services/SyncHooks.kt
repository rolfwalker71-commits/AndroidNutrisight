package ch.rolfwalker.nutrisight.services

import android.content.Context

/** Central list of side-effect hooks (one line per feature), so features stay independent. */
object SyncHooks {
    fun installAll(context: Context) {
        // e.g. SyncCoordinator.register { WidgetUpdater.updateAll(it) }
<<<<<<< HEAD
        SyncCoordinator.register {
            ch.rolfwalker.nutrisight.widget.Widgets.updateAll(it)
            ch.rolfwalker.nutrisight.tiles.Tiles.refresh(it)
        }
=======
        ch.rolfwalker.nutrisight.capture.CaptureModule.install()
>>>>>>> worktree-agent-ae4d6d7eced9c169c
    }
}
