package app.caloriecount

import android.app.Application
import androidx.work.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class CalorieApp : Application(), Configuration.Provider {
    lateinit var container: AppContainer

    /** Process-lifetime scope for startup work that must not block [onCreate]. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.theme // starts reading it, so it's ready by the time the first screen needs it
        // Re-establish the auto-backup schedule after a restore or reinstall (idempotent: KEEP policy).
        appScope.launch {
            // Best effort: a settings/WorkManager failure must never crash the app (or unit tests
            // where WorkManager isn't usable).
            try {
                val s = container.settings.settings.first()
                container.scheduler.sync(s.autoBackupEnabled, hasFolder = s.backupFolderUri != null)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()
}
