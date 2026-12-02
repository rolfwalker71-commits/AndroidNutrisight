# CLAUDE.md

Diese Datei gibt Claude Code (claude.ai/code) Hinweise für die Arbeit mit dem Code in diesem Repository.

AndroidNutrisight ist die native Android-App (Kotlin, Jetpack Compose, minSdk 28, compileSdk 37.1, targetSdk 36) zum Erfassen von Mahlzeiten per Foto, Barcode, Beschreibung oder Suche, inkl. Intervallfasten. Sie ist der 1:1-Nachbau der iOS-App `../../iOS/iosNutriSight` (SwiftUI) mit denselben Bildschirmen, Texten und Regeln. Aufbau analog `../androidShichtplanner`. Repo `rolfwalker71-commits/AndroidNutrisight`.

## Befehle

Gradle-Projekt ohne Android Studio. Java 21 (Temurin), Android-SDK unter `~/Library/Android/sdk` (`local.properties` oder `ANDROID_HOME`).

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./gradlew assembleDebug                          # Debug-APK
sh scripts/build-apk.sh 2026120102               # signierte Release-APK nach ../androidNutrisight-<Version>-<Build>.apk
sh scripts/release.sh 2026120102 "Was ist neu"   # bauen, committen, taggen, pushen, GitHub-Release mit APK + icon.png
```

## Architektur

Paket `ch.rolfwalker.nutrisight`, ein Modul.

- `core/`: `Models.kt` (Port von SchemaV5: Meal, MealItem, WeightEntry, WaterEntry, FoodMemory, UsageRecord, FastingRecord; Zeiten als epoch ms, IDs als UUID in Grossbuchstaben wie iOS), `Nutrients.kt` (33 Nährstoffe, `NutrientKind` in iOS-Reihenfolge, JSON wie iOS), `Store` (alle Daten als Compose-State in `files/data.json`, Fotos in `files/MealPhotos/<id>.jpg`; nur über Store ändern, Main-Thread), `Settings` (`SettingsData` mit iOS-Feldnamen, JSON in SharedPreferences), `Fasting.kt` (FastingState/Engine/Plan/Milestone, `FastingStore`), `Budget.kt` (TDEE, WeekBudget), `DayStatus.kt` (Tagesstand für Heute und Widgets, `HealthState`), `Lang.kt` (`Fmt`, `Days`, `Double.fmt`).
- `services/SyncCoordinator`: jede Datenänderung (entprellt) und jeder App-Start läuft hier durch. Seiteneffekte in `SyncHooks.installAll` registrieren.
- `ui/`: `Components.kt` (iOS-artige gruppierte Listen, `NavStack`/`LocalNav`, `Screen`, `ListScreen`, `Section`, Zeilen), `NutriComponents.kt` (CalorieRing, MiniBar, MacroColumn, NutrientRow, MealThumbnail, Banner), `Illustrations.kt`, `Theme.kt` (`Tok` iOS-Systemfarben, `Brand` NutriSight-Farben), `Navigation.kt` (Tabs Heute, Statistik, «+» Erfassen als Aktion, Körper, Einstellungen; `Tabs.openCapture(...)`), `MainActivity` (Deep Links `nutrisight://…`, `AppLifecycle`).
- `update/`: In-App-Update aus den GitHub-Releases (wie Schichtplaner).

## Konventionen

- Kein iCloud, keine Watch, keine lokale KI (Entscheide des Nutzers): Sicherung als JSON (kompatibel zum iOS-`BackupFile`) in einen gewählten Ordner, Apple Health → Health Connect, Apple Intelligence/Image Playground → nur OpenAI.
- Version: `versionName` 1.1, `versionCode` `yyyymmddNN` in `app/build.gradle.kts`.
- Signierung: `nutrisight-release.jks` + `keystore.properties` lokal, in `.gitignore`.
- UI-Sprache nur Deutsch (Schweizer Schreibweise, kein «ß»), Texte wörtlich aus iOS übernehmen; Datum `dd.MM.yyyy`, Zeit `HH:mm`. Code-Kommentare und Commit-Messages Englisch.
