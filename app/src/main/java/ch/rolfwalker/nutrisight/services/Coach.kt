package ch.rolfwalker.nutrisight.services

import ch.rolfwalker.nutrisight.core.GoalMode
import ch.rolfwalker.nutrisight.core.Meal
import ch.rolfwalker.nutrisight.core.Nutrients
import java.time.LocalTime

/** A tip of the day coach (CoachTip). [icon] names the symbol; the UI maps it. */
data class CoachTip(val title: String, val body: String, val tone: Tone, val icon: Icon) {
    enum class Tone { neutral, positive, attention }
    enum class Icon { sunrise, camera, warning, salt, protein, leaf, check, fork, thumbsUp }
}

/** Rule-based daily coach – runs fully local, no AI call (Coach.swift). */
object Coach {
    fun tip(
        consumed: Nutrients, goals: Nutrients, budget: Double, meals: List<Meal>, mode: GoalMode,
        hour: Int = LocalTime.now().hour,
    ): CoachTip {
        val proteinLeft = goals.protein - consumed.protein
        val fiberLeft = goals.fiber - consumed.fiber
        val kcalLeft = budget - consumed.calories
        val sodiumOver = consumed.sodium - goals.sodium

        if (meals.isEmpty()) {
            return if (hour < 11) CoachTip(
                "Guten Start",
                if (mode == GoalMode.gain) "Noch nichts erfasst. Starte proteinreich – etwa mit Eiern, Quark oder Haferbrei."
                else "Noch nichts erfasst. Ein Frühstück mit etwas Protein hält dich länger satt.",
                CoachTip.Tone.neutral, CoachTip.Icon.sunrise,
            ) else CoachTip("Noch leer", "Heute ist noch nichts erfasst. Ein Foto vom nächsten Essen genügt.", CoachTip.Tone.attention, CoachTip.Icon.camera)
        }
        if (kcalLeft < -150) {
            return CoachTip(
                "Über dem Budget",
                "Du liegst etwa ${(-kcalLeft).toInt()} kcal über deinem Tagesbudget. Kein Drama – ein leichter Abend oder ein Spaziergang gleicht es aus.",
                CoachTip.Tone.attention, CoachTip.Icon.warning,
            )
        }
        if (sodiumOver > 400) {
            return CoachTip(
                "Viel Salz",
                "Etwa ${sodiumOver.toInt()} mg Natrium über dem Ziel. Wähle beim nächsten Mal frische, wenig gesalzene Sachen und trinke genug.",
                CoachTip.Tone.attention, CoachTip.Icon.salt,
            )
        }
        if (hour >= 15 && proteinLeft >= 25) {
            return CoachTip(
                "Protein-Lücke",
                "Noch rund ${proteinLeft.toInt()} g Protein offen. Quark, Eier, Fisch, Poulet oder Hülsenfrüchte schliessen sie gut.",
                CoachTip.Tone.neutral, CoachTip.Icon.protein,
            )
        }
        if (hour >= 17 && fiberLeft >= 10) {
            return CoachTip(
                "Mehr Ballaststoffe",
                "Dir fehlen noch etwa ${fiberLeft.toInt()} g Ballaststoffe. Gemüse, Vollkorn oder Beeren helfen.",
                CoachTip.Tone.neutral, CoachTip.Icon.leaf,
            )
        }
        if (kcalLeft > 0 && kcalLeft < 250 && proteinLeft < 15) {
            return CoachTip("Fast perfekt", "Budget und Protein sind beinahe erreicht. Genau so geht ein guter Tag.", CoachTip.Tone.positive, CoachTip.Icon.check)
        }
        if (mode == GoalMode.lose && kcalLeft > 600 && hour >= 19) {
            return CoachTip(
                "Nicht zu wenig essen",
                "Du hast noch ${kcalLeft.toInt()} kcal Spielraum. Ein Abendessen mit Protein und Gemüse passt gut dazu.",
                CoachTip.Tone.neutral, CoachTip.Icon.fork,
            )
        }
        return CoachTip(
            "Läuft gut",
            "Du bist im Plan. Noch ${maxOf(kcalLeft.toInt(), 0)} kcal und ${maxOf(proteinLeft.toInt(), 0)} g Protein bis zum Ziel.",
            CoachTip.Tone.positive, CoachTip.Icon.thumbsUp,
        )
    }
}
