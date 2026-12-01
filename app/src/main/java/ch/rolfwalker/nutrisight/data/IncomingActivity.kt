package ch.rolfwalker.nutrisight.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.L
import ch.rolfwalker.nutrisight.ui.NutriTheme
import ch.rolfwalker.nutrisight.ui.Tok
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Incoming backup files (.json opened from a messenger or file manager): MainActivity → DeepLinks.fileHandler. */
object IncomingBackup {
    var pending: Uri? = null

    fun install() {
        ch.rolfwalker.nutrisight.ui.DeepLinks.fileHandler = { ctx, intent -> handle(ctx, intent) }
    }

    private fun handle(ctx: Context, intent: Intent) {
        val uri = when (intent.action) {
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
            else -> intent.data
        } ?: return
        // Consume the intent so a recreated MainActivity (rotation) does not ask again.
        intent.action = Intent.ACTION_MAIN
        intent.setDataAndType(null, null)
        intent.removeExtra(Intent.EXTRA_STREAM)
        pending = uri
        ctx.startActivity(Intent(ctx, IncomingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).setData(uri))
    }
}

/**
 * Translucent dialog over the app: asks how a received backup is restored (same choice as SettingsView.runRestore:
 * merge or replace everything), then shows the result.
 */
class IncomingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data ?: IncomingBackup.pending
        IncomingBackup.pending = null
        if (uri == null) { finish(); return }
        setContent {
            NutriTheme {
                val ctx = LocalContext.current
                var file by remember { mutableStateOf<BackupFile?>(null) }
                var message by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(uri) {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { Backup.decode(FileShare.read(ctx, uri) ?: throw BackupException(L("Die Datei konnte nicht gelesen werden."))) }
                    }
                    result.onSuccess { file = it }.onFailure { message = it.message ?: L("Die Datei konnte nicht gelesen werden.") }
                }
                val close = { finish() }
                val f = file
                when {
                    message != null -> AlertDialog(
                        onDismissRequest = close,
                        title = { Text(L("Wiederherstellung")) },
                        text = { Text(message!!) },
                        confirmButton = { TextButton(onClick = close) { Text(L("OK")) } },
                    )
                    f != null -> RestoreDialog(f, onDone = { message = it }, onCancel = close)
                }
            }
        }
    }
}

/** The confirmation dialog of SettingsView (confirmationDialog «Sicherung vom … wiederherstellen?»). */
@androidx.compose.runtime.Composable
fun RestoreDialog(file: BackupFile, onDone: (String) -> Unit, onCancel: () -> Unit) {
    fun run(replace: Boolean) {
        onDone(runCatching { Backup.restore(file, replace).message }.getOrElse { it.message ?: L("Die Datei konnte nicht gelesen werden.") })
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(L("Sicherung vom %s mit %d Mahlzeiten wiederherstellen?", Fmt.dateTime(file.exportedAt), file.meals.size)) },
        text = null,
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(onClick = { run(false) }, modifier = Modifier.fillMaxWidth()) { Text(L("Zusammenführen (nur Fehlendes ergänzen)")) }
                TextButton(onClick = { run(true) }, modifier = Modifier.fillMaxWidth()) { Text(L("Alles ersetzen"), color = Tok.red) }
                TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(L("Abbrechen")) }
            }
        },
    )
}
