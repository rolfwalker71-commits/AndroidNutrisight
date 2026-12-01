package ch.rolfwalker.nutrisight.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.services.SyncCoordinator
import ch.rolfwalker.nutrisight.ui.screens.OnboardingScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DeepLinks.handle(this, intent)
        setContent {
            NutriTheme {
                Box(Modifier.fillMaxSize().background(Tok.background)) {
                    if (Settings.data.onboardingDone) MainTabs() else OnboardingScreen()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppLifecycle.onForeground(this)
        SyncCoordinator.run(this)
    }

    override fun onStop() {
        super.onStop()
        AppLifecycle.onBackground(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        DeepLinks.handle(this, intent)
    }
}

/**
 * Deep links `nutrisight://capture/<action>`, `nutrisight://stats`, `nutrisight://body`, `nutrisight://fasting`,
 * `nutrisight://today` (RootView.handle) from widgets, notifications, tiles and shortcuts.
 */
object DeepLinks {
    /** Extra handler for incoming files (backup .json). Set by the data module. */
    var fileHandler: ((android.content.Context, Intent) -> Unit)? = null

    fun handle(ctx: android.content.Context, intent: Intent?) {
        intent ?: return
        val uri = intent.data
        if (uri?.scheme == "nutrisight") {
            when (uri.host) {
                "capture" -> Tabs.openCapture(runCatching { CaptureAction.valueOf(uri.lastPathSegment ?: "menu") }.getOrDefault(CaptureAction.menu))
                "stats" -> Tabs.selected = Tabs.STATS
                "body" -> Tabs.selected = Tabs.BODY
                "settings" -> Tabs.selected = Tabs.SETTINGS
                else -> Tabs.selected = Tabs.TODAY
            }
        } else if (uri != null || intent.action == Intent.ACTION_SEND) {
            fileHandler?.invoke(ctx, intent)
        }
    }
}

/** Foreground/background hooks (bootstrap and refreshBackup in RootView). Features add listeners. */
object AppLifecycle {
    val foreground = mutableListOf<(android.content.Context) -> Unit>()
    val background = mutableListOf<(android.content.Context) -> Unit>()
    fun onForeground(ctx: android.content.Context) = foreground.forEach { runCatching { it(ctx) } }
    fun onBackground(ctx: android.content.Context) = background.forEach { runCatching { it(ctx) } }
}
