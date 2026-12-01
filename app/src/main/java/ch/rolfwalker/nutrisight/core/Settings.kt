package ch.rolfwalker.nutrisight.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Sex(val label: String) {
    @SerialName("female") female("Weiblich"),
    @SerialName("male") male("Männlich"),
}

@Serializable
enum class ActivityLevel(val label: String, val hint: String, val factor: Double) {
    @SerialName("sedentary") sedentary("Sitzend", "Wenig Bewegung, Bürojob", 1.2),
    @SerialName("light") light("Leicht aktiv", "1–3× Sport pro Woche", 1.375),
    @SerialName("moderate") moderate("Moderat aktiv", "3–5× Sport pro Woche", 1.55),
    @SerialName("active") active("Sehr aktiv", "6–7× Sport pro Woche", 1.725),
    @SerialName("veryActive") veryActive("Extrem aktiv", "Körperliche Arbeit oder 2× täglich Sport", 1.9),
}

@Serializable
enum class GoalMode(val label: String) {
    @SerialName("lose") lose("Abnehmen"),
    @SerialName("maintain") maintain("Gewicht halten"),
    @SerialName("gain") gain("Muskelaufbau"),
}

@Serializable
data class ReminderSetting(val mealType: MealType, val hour: Int, val minute: Int, val enabled: Boolean)

/**
 * Settings of the user (SettingsData in AppSettings.swift). Same JSON field names as iOS so the `people[].settings`
 * part of a backup can be exchanged with the iPhone.
 */
@Serializable
data class SettingsData(
    // Profile
    val sex: Sex? = null,
    val heightCm: Double? = null,
    val birthYear: Int? = null,
    val weightKg: Double? = null,
    val targetWeightKg: Double? = null,
    val activity: ActivityLevel = ActivityLevel.moderate,
    val goalMode: GoalMode = GoalMode.maintain,
    val autoGoals: Boolean = true,
    val goals: Nutrients = Nutrients.defaultGoals,
    val waterGoalMl: Double = 2500.0,
    /** Daily budget from the rest of the weekly budget (missed days even out). */
    val dynamicDailyBudget: Boolean = false,
    /** Plate diameter as size reference for portion estimates. */
    val plateDiameterCm: Double? = null,
    /** iOS: prefer Apple Intelligence for descriptions. Not available on Android, kept for backup compatibility. */
    val preferLocalText: Boolean = false,
    // Intermittent fasting & reports
    val fastingEnabled: Boolean = false,
    val fastingGoalHours: Int = 16,
    val fastingWindowEnabled: Boolean = false,
    val fastingWindowStartMinutes: Int = 12 * 60,
    val weeklyReportEnabled: Boolean = false,
    // AI
    val model: String = "gpt-4o",
    // Health (Health Connect on Android)
    val healthReadEnabled: Boolean = false,
    val healthWriteEnabled: Boolean = false,
    val activityBonusEnabled: Boolean = false,
    val activityBonusPercent: Double = 50.0,
    // Reminders
    val reminders: List<ReminderSetting> = listOf(
        ReminderSetting(MealType.breakfast, 8, 0, false),
        ReminderSetting(MealType.lunch, 12, 30, false),
        ReminderSetting(MealType.dinner, 18, 30, false),
    ),
    val onboardingDone: Boolean = false,
)

/** A person as stored in iOS backups (the app is for one person; only the settings are used). */
@Serializable
data class Person(
    val id: String = PRIMARY_PERSON,
    val name: String = "Ich",
    val emoji: String = "🙂",
    val colorIndex: Int = 0,
    val settings: SettingsData = SettingsData(),
)

/**
 * Persistent settings (AppSettings.swift). [data] is Compose state, so screens update on change; stored as JSON in
 * SharedPreferences (also read by widgets and receivers). Change only via [update] on the main thread.
 *
 * Small extra values (update check, backup folder, …) use [string]/[set]/[bool]/[long].
 */
object Settings {
    private const val KEY = "settings.v1"
    private lateinit var prefs: SharedPreferences

    var data by mutableStateOf(SettingsData())
        private set

    /** Bumped on every write of an extra value, so composables reading them recompose. */
    var revision by mutableIntStateOf(0)
        private set

    /** Called after a change of [data] (side effects: reminders, widgets …). Set by the app. */
    var onChange: (() -> Unit)? = null

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        data = prefs.getString(KEY, null)?.let { runCatching { AppJson.decodeFromString(SettingsData.serializer(), it) }.getOrNull() }
            ?: SettingsData()
    }

    fun update(block: (SettingsData) -> SettingsData) {
        val new = block(data)
        if (new == data) return
        data = new
        prefs.edit().putString(KEY, AppJson.encodeToString(SettingsData.serializer(), new)).apply()
        onChange?.invoke()
    }

    /** Replace everything (restore from backup). */
    fun replace(new: SettingsData) = update { new }

    val goals: Nutrients get() = data.goals

    /** Only plausible body data lead to automatic goals (AppSettings.isPlausible). */
    fun isPlausible(d: SettingsData = data): Boolean {
        val year = java.time.LocalDate.now().year
        val h = d.heightCm ?: return false
        val w = d.weightKg ?: return false
        val y = d.birthYear ?: return false
        if (d.sex == null) return false
        return h in 100.0..250.0 && w in 30.0..300.0 && y in (year - 110)..(year - 5)
    }

    val canCalculateGoals: Boolean get() = isPlausible(data)

    /** Recalculates the daily goals from body data (if automatic goals are on). */
    fun recalculateGoalsIfNeeded() {
        val d = data
        if (!d.autoGoals || !isPlausible(d)) return
        val calculated = TDEE.goals(d.sex!!, d.heightCm!!, d.weightKg!!, d.birthYear!!, d.activity, d.goalMode)
        if (calculated != d.goals) update { it.copy(goals = calculated) }
    }

    // ---- Extra values -------------------------------------------------------------------------------------------

    fun string(key: String): String? { revision; return prefs.getString(key, null) }
    fun bool(key: String, default: Boolean = false): Boolean { revision; return prefs.getBoolean(key, default) }
    fun long(key: String, default: Long = 0): Long { revision; return prefs.getLong(key, default) }
    fun set(key: String, value: String?) { prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply(); revision++ }
    fun set(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply(); revision++ }
    fun set(key: String, value: Long) { prefs.edit().putLong(key, value).apply(); revision++ }
}
