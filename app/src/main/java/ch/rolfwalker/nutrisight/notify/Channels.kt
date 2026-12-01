package ch.rolfwalker.nutrisight.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import ch.rolfwalker.nutrisight.ui.MainActivity

/** Notification channels (iOS has none; each kind gets its own so the user can tune them). Android-only texts. */
object Channels {
    /** Meal reminders. */
    const val REMINDERS = "reminders"
    /** Weekly report on Sunday. */
    const val REPORT = "weeklyReport"
    /** Fasting goal reached, eating window closes, eating window plan. */
    const val FASTING = "fasting"
    /** Ongoing notification of the running fast / eating window (Live Activity on iOS). */
    const val LIVE = "fastingLive"

    fun create(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannels(listOf(
            NotificationChannel(REMINDERS, "Erinnerungen an Mahlzeiten", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(REPORT, "Wochenbericht", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(FASTING, "Intervallfasten", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(LIVE, "Laufendes Fasten", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        ))
    }
}

/** Opens the app with a deep link (nutrisight://…, handled by MainActivity / DeepLinks). */
internal fun openLinkIntent(context: Context, link: String, requestCode: Int): PendingIntent {
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(link), context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    return PendingIntent.getActivity(context, requestCode, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
