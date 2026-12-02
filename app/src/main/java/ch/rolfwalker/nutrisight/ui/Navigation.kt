package ch.rolfwalker.nutrisight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ch.rolfwalker.nutrisight.ui.screens.BodyScreen
import ch.rolfwalker.nutrisight.ui.screens.CaptureHubScreen
import ch.rolfwalker.nutrisight.ui.screens.SettingsScreen
import ch.rolfwalker.nutrisight.ui.screens.StatsScreen
import ch.rolfwalker.nutrisight.ui.screens.TodayScreen

/** Capture actions (CaptureAction in RootView.swift). */
enum class CaptureAction { menu, photo, barcode, text, search, manual }

/** Tabs (RootView.swift): Heute, Statistik, + (Erfassen, an action), Körper, Einstellungen. */
object Tabs {
    const val TODAY = 0
    const val STATS = 1
    const val BODY = 2
    const val SETTINGS = 3

    var selected by mutableIntStateOf(TODAY)

    /** Open capture sheet, null = closed. Set from anywhere (Today buttons, deep links, widgets, tiles). */
    var capture by mutableStateOf<CaptureAction?>(null)

    /** Optional: meal id to edit / prefill when the capture sheet opens (e.g. favourites). */
    var captureArg by mutableStateOf<String?>(null)

    fun openCapture(action: CaptureAction = CaptureAction.menu, arg: String? = null) {
        captureArg = arg
        capture = action
    }
}

private data class TabDef(val index: Int, val title: String, val icon: ImageVector, val color: Color, val content: @Composable () -> Unit)

/** Compact tab bar: the Material NavigationBar spaces its items so widely that "Einstellungen" gets cut off. */
@Composable
private fun TabBar(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Tok.card).windowInsetsPadding(NavigationBarDefaults.windowInsets).selectableGroup(),
        content = content,
    )
}

@Composable
private fun RowScope.TabBarItem(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    labelColor: Color,
    modifier: Modifier,
    indicator: Color = Color.Transparent,
    iconSize: Dp = 24.dp,
) {
    // Sizes in dp: the label must not grow with the system font size, there is no room for it (same as on iOS).
    val density = LocalDensity.current
    val maxSize = with(density) { 11.dp.toSp() }
    val minSize = with(density) { 8.dp.toSp() }
    Column(
        modifier.weight(1f).padding(horizontal = 1.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(width = 48.dp, height = 30.dp).background(indicator, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(iconSize))
        }
        BasicText(
            title,
            style = TextStyle(color = labelColor, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = maxSize, stepSize = 0.25.sp),
        )
    }
}

@Composable
fun MainTabs() {
    val tabs = listOf(
        TabDef(Tabs.TODAY, "Heute", Icons.Filled.LocalFireDepartment, Brand.areaToday) { TodayScreen() },
        TabDef(Tabs.STATS, "Statistik", Icons.Filled.BarChart, Brand.areaStats) { StatsScreen() },
        TabDef(Tabs.BODY, "Körper", Icons.Filled.Accessibility, Brand.areaBody) { BodyScreen() },
        TabDef(Tabs.SETTINGS, "Einstellungen", Icons.Filled.Settings, Brand.areaSettings) { SettingsScreen() },
    )
    val stacks = remember { List(tabs.size) { NavStack() } }
    Scaffold(
        containerColor = Tok.background,
        bottomBar = {
            TabBar {
                @Composable
                fun RowScope.tabItem(t: TabDef) {
                    val sel = Tabs.selected == t.index
                    TabBarItem(
                        title = t.title,
                        icon = t.icon,
                        iconTint = if (sel) t.color else t.color.copy(alpha = 0.75f),
                        labelColor = if (sel) t.color else Tok.secondary,
                        modifier = Modifier.selectable(selected = sel, role = Role.Tab) {
                            if (sel) stacks[t.index].popToRoot() else Tabs.selected = t.index
                        },
                        indicator = if (sel) t.color.copy(alpha = 0.15f) else Color.Transparent,
                    )
                }
                tabItem(tabs[0])
                tabItem(tabs[1])
                // "+" is an action, not a destination
                TabBarItem(
                    title = "Erfassen",
                    icon = Icons.Filled.AddCircle,
                    iconTint = Brand.accent,
                    labelColor = Tok.secondary,
                    modifier = Modifier.clickable(role = Role.Button) { Tabs.openCapture() },
                    iconSize = 30.dp,
                )
                tabItem(tabs[2])
                tabItem(tabs[3])
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            val i = Tabs.selected
            androidx.compose.runtime.key(i) { NavHostStack(stacks[i]) { tabs[i].content() } }
        }
    }

    Tabs.capture?.let { action ->
        Dialog(
            onDismissRequest = { Tabs.capture = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            val stack = remember(action) { NavStack() }
            // Dark status bar icons on the light sheet (the dialog window does not inherit the activity's setting).
            val view = LocalView.current
            val dark = Tok.dark
            androidx.compose.runtime.SideEffect {
                (view.parent as? DialogWindowProvider)?.window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !dark }
            }
            Box(Modifier.fillMaxSize().background(Tok.background)) {
                NavHostStack(stack) { CaptureHubScreen(initial = action, arg = Tabs.captureArg, onClose = { Tabs.capture = null }) }
            }
        }
    }
}
