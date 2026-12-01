package ch.rolfwalker.nutrisight.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ch.rolfwalker.nutrisight.NutriSightApp
import ch.rolfwalker.nutrisight.services.FastingNotification
import ch.rolfwalker.nutrisight.services.Reminders
import ch.rolfwalker.nutrisight.services.SyncCoordinator

/** A planned notification is due (meal reminder, weekly report, eating window plan, end of phase). */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NutriSightApp.ensureInit(context)
        Reminders.fire(context.applicationContext, intent)
    }
}

/** Refresh of the ongoing fasting notification, or «Beenden» tapped in it. */
class FastingLiveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NutriSightApp.ensureInit(context)
        FastingNotification.handle(context.applicationContext, intent.action)
    }
}

/**
 * Alarms are lost on reboot, app update and force stop, and wall-clock times move with time zone changes:
 * plan everything anew.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, "android.intent.action.QUICKBOOT_POWERON" -> {
                NutriSightApp.ensureInit(context)
                SyncCoordinator.run(context.applicationContext)
            }
        }
    }
}
