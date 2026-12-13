package app.caloriecount.backup

import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class BackupScheduler(private val workManager: WorkManager) {
    fun sync(enabled: Boolean, hasFolder: Boolean) {
        if (enabled && hasFolder) {
            workManager.enqueueUniquePeriodicWork(
                PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<BackupWorker>(7, TimeUnit.DAYS).build(),
            )
        } else {
            workManager.cancelUniqueWork(PERIODIC)
        }
    }

    fun runNow() {
        workManager.enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<BackupWorker>().build())
    }

    private companion object {
        const val PERIODIC = "auto-backup"
        const val NOW = "auto-backup-now"
    }
}
