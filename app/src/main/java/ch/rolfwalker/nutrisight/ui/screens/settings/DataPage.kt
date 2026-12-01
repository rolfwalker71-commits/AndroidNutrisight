package ch.rolfwalker.nutrisight.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.data.AutoBackup
import ch.rolfwalker.nutrisight.data.Backup
import ch.rolfwalker.nutrisight.data.BackupFile
import ch.rolfwalker.nutrisight.data.CsvExport
import ch.rolfwalker.nutrisight.data.FileShare
import ch.rolfwalker.nutrisight.data.RestoreDialog
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ListRow
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.ToggleRow
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.ValueRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** «Daten und Sicherung»: backup folder (replaces ICloudBackupSection) and dataSection. */
@Composable
fun DataPage() {
    SettingsObserver()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var withPhotos by rememberSaveable { mutableStateOf(true) }
    var creating by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<BackupFile?>(null) }
    var restoreMessage by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    Settings.revision // recompose when the folder or the last backup time changes

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) AutoBackup.setFolder(ctx, uri)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { Backup.decode(FileShare.read(ctx, uri) ?: throw Exception("Die Datei konnte nicht gelesen werden.")) }
            }
            result.onSuccess { pendingRestore = it }.onFailure { restoreMessage = it.message }
        }
    }

    ListScreen("Daten und Sicherung") {
        item {
            val folder = AutoBackup.folderUri
            IconSection(
                "Sicherungsordner", Icons.Filled.CloudUpload, Brand.water,
                footer = "Eine Sicherung pro Tag ohne Fotos im gewählten Ordner, zum Beispiel in Google Drive (die letzten 14), beim Verlassen der App höchstens alle 10 Minuten aktualisiert. Zum Wiederherstellen unter «Sicherung wiederherstellen …» auswählen. Ein Abgleich zwischen Geräten findet nicht statt.",
            ) {
                if (folder == null) {
                    ActionRow(Icons.Filled.CreateNewFolder, "Ordner wählen …") { runCatching { folderPicker.launch(null) } }
                } else {
                    ValueRow("Ordner", AutoBackup.folderName(ctx) ?: "–", onClick = { runCatching { folderPicker.launch(folder) } })
                    RowDivider()
                    ValueRow("Letzte Sicherung", AutoBackup.lastFolderBackup?.let { Fmt.dateTime(it) } ?: "noch keine")
                    AutoBackup.lastError?.let {
                        RowDivider()
                        TextRow(it, color = Brand.carbs, icon = Icons.Filled.Warning)
                    }
                    RowDivider()
                    ActionRow(Icons.Filled.CloudUpload, "Jetzt sichern", busy = AutoBackup.working) { AutoBackup.backupNow(ctx) }
                    RowDivider()
                    ActionRow(Icons.Filled.FolderOff, "Ordner entfernen", color = Tok.red) { AutoBackup.clearFolder(ctx) }
                }
            }
        }
        item {
            IconSection(
                "Daten", Icons.Filled.Storage, Brand.areaSettings,
                footer = "Täglich legt die App automatisch eine Sicherung (ohne Fotos) im App-Speicher ab, die letzten 14 bleiben erhalten. Mit einem Sicherungsordner liegt zusätzlich eine Kopie ausserhalb der App.",
            ) {
                ActionRow(Icons.Filled.Backup, "Sicherung erstellen und teilen", busy = creating) {
                    creating = true
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { Backup.writeExportFile(ctx, withPhotos) } }
                            .onSuccess { FileShare.share(ctx, it, "application/json") }
                            .onFailure { restoreMessage = it.message }
                        creating = false
                    }
                }
                RowDivider()
                ToggleRow("Fotos in die Sicherung einschliessen", withPhotos) { withPhotos = it }
                RowDivider()
                ActionRow(Icons.Filled.Restore, "Sicherung wiederherstellen …") {
                    // Some file managers report .json as octet-stream or text/plain
                    runCatching { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
                }
                AutoBackup.lastAutoBackupDate(ctx)?.let {
                    RowDivider()
                    ValueRow("Letzte Auto-Sicherung", Fmt.dateTime(it))
                }
                RowDivider()
                ActionRow(Icons.Filled.TableChart, "Mahlzeiten als CSV exportieren") {
                    runCatching { CsvExport.write(ctx) }.onSuccess { FileShare.share(ctx, it, "text/csv") }.onFailure { restoreMessage = it.message }
                }
                RowDivider()
                ListRow("Alle Daten löschen", titleColor = Tok.red, onClick = { confirmDelete = true })
            }
        }
    }

    pendingRestore?.let { file ->
        RestoreDialog(file, onDone = { pendingRestore = null; restoreMessage = it }, onCancel = { pendingRestore = null })
    }
    restoreMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { restoreMessage = null },
            title = { Text("Wiederherstellung") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { restoreMessage = null }) { Text("OK") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text("Alle Mahlzeiten, Gewichte und Wassereinträge in dieser App löschen? Einträge in Health Connect bleiben bestehen.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; deleteAll() }) { Text("Alles löschen", color = Tok.red) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

/** Deletes meals (with photos), weights and water (deleteAll in SettingsView). */
private fun deleteAll() {
    ch.rolfwalker.nutrisight.health.HealthWriter.forgetAll(ch.rolfwalker.nutrisight.NutriSightApp.context)
    Store.data.meals.forEach { if (it.hasPhoto) Store.photoFile(it.id).delete() }
    Store.edit { it.copy(meals = emptyList(), weights = emptyList(), water = emptyList()) }
}
