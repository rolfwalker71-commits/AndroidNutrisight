# AndroidNutrisight – Übergabe

Stand: 04.12.2026 14:56

## Ziel
Native Android-App (Kotlin, Jetpack Compose), 1:1-Nachbau der iOS-App `../../iOS/iosNutriSight`: Mahlzeiten per Foto, Barcode,
Beschreibung, Suche oder manuell erfassen, Intervallfasten, Statistik, Körperdaten, Widgets und Mitteilungen.
Aufbau wie `../androidShichtplanner`.

- **Repo:** https://github.com/rolfwalker71-commits/AndroidNutrisight (öffentlich)
- **Lokal:** `/Volumes/INT_SSD_VOL2/DEVELOPMENT/Android/AndroidNutrisight`
- Befehle, Architektur und Konventionen: `CLAUDE.md`

## Erledigter Stand (Version 1.1 / Build 2026120401)
- **Veröffentlichung:** GitHub-Release [v1.1-2026120401](https://github.com/rolfwalker71-commits/AndroidNutrisight/releases/tag/v1.1-2026120401)
  vom 04.12.2026 mit `androidNutrisight-1.1-2026120401.apk` und `icon.png`; die APK liegt zusätzlich unter `apk/`.
- **Neu am 04.12.2026 – Absturz Barcode-Scanner:** R8 entfernte die Konstruktoren der ML-Kit-Komponenten
  (`BarcodeScanning.getClient` → NullPointerException, nur im Release-Build). Keep-Regeln in `app/proguard-rules.pro`.
  Im Emulator mit Release-Build **geprüft**: Scanner öffnet, ML Kit erkennt einen EAN-13 (Testbild), Eingabe von Hand
  findet das Produkt, Foto-Kamera öffnet. **Nicht geprüft:** Scan mit echter Kamera auf Rolfs Handy.
- **Merke:** Neue Funktionen immer auch im Release-Build (R8) testen, nicht nur im Debug-Build.
- **Neu am 02.12.2026 – Menüleiste:** eigene kompakte Tableiste in `ui/Navigation.kt` (`TabBar`, `TabBarItem`) statt der
  Material-`NavigationBar`; Beschriftungen in dp mit automatischer Verkleinerung, wachsen nicht mit der Schriftgrösse.
  Im Emulator **geprüft** (Debug-Build): 360 dp mit Schrift 1.15, 320 dp mit Schrift 1.3 (dunkel), «+ Erfassen» öffnet.
  **Nicht geprüft:** Rolfs Handy.
- **Neu am 02.12.2026 – Dunkelmodus:** `ui/Theme.kt` setzt `LocalContentColor` (sonst schwarze Schrift ohne `Surface`) und alle
  Farbrollen (kein Material-Violett); deaktivierte eingeschaltete Schalter sind sichtbar (`ToggleRow`).
  Im Emulator **geprüft**: Onboarding, alle Tabs, Einstellungsseiten, Erfassen, manuell, Suche, Editor, Fasten, Dialoge;
  Stichprobe hell. **Nicht geprüft:** Widgets, Mitteilungen, Kamera-/Analyse-Bildschirme.
- **Kern** (`core/`): Modelle wie SchemaV5, `Store` (`files/data.json`, Fotos in `files/MealPhotos`), `Settings` mit iOS-Feldnamen,
  Fasten-Zustand, TDEE, Wochenbudget, `DayStatus`.
- **Heute** (`ui/screens/TodayScreen.kt`, `today/`): Tagesleiste, Kalorienring, Makros, Wochenbudget, Wasser, Coach-Tipp,
  Fasten-Karte, Mahlzeitenliste mit Menü. **Im Emulator geprüft.**
- **Erfassen** (`capture/`, `ai/`, `ui/screens/capture/`): Hub, Foto (CameraX + Mediathek, bis 3 Fotos), Barcode (ML Kit),
  Beschreibung, Suche (BLV offline + Open Food Facts), manuell, Editor, KI-Kosten und Gedächtnis.
  - Manuell erfassen, speichern und die BLV-Suche sind **im Emulator geprüft**.
  - **Nicht geprüft:** echte Kamera und Barcode auf dem Handy, OpenAI-Analyse und Bilderzeugung. Dafür braucht es einen Key und ein echtes Gerät.
- **Statistik und Körper** (`stats/`, `ui/screens/StatsScreen.kt`, `BodyScreen.kt`): Dashboard, Diagramme, Wochenbericht,
  tatsächlicher Kalorienbedarf, Nährstofflücken, Fasten-Statistik, Schlaf und Essen, Gewichtsverlauf. Beide Tabs öffnen im
  Emulator ohne Fehler; die Diagramme sind **mit echten Daten nicht geprüft**.
- **Einstellungen, Onboarding, Sicherung** (`ui/screens/settings/`, `data/`):
  - Onboarding **im Emulator geprüft**.
  - Backup-JSON im Format des iOS-`BackupFile` (Version 3), tägliche Auto-Sicherung in einen wählbaren SAF-Ordner, CSV-Export.
  - **Nicht geprüft:** Wiederherstellen und der Austausch mit dem iPhone.
- **Health Connect** (`health/`): lesen (Gewicht, Grösse, Aktivität, Grundumsatz, Ruhepuls, Körperfett, Trainings, Schlaf) und
  automatisch schreiben (Mahlzeiten mit allen Nährstoffen, Wasser, Gewicht) über einen SyncHook. **Freigabe-Pfad nicht geprüft.**
- **Mitteilungen** (`notify/`, `services/Reminders.kt`, `FastingNotification.kt`):
  - Mahlzeit-Erinnerungen, Wochenbericht sonntags 18:00, Essfenster-Plan.
  - Laufendes Fasten als Mitteilung, ab Android 16 als Live Update.
  - **Nicht geprüft.**
- **Widgets, Kacheln, Shortcuts** (`widget/`, `tiles/`, `res/xml/shortcuts.xml`):
  - Widgets: Tagesübersicht, Wasser, Fasten, jeweils auch für den Sperrbildschirm.
  - Schnelleinstellungs-Kacheln: Wasser, Barcode, Fasten.
  - App-Shortcuts.
  - **Nicht geprüft.**

## Offene Punkte
- Auf einem echten Gerät noch nicht geprüft: Kamera, Barcode, OpenAI-Analyse, Health Connect mit Freigabe, alle Mitteilungen,
  Widgets und Kacheln, Wiederherstellen einer iPhone-Sicherung.
- Der erste Kaltstart im Emulator dauert lange (Debug-Build).
- Im Editor bleibt unter «Speichern» ein unnötig grosser Abstand zur Tableiste.
- Datums- und Zeitwähler folgen der Gerätesprache (auf englischem Gerät englisch).
- Das Suchfeld bekommt beim Öffnen nicht automatisch den Fokus. Prüfen, ob iOS das tut.
- Abweichungen von iOS, die bewusst so gebaut sind: Wischen auf Mahlzeiten (zusätzlich zum Menü), «Mahlzeit beschreiben» öffnet
  nur die Texterfassung (kein Siri-Dialog), Onboarding hat 3 statt 4 Schritte (kein Image Playground).
- Signierschlüssel `nutrisight-release.jks` und `keystore.properties` liegen nur lokal (nicht im Repo). **Sichern.**
- Ein gesperrter Agent-Worktree unter `.claude/worktrees/` (ignoriert) kann gelöscht werden: `git worktree remove -f -f <Pfad>`.

## Nächste Schritte
1. APK aus dem Release auf Rolfs Handy installieren und die offenen Punkte oben durchgehen.
2. Eine iPhone-Sicherung (Einstellungen › Daten und Sicherung) auf Android wiederherstellen und die Daten vergleichen.

3. Fehler beheben und mit neuer Build-Nummer veröffentlichen: `sh scripts/release.sh 2026MMDDNN "Was ist neu"`.

## Entscheidungen
- **Kein iCloud:** Sicherung als JSON in einen selbst gewählten Ordner (z. B. Google Drive). Den iPad-Ansehen-Modus gibt es nicht.
- **Keine Watch-App.**
- **KI nur über OpenAI:** kein Apple Intelligence; Bilder für Gerichte ohne Foto mit gpt-image-1.
- **Apple Health → Health Connect.** Health Connect kennt Geschlecht und Geburtsjahr nicht.
- **Mahlzeiten-Karte ohne Erfassungsknöpfe**, wie iOS.
- **Leeres Fasten-Widget öffnet die App**, wie iOS.
