package app.caloriecount.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Sex
import app.caloriecount.update.Release
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate

/** Which hand the owner uses. The drag handle on Today goes on the other side, away from the thumb. */
enum class Handedness { RIGHT, LEFT }

/** The look the owner picked. [MATCH_PHONE] is Light or Dark, whichever the phone is using. Saved by name. */
enum class ThemeChoice { MATCH_PHONE, LIGHT, DARK, LAVENDER, WARM, GLASS }

data class AppSettings(
    val goalWeightLb: Double? = null,
    val autoBackupEnabled: Boolean = true,
    val backupFolderUri: String? = null,
    val lastBackupAt: Instant? = null,
    val lastBackupError: String? = null,
    val backupBannerDismissed: Boolean = false,
    val autoUpdateCheck: Boolean = true,
    val lastUpdateCheckAt: Instant? = null,
    val dismissedUpdateVersion: String? = null,
    /** What the last update check found, so it can be offered again without another request. */
    val cachedRelease: Release? = null,
    /** Kept on the phone only; not in backups. */
    val handedness: Handedness = Handedness.RIGHT,
    /** Kept on the phone only; not in backups. */
    val theme: ThemeChoice = ThemeChoice.LIGHT,
    /** For the goal suggestion. Null until all of them are filled in. */
    val bodyDetails: BodyDetails? = null,
)

/** DataStore file name; backup rules reference datastore/settings.preferences_pb. */
const val SETTINGS_DATASTORE_NAME = "settings"

class SettingsStore(private val dataStore: DataStore<Preferences>) {
    val settings: Flow<AppSettings> = dataStore.data.map { p ->
        AppSettings(
            goalWeightLb = p[GOAL_WEIGHT],
            autoBackupEnabled = p[AUTO_BACKUP] ?: true,
            backupFolderUri = p[FOLDER_URI],
            lastBackupAt = p[LAST_BACKUP_AT]?.let(Instant::ofEpochMilli),
            lastBackupError = p[LAST_ERROR],
            backupBannerDismissed = p[BANNER_DISMISSED] ?: false,
            autoUpdateCheck = p[AUTO_UPDATE_CHECK] ?: true,
            lastUpdateCheckAt = p[LAST_UPDATE_CHECK_AT]?.let(Instant::ofEpochMilli),
            dismissedUpdateVersion = p[DISMISSED_UPDATE],
            cachedRelease = p[CACHED_RELEASE]?.let {
                try { json.decodeFromString<Release>(it) } catch (_: SerializationException) { null }
            },
            handedness = p[HANDEDNESS]?.let { v -> Handedness.entries.firstOrNull { it.name == v } } ?: Handedness.RIGHT,
            theme = p[THEME]?.let { v -> ThemeChoice.entries.firstOrNull { it.name == v } } ?: ThemeChoice.LIGHT,
            bodyDetails = readBodyDetails(p),
        )
    }

    suspend fun setGoalWeight(lb: Double?) {
        dataStore.edit { if (lb == null) it.remove(GOAL_WEIGHT) else it[GOAL_WEIGHT] = lb }
    }

    suspend fun setAutoBackupEnabled(on: Boolean) {
        dataStore.edit { it[AUTO_BACKUP] = on }
    }

    suspend fun setBackupFolder(uri: String?) {
        dataStore.edit { if (uri == null) it.remove(FOLDER_URI) else it[FOLDER_URI] = uri }
    }

    suspend fun recordBackupSuccess(at: Instant) {
        dataStore.edit {
            it[LAST_BACKUP_AT] = at.toEpochMilli()
            it.remove(LAST_ERROR)
            it[BANNER_DISMISSED] = false
        }
    }

    suspend fun recordBackupFailure(message: String) {
        dataStore.edit {
            it[LAST_ERROR] = message
            it[BANNER_DISMISSED] = false
        }
    }

    suspend fun dismissBackupBanner() {
        dataStore.edit { it[BANNER_DISMISSED] = true }
    }

    suspend fun setAutoUpdateCheck(on: Boolean) {
        dataStore.edit { it[AUTO_UPDATE_CHECK] = on }
    }

    suspend fun recordUpdateCheck(at: Instant, release: Release?) {
        dataStore.edit {
            it[LAST_UPDATE_CHECK_AT] = at.toEpochMilli()
            if (release == null) it.remove(CACHED_RELEASE) else it[CACHED_RELEASE] = json.encodeToString(release)
        }
    }

    suspend fun dismissUpdate(version: String) {
        dataStore.edit { it[DISMISSED_UPDATE] = version }
    }

    suspend fun setHandedness(h: Handedness) {
        dataStore.edit { it[HANDEDNESS] = h.name }
    }

    suspend fun setTheme(choice: ThemeChoice) {
        dataStore.edit { it[THEME] = choice.name }
    }

    suspend fun setBodyDetails(details: BodyDetails?) {
        dataStore.edit {
            if (details == null) {
                listOf(BODY_HEIGHT, BODY_BIRTHDAY, BODY_SEX, BODY_ACTIVITY, BODY_PACE).forEach { key -> it.remove(key) }
            } else {
                it[BODY_HEIGHT] = details.heightIn
                it[BODY_BIRTHDAY] = details.birthday.toString()
                it[BODY_SEX] = details.sex.name
                it[BODY_ACTIVITY] = details.activity.name
                it[BODY_PACE] = details.pace.name
            }
        }
    }

    private fun readBodyDetails(p: Preferences): BodyDetails? {
        return BodyDetails(
            heightIn = p[BODY_HEIGHT] ?: return null,
            birthday = try { LocalDate.parse(p[BODY_BIRTHDAY] ?: return null) } catch (_: DateTimeException) { return null },
            sex = Sex.entries.firstOrNull { it.name == p[BODY_SEX] } ?: return null,
            activity = ActivityLevel.entries.firstOrNull { it.name == p[BODY_ACTIVITY] } ?: return null,
            pace = Pace.entries.firstOrNull { it.name == p[BODY_PACE] } ?: return null,
        )
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check")
        val LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
        val DISMISSED_UPDATE = stringPreferencesKey("dismissed_update_version")
        val CACHED_RELEASE = stringPreferencesKey("cached_release")
        val GOAL_WEIGHT = doublePreferencesKey("goal_weight_lb")
        val AUTO_BACKUP = booleanPreferencesKey("auto_backup_enabled")
        val FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val LAST_ERROR = stringPreferencesKey("last_backup_error")
        val BANNER_DISMISSED = booleanPreferencesKey("backup_banner_dismissed")
        val HANDEDNESS = stringPreferencesKey("handedness")
        val THEME = stringPreferencesKey("theme")
        val BODY_HEIGHT = intPreferencesKey("body_height_in")
        val BODY_BIRTHDAY = stringPreferencesKey("body_birthday")
        val BODY_SEX = stringPreferencesKey("body_sex")
        val BODY_ACTIVITY = stringPreferencesKey("body_activity")
        val BODY_PACE = stringPreferencesKey("body_pace")
    }
}
