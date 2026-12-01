package ch.rolfwalker.nutrisight.widget

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

/**
 * Invisible trampoline for the app shortcuts that act without opening the app (NutriSightShortcuts on iOS:
 * AddWaterIntent, StartFastingIntent, EndFastingAppIntent). Performs the action, shows the intent's dialog
 * text as a toast and finishes.
 */
class ShortcutActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val message = when (intent?.action) {
            ACTION_WATER -> {
                QuickActions.addWater(this)
                "250 ml Wasser erfasst."
            }
            ACTION_FAST_START -> QuickActions.startFast(this)
            ACTION_FAST_END -> QuickActions.endFast(this)
            else -> null
        }
        if (message != null) Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    companion object {
        const val ACTION_WATER = "ch.rolfwalker.nutrisight.action.ADD_WATER"
        const val ACTION_FAST_START = "ch.rolfwalker.nutrisight.action.START_FAST"
        const val ACTION_FAST_END = "ch.rolfwalker.nutrisight.action.END_FAST"
    }
}
