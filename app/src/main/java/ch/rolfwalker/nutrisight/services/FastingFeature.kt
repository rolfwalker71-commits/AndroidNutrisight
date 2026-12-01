package ch.rolfwalker.nutrisight.services

import android.content.Context
import ch.rolfwalker.nutrisight.capture.MealActions
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.notify.Channels
import ch.rolfwalker.nutrisight.ui.AppLifecycle

/**
 * Wiring of the Today/fasting/notification feature (called once from [SyncHooks.installAll]):
 * notifications are re-planned on every data change, a newly logged meal ends a running fast, and the fasting state
 * is matched at every app start (RootView.bootstrap → FastingService.syncWithRemote/resume on iOS).
 */
object FastingFeature {
    /** Ids of meals known so far: [MealActions.onMealSaved] fires for new and edited meals, iOS only reacts to new ones. */
    private val knownMeals = HashSet<String>()

    fun install(context: Context) {
        val app = context.applicationContext
        Channels.create(app)
        knownMeals += Store.data.meals.map { it.id }
        SyncCoordinator.register { ctx ->
            knownMeals += Store.data.meals.map { it.id }
            Reminders.reschedule(ctx)
            FastingService.resume(ctx)
        }
        MealActions.onMealSaved += { meal ->
            val isNew = knownMeals.add(meal.id)
            if (isNew) FastingService.mealLogged(app, meal.date)
        }
        AppLifecycle.foreground += { ctx -> FastingService.resume(ctx) }
    }
}
