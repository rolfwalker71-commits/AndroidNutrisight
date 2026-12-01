package ch.rolfwalker.nutrisight.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback

/** «+ 250 ml» button of the water widget (Button(intent: AddWaterIntent(amount: 250))). */
class AddWaterAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        QuickActions.onMain { QuickActions.addWater(context) }
        Widgets.refresh(context.applicationContext)
    }
}

/** «Fasten beenden» button of the fasting widget (EndFastingIntent). */
class EndFastAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        QuickActions.onMain { QuickActions.endFast(context) }
        Widgets.refresh(context.applicationContext)
    }
}

/** Idle fasting widget: «Fasten starten» starts the fast with the set goal. */
class StartFastAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        QuickActions.onMain { if (!QuickActions.isFasting) QuickActions.startFast(context) }
        Widgets.refresh(context.applicationContext)
    }
}
