package ch.rolfwalker.nutrisight.data

import android.content.Context
import ch.rolfwalker.nutrisight.ui.AppLifecycle

/** Wiring of backup and incoming files (RootView.bootstrap / scenePhase .background → BackupService). */
object DataModule {
    fun install(@Suppress("UNUSED_PARAMETER") context: Context) {
        IncomingBackup.install()
        AppLifecycle.foreground += { AutoBackup.autoBackupIfNeeded(it) }
        AppLifecycle.background += { AutoBackup.refreshBackup(it) }
    }
}
