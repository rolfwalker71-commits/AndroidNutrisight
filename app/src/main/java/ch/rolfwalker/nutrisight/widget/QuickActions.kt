package ch.rolfwalker.nutrisight.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import ch.rolfwalker.nutrisight.NutriSightApp
import ch.rolfwalker.nutrisight.capture.MealActions
import ch.rolfwalker.nutrisight.core.FastingEngine
import ch.rolfwalker.nutrisight.core.FastingState
import ch.rolfwalker.nutrisight.core.FastingStore
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.services.FastingService
import ch.rolfwalker.nutrisight.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Actions shared by widgets, quick settings tiles and app shortcuts (AddWaterIntent, StartFastingIntent,
 * EndFastingAppIntent, ToggleFastingIntent, OpenCaptureIntent on iOS). Store changes run on the main thread;
 * widgets and tiles are refreshed by the SyncCoordinator hook afterwards, plus an explicit refresh here.
 */
object QuickActions {
    const val WATER_ML = 250.0

    /** AddWaterIntent(amount: 250). Must be called on the main thread. */
    fun addWater(context: Context, ml: Double = WATER_ML) {
        NutriSightApp.ensureInit(context)
        MealActions.addWater(ml)
        Widgets.updateAll(context)
    }

    /**
     * StartFastingIntent: starts a fast with the set goal. Returns the dialog text of the iOS intent.
     * Must be called on the main thread.
     */
    fun startFast(context: Context): String {
        NutriSightApp.ensureInit(context)
        val goal = Settings.data.fastingGoalHours
        FastingService.start(context, goal)
        Widgets.updateAll(context)
        return "Fasten gestartet: $goal Stunden."
    }

    /** EndFastingAppIntent: finishes a running fast. Returns the dialog text. Must be called on the main thread. */
    fun endFast(context: Context): String {
        NutriSightApp.ensureInit(context)
        val state = FastingStore.state
        if (state == null || state.phase != FastingState.Phase.fasting) return "Es läuft gerade kein Fasten."
        val now = System.currentTimeMillis()
        FastingService.finishFast(context, now)
        Widgets.updateAll(context)
        return "Fasten beendet nach ${FastingEngine.durationText(state.elapsed(now))}."
    }

    /** ToggleFastingIntent / tile: start when not fasting, otherwise finish the fast. Must be called on the main thread. */
    fun toggleFast(context: Context) {
        NutriSightApp.ensureInit(context)
        FastingService.toggle(context)
        Widgets.updateAll(context)
    }

    val isFasting: Boolean get() = FastingStore.state?.phase == FastingState.Phase.fasting

    /** Deep link into the app (nutrisight://capture/barcode, nutrisight://today …). */
    fun openIntent(context: Context, link: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(link), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Runs [block] on the main thread (Glance action callbacks run in the background). */
    internal suspend fun <T> onMain(block: () -> T): T = withContext(Dispatchers.Main) { block() }
}
