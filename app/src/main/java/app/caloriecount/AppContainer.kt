package app.caloriecount

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.WorkManager
import app.caloriecount.backup.BackupRepository
import app.caloriecount.backup.BackupScheduler
import app.caloriecount.data.DayRepository
import app.caloriecount.data.GoalRepository
import app.caloriecount.data.SuggestionRepository
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.buildDatabase
import app.caloriecount.domain.Today
import app.caloriecount.llm.AnthropicCalorieEstimator
import app.caloriecount.llm.CalorieEstimator
import app.caloriecount.settings.AndroidKeystoreKeyProvider
import app.caloriecount.settings.ApiKeyStore
import app.caloriecount.settings.KeystoreApiKeyStore
import app.caloriecount.settings.SETTINGS_DATASTORE_NAME
import app.caloriecount.settings.SECURE_PREFS_NAME
import app.caloriecount.settings.SettingsStore

private val Context.settingsDataStore by preferencesDataStore(name = SETTINGS_DATASTORE_NAME)

class AppContainer(private val context: Context) {
    private val appContext = context.applicationContext

    val db: AppDatabase by lazy { buildDatabase(appContext) }
    val today: Today = Today.system
    val days: DayRepository by lazy { DayRepository(db, today) }
    val goals: GoalRepository by lazy { GoalRepository(db, today) }
    val weights: WeightRepository by lazy { WeightRepository(db) }
    val settings: SettingsStore by lazy { SettingsStore(appContext.settingsDataStore) }
    val apiKeys: ApiKeyStore by lazy {
        KeystoreApiKeyStore(
            appContext.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE),
            AndroidKeystoreKeyProvider(),
        )
    }
    val estimator: CalorieEstimator by lazy { AnthropicCalorieEstimator(apiKey = { apiKeys.get() }) }
    val suggestions: SuggestionRepository by lazy { SuggestionRepository(db, today) }
    val backups: BackupRepository by lazy { BackupRepository(db, settings) }
    val scheduler: BackupScheduler by lazy { BackupScheduler(WorkManager.getInstance(appContext)) }
}
