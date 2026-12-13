package app.caloriecount.backup

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.caloriecount.CalorieApp
import kotlinx.coroutines.flow.first
import java.time.Instant

class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as CalorieApp).container
        val uri = c.settings.settings.first().backupFolderUri
        val folder = uri?.let { runCatching { SafBackupFolder(applicationContext, Uri.parse(it)) }.getOrNull() }
        AutoBackupRunner(c.backups, c.settings, c.today, Instant::now).run(folder, folderConfigured = uri != null)
        return Result.success() // failures are recorded in settings, not retried
    }
}
