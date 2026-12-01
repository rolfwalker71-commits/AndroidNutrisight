package ch.rolfwalker.nutrisight.services

import android.content.Context

/**
 * Every data change (Store/Settings, debounced) and every app start runs through here: widgets, reminders,
 * fasting notification, Health Connect write, auto backup. Register side effects in [hooks]
 * (each feature module adds itself in [install]).
 */
object SyncCoordinator {
    private val hooks = mutableListOf<(Context) -> Unit>()

    fun register(hook: (Context) -> Unit) { hooks += hook }

    /** Called once at app start (NutriSightApp.ensureInit). Feature modules add their hooks here. */
    fun install(context: Context) {
        // Hooks are added by the feature modules (widgets, reminders, fasting, health, backup).
        SyncHooks.installAll(context)
    }

    fun run(context: Context) {
        val ctx = context.applicationContext
        for (h in hooks) runCatching { h(ctx) }
    }
}
