package ch.rolfwalker.nutrisight.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.documentfile.provider.DocumentFile
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.Settings
import java.io.File
import java.util.concurrent.Executors

/**
 * Automatic daily backup (autoBackupIfNeeded / refreshBackup / backupNow in BackupService.swift plus ICloudBackup.mirror).
 * Instead of iCloud Drive the backup is copied into a folder the user picks with the Storage Access Framework
 * (e.g. Google Drive). A local copy is always kept in files/Backups (like «Auf meinem iPhone › NutriSight › Backups»).
 * At most one file per day without photos, the newest [KEEP] are kept in both places.
 */
object AutoBackup {
    private const val KEY_FOLDER = "backup.folderUri"
    private const val KEY_LAST_FOLDER = "backup.lastFolderBackup"
    private const val PREFIX = "NutriSight-"
    const val KEEP = 14

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** True while a backup is written (UI shows a spinner). */
    var working by mutableStateOf(false)
        private set

    /** Last error while writing into the folder (e.g. access revoked), shown in the settings. */
    var lastError by mutableStateOf<String?>(null)
        private set

    fun localDir(context: Context): File = File(context.filesDir, "Backups").apply { mkdirs() }

    private fun todayName() = "$PREFIX${Fmt.fileDate()}.json"

    // ---- Folder ---------------------------------------------------------------------------------------------------

    val folderUri: Uri? get() = Settings.string(KEY_FOLDER)?.let { Uri.parse(it) }

    fun folderName(context: Context): String? = folderUri?.let { uri ->
        runCatching { DocumentFile.fromTreeUri(context, uri)?.name }.getOrNull() ?: uri.lastPathSegment
    }

    /** Takes over a folder picked with OpenDocumentTree and writes a fresh backup there. */
    fun setFolder(context: Context, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
        folderUri?.takeIf { it != uri }?.let { old -> runCatching { context.contentResolver.releasePersistableUriPermission(old, flags) } }
        Settings.set(KEY_FOLDER, uri.toString())
        Settings.set(KEY_LAST_FOLDER, 0L)
        lastError = null
        backupNow(context)
    }

    fun clearFolder(context: Context) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        folderUri?.let { runCatching { context.contentResolver.releasePersistableUriPermission(it, flags) } }
        Settings.set(KEY_FOLDER, null)
        Settings.set(KEY_LAST_FOLDER, 0L)
        lastError = null
    }

    /** Time of the last backup copied into the folder (epoch ms), null when none. */
    val lastFolderBackup: Long? get() = Settings.long(KEY_LAST_FOLDER).takeIf { it > 0 }

    /** Time of the newest local automatic backup (BackupService.lastAutoBackupDate). */
    fun lastAutoBackupDate(context: Context): Long? =
        localDir(context).listFiles()?.filter { it.name.startsWith(PREFIX) }?.maxOfOrNull { it.lastModified() }?.takeIf { it > 0 }

    // ---- Writing --------------------------------------------------------------------------------------------------

    /** At most one backup per day (call when the app becomes active). */
    fun autoBackupIfNeeded(context: Context) {
        val ctx = context.applicationContext
        val target = File(localDir(ctx), todayName())
        if (target.exists()) {
            // The local file exists; make sure the folder got today's copy as well.
            val last = lastFolderBackup
            if (folderUri != null && (last == null || Fmt.fileDate(ch.rolfwalker.nutrisight.core.Days.of(last)) != Fmt.fileDate())) {
                io.execute { mirror(ctx, target) }
            }
            return
        }
        write(ctx)
    }

    /** Keeps today's backup current: rewrites it when it is older than [minutes] (call when the app goes to background). */
    fun refreshBackup(context: Context, minutes: Long = 10) {
        val target = File(localDir(context), todayName())
        if (target.exists() && System.currentTimeMillis() - target.lastModified() < minutes * 60_000) return
        backupNow(context)
    }

    /** Writes a fresh backup of today right away (replaces today's file) and copies it into the folder. */
    fun backupNow(context: Context) = write(context.applicationContext)

    /** Snapshot on the calling (main) thread, encoding and file work in the background. */
    private fun write(ctx: Context) {
        val file = Backup.make(includePhotos = false)
        if (file.meals.isEmpty() && file.weights.isEmpty() && file.water.isEmpty()) return
        working = true
        io.execute {
            runCatching {
                val text = Backup.encode(file)
                val dir = localDir(ctx)
                val target = File(dir, todayName())
                val tmp = File(dir, "${target.name}.tmp")
                tmp.writeText(text)
                tmp.renameTo(target)
                cleanupLocal(dir)
                mirror(ctx, target)
            }
            main.post { working = false }
        }
    }

    private fun cleanupLocal(dir: File) {
        val files = dir.listFiles()?.filter { it.name.startsWith(PREFIX) && it.name.endsWith(".json") }?.sortedByDescending { it.name } ?: return
        files.drop(KEEP).forEach { it.delete() }
    }

    /** Copies a local backup into the chosen folder and removes old ones there (ICloudBackup.mirror). Background thread. */
    private fun mirror(ctx: Context, source: File) {
        val uri = folderUri ?: return
        val result = runCatching {
            val tree = DocumentFile.fromTreeUri(ctx, uri) ?: error("no folder")
            if (!tree.canWrite()) error("no access")
            val existing = tree.findFile(source.name)
            val doc = existing ?: tree.createFile("application/json", source.name) ?: error("create failed")
            val out = runCatching { ctx.contentResolver.openOutputStream(doc.uri, "wt") }.getOrNull()
                ?: ctx.contentResolver.openOutputStream(doc.uri, "w") ?: error("no stream")
            out.use { o -> source.inputStream().use { it.copyTo(o) } }
            val old = tree.listFiles().filter { (it.name ?: "").startsWith(PREFIX) && (it.name ?: "").endsWith(".json") }
                .sortedByDescending { it.name }.drop(KEEP)
            old.forEach { runCatching { it.delete() } }
        }
        main.post {
            if (result.isSuccess) {
                Settings.set(KEY_LAST_FOLDER, System.currentTimeMillis())
                lastError = null
            } else {
                lastError = "Der Sicherungsordner ist nicht erreichbar. Wähle ihn bitte erneut aus."
            }
        }
    }
}
