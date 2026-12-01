package ch.rolfwalker.nutrisight.ai

/** Selectable OpenAI models (AIModelOption in SettingsView.swift). Stored in SettingsData.model. */
data class AIModelOption(val id: String, val label: String, val hint: String) {
    companion object {
        val all = listOf(
            AIModelOption("gpt-5.5", "GPT-5.5", "Aktuell stärkstes Modell, am genauesten – teurer und langsamer"),
            AIModelOption("gpt-5.4", "GPT-5.4", "Sehr gute Bilderkennung, günstiger als 5.5"),
            AIModelOption("gpt-5.4-mini", "GPT-5.4 mini", "Guter Kompromiss aus Genauigkeit, Tempo und Preis"),
            AIModelOption("gpt-4o", "GPT-4o", "Bewährter Standard, schnell, stark bei Fotos"),
            AIModelOption("gpt-4o-mini", "GPT-4o mini", "Günstiger, etwas weniger präzise"),
            AIModelOption("gpt-4.1", "GPT-4.1", "Oft genauer bei JSON und Anweisungen"),
            AIModelOption("gpt-4.1-mini", "GPT-4.1 mini", "Gute Balance aus Preis und Qualität"),
            AIModelOption("gpt-5", "GPT-5", "Stärkere Bilderkennung, langsamer"),
            AIModelOption("gpt-5-mini", "GPT-5 mini", "Günstigere GPT-5-Variante"),
        )
    }
}
