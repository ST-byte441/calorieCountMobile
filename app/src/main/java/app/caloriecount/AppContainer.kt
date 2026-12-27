package app.caloriecount

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.WorkManager
import app.caloriecount.backup.BackupRepository
import app.caloriecount.backup.BackupScheduler
import app.caloriecount.data.BodyRepository
import app.caloriecount.data.DayRepository
import app.caloriecount.data.FolderRepository
import app.caloriecount.data.OrderRepository
import app.caloriecount.data.GoalRepository
import app.caloriecount.data.SuggestionRepository
import app.caloriecount.data.TagRepository
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.buildDatabase
import app.caloriecount.domain.LocalClock
import app.caloriecount.domain.Today
import app.caloriecount.llm.AnthropicCalorieEstimator
import app.caloriecount.llm.CalorieEstimator
import app.caloriecount.settings.AndroidKeystoreKeyProvider
import app.caloriecount.settings.ApiKeyStore
import app.caloriecount.settings.AppSettings
import app.caloriecount.settings.Handedness
import app.caloriecount.settings.KeystoreApiKeyStore
import app.caloriecount.settings.SETTINGS_DATASTORE_NAME
import app.caloriecount.settings.SECURE_PREFS_NAME
import app.caloriecount.settings.SettingsStore
import app.caloriecount.settings.ThemeChoice
import app.caloriecount.update.ApkDownloader
import app.caloriecount.update.GitHubReleaseSource
import app.caloriecount.update.PackageApkInstaller
import app.caloriecount.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import okhttp3.OkHttpClient
import java.io.File

private val Context.settingsDataStore by preferencesDataStore(name = SETTINGS_DATASTORE_NAME)

/** The overrides let tests supply a manager that never reaches the network, a key store and an estimator. */
class AppContainer(
    private val context: Context,
    updatesOverride: UpdateManager? = null,
    apiKeysOverride: ApiKeyStore? = null,
    estimatorOverride: CalorieEstimator? = null,
) {
    private val appContext = context.applicationContext

    val db: AppDatabase by lazy { buildDatabase(appContext) }
    val today: Today = Today.system
    val clock: LocalClock = LocalClock.system
    val days: DayRepository by lazy { DayRepository(db, today) }
    val folders: FolderRepository by lazy { FolderRepository(db) }
    val order: OrderRepository by lazy { OrderRepository(db) }
    val tags: TagRepository by lazy { TagRepository(db) }
    /** Ids of the folders shown open. In memory only, so folders start closed. */
    val openFolders = MutableStateFlow<Set<Long>>(emptySet())
    /** Held for the app's life, so each day's screen starts with the owner's hand rather than the default. */
    val handedness: StateFlow<Handedness> by lazy {
        settings.settings.map { it.handedness }
            .stateIn(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), SharingStarted.Eagerly, Handedness.RIGHT)
    }
    /** Null until the settings file has been read. Read off the main thread, because [MainActivity] waits for it at launch. */
    val theme: StateFlow<ThemeChoice?> by lazy {
        settings.settings.map<AppSettings, ThemeChoice?> { it.theme }
            .catch { emit(ThemeChoice.LIGHT) }
            .stateIn(CoroutineScope(SupervisorJob() + Dispatchers.IO), SharingStarted.Eagerly, null)
    }
    val goals: GoalRepository by lazy { GoalRepository(db, today) }
    val weights: WeightRepository by lazy { WeightRepository(db) }
    val body: BodyRepository by lazy { BodyRepository(settings, weights) }
    val settings: SettingsStore by lazy { SettingsStore(appContext.settingsDataStore) }
    val apiKeys: ApiKeyStore by lazy {
        apiKeysOverride ?: KeystoreApiKeyStore(
            appContext.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE),
            AndroidKeystoreKeyProvider(),
        )
    }
    val estimator: CalorieEstimator by lazy { estimatorOverride ?: AnthropicCalorieEstimator(apiKey = { apiKeys.get() }) }
    val suggestions: SuggestionRepository by lazy { SuggestionRepository(db, today) }
    val backups: BackupRepository by lazy { BackupRepository(db, settings) }
    val scheduler: BackupScheduler by lazy { BackupScheduler(WorkManager.getInstance(appContext)) }
    val apkInstaller: PackageApkInstaller by lazy { PackageApkInstaller(appContext) }
    val updates: UpdateManager by lazy { updatesOverride ?: buildUpdateManager() }

    private fun buildUpdateManager(): UpdateManager {
        val client = OkHttpClient()
        val debuggable = appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        return UpdateManager(
            source = GitHubReleaseSource(client),
            downloader = ApkDownloader(client, File(appContext.cacheDir, "updates")),
            installer = apkInstaller,
            settings = settings,
            installedVersion = appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName.orEmpty(),
            // Debug builds are signed with another key, so a published update could never install over them.
            autoCheckAllowed = !debuggable,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        )
    }
}
