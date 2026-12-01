package ch.rolfwalker.nutrisight

import android.app.Application
import android.content.Context
import ch.rolfwalker.nutrisight.core.FastingStore
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.services.SyncCoordinator

class NutriSightApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ensureInit(this)
    }

    companion object {
        @Volatile private var initialised = false
        lateinit var context: Context
            private set

        /** Idempotent – widgets and receivers may run before any activity. */
        fun ensureInit(ctx: Context) {
            if (initialised) return
            synchronized(this) {
                if (initialised) return
                context = ctx.applicationContext
                Settings.init(context)
                Store.init(context)
                FastingStore.init(context)
                Store.onChange = { SyncCoordinator.run(context) }
                Settings.onChange = { SyncCoordinator.run(context) }
                SyncCoordinator.install(context)
                initialised = true
            }
        }
    }
}
