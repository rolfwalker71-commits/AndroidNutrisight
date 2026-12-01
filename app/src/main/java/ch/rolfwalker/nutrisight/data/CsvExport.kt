package ch.rolfwalker.nutrisight.data

import android.content.Context
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.Store
import java.io.File

/** Meals as CSV (makeExport in SettingsView.swift): semicolon separated, same columns as iOS. */
object CsvExport {
    fun csv(): String {
        val sb = StringBuilder("Datum;Zeit;Art;Name;Menge_g;kcal;Protein_g;Kohlenhydrate_g;Fett_g;Ballaststoffe_g;Zucker_g;Natrium_mg;Zutaten\n")
        for (meal in Store.data.meals.sortedBy { it.date }) {
            val t = meal.totals
            val ingredients = meal.sortedItems.joinToString(", ") { "${it.name} ${it.grams.toInt()} g" }
            val name = meal.name.replace(";", ",")
            sb.append("${Fmt.date(meal.date)};${Fmt.time(meal.date)};${meal.mealType.label};$name;${meal.totalGrams.toInt()};")
            sb.append("${t.calories.toInt()};${t.protein.toInt()};${t.carbs.toInt()};${t.fat.toInt()};${t.fiber.toInt()};${t.sugar.toInt()};${t.sodium.toInt()};")
            sb.append(ingredients.replace(";", ",").replace("\n", " ")).append('\n')
        }
        return sb.toString()
    }

    fun write(context: Context): File {
        val file = FileShare.dir(context).resolve("NutriSight-Export.csv")
        file.writeText(csv())
        return file
    }
}
