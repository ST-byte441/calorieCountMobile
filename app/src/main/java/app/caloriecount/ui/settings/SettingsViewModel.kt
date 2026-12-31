package app.caloriecount.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.backup.BackupCodec
import app.caloriecount.backup.BackupRepository
import app.caloriecount.backup.DecodeResult
import app.caloriecount.backup.SettingsRestoreException
import app.caloriecount.data.BodyRepository
import app.caloriecount.data.BodyState
import app.caloriecount.data.GoalRepository
import app.caloriecount.data.GroupResult
import app.caloriecount.data.TagRepository
import app.caloriecount.data.TagResult
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import app.caloriecount.domain.Today
import app.caloriecount.settings.ApiKeyStore
import app.caloriecount.settings.AppSettings
import app.caloriecount.settings.Handedness
import app.caloriecount.settings.SettingsStore
import app.caloriecount.settings.ThemeChoice
import app.caloriecount.ui.weight.parseWeightInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Instant

const val INVALID_BACKUP_MESSAGE = "This file isn't a valid backup. Nothing was changed."
const val NEWER_BACKUP_MESSAGE = "This backup is from a newer version of the app. Nothing was changed."

/** Parses a user-typed calorie goal (trims, ignores thousands commas); null unless within 500..10000. */
fun parseGoalInput(s: String): Int? = s.trim().replace(",", "").toIntOrNull()?.takeIf { it in 500..10000 }

class SettingsViewModel(
    private val goals: GoalRepository,
    private val settingsStore: SettingsStore,
    private val apiKeys: ApiKeyStore,
    private val backups: BackupRepository,
    private val tagRepo: TagRepository,
    private val syncBackups: (enabled: Boolean, hasFolder: Boolean) -> Unit,
    private val runBackupNow: () -> Unit,
    bodyRepo: BodyRepository,
    private val today: Today,
    private val now: () -> Instant = Instant::now,
) : ViewModel(), TagActions {
    val settings: StateFlow<AppSettings> =
        settingsStore.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val currentGoal: StateFlow<Int> =
        goals.observeCurrentGoal().stateIn(viewModelScope, SharingStarted.Eagerly, 2000)

    private val date = MutableStateFlow(today.date())

    /** Null until it has been read. */
    val body: StateFlow<BodyState?> = bodyRepo.observe(date).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val tags: StateFlow<List<FoodTag>> =
        tagRepo.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val tagGroups: StateFlow<List<FoodTagGroup>> =
        tagRepo.observeGroups().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** [id] null adds a tag. The result is for the dialog to show; OK means it was saved. */
    override suspend fun saveTag(id: Long?, emoji: String, name: String, groupId: Long?): TagResult =
        if (id == null) tagRepo.add(emoji, name, groupId) else tagRepo.update(id, emoji, name, groupId)

    override fun deleteTag(id: Long) { viewModelScope.launch { tagRepo.delete(id) } }

    override fun moveTag(id: Long, delta: Int) { viewModelScope.launch { tagRepo.moveBy(id, delta) } }

    override fun addSuggestedTags(names: Set<String>) { viewModelScope.launch { tagRepo.addSuggested(names) } }

    /** [id] null adds a group. */
    override suspend fun saveTagGroup(id: Long?, name: String): GroupResult =
        if (id == null) tagRepo.addGroup(name) else tagRepo.renameGroup(id, name)

    override fun deleteTagGroup(id: Long) { viewModelScope.launch { tagRepo.deleteGroup(id) } }

    override fun moveTagGroup(id: Long, delta: Int) { viewModelScope.launch { tagRepo.moveGroupBy(id, delta) } }

    private val _apiKeyLabel = MutableStateFlow(maskApiKey(apiKeys.get()))
    /** "Saved ••••1234" or null when no key is stored. */
    val apiKeyLabel: StateFlow<String?> = _apiKeyLabel

    private val _goalError = MutableStateFlow<String?>(null)
    val goalError: StateFlow<String?> = _goalError

    private val _goalWeightError = MutableStateFlow<String?>(null)
    val goalWeightError: StateFlow<String?> = _goalWeightError

    private val _importState = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _importState

    private val _exportMessage = MutableStateFlow<String?>(null)
    val exportMessage: StateFlow<String?> = _exportMessage

    fun setGoal(input: String): Boolean {
        val v = parseGoalInput(input)
        if (v == null) {
            _goalError.value = "Enter a goal between 500 and 10,000 Calories."
            return false
        }
        _goalError.value = null
        viewModelScope.launch { goals.setGoal(v) }
        return true
    }

    /** Changes the goal the same way as typing it: from today on. */
    fun useSuggestedGoal() {
        val calories = body.value?.numbers?.suggestion?.calories ?: return
        _goalError.value = null
        viewModelScope.launch { goals.setGoal(calories) }
    }

    /** The app can stay open past midnight, and into a birthday. */
    fun onResume() { date.value = today.date() }

    fun setGoalWeight(input: String) {
        if (input.isBlank()) {
            _goalWeightError.value = null
            viewModelScope.launch { settingsStore.setGoalWeight(null) }
            return
        }
        val w = parseWeightInput(input)
        if (w == null) {
            _goalWeightError.value = "Enter a weight between 50 and 1,000 lb."
            return
        }
        _goalWeightError.value = null
        viewModelScope.launch { settingsStore.setGoalWeight(w) }
    }

    fun clearGoalError() { _goalError.value = null }

    fun clearGoalWeightError() { _goalWeightError.value = null }

    fun saveApiKey(key: String) {
        val k = key.trim()
        if (k.isEmpty()) return
        apiKeys.set(k)
        _apiKeyLabel.value = maskApiKey(k)
    }

    fun clearApiKey() {
        apiKeys.clear()
        _apiKeyLabel.value = null
    }

    suspend fun exportTo(out: OutputStream) {
        try {
            val text = BackupCodec.encode(backups.snapshot(now()))
            withContext(Dispatchers.IO) {
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            _exportMessage.value = "Backup exported."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _exportMessage.value = "Export failed. Nothing was saved."
        }
    }

    fun reportExportFailure() { _exportMessage.value = "Export failed. Nothing was saved." }

    fun reportFolderFailure() { _exportMessage.value = "Couldn't get access to that folder. Choose another folder." }

    fun clearExportMessage() { _exportMessage.value = null }

    fun onImportFileRead(text: String) {
        _importState.value = try {
            when (val r = BackupCodec.decode(text)) {
                is DecodeResult.Ok -> ImportState.Confirm(r.file, previewText(backups.preview(r.file)))
                DecodeResult.Invalid -> ImportState.Message(INVALID_BACKUP_MESSAGE)
                DecodeResult.NewerVersion -> ImportState.Message(NEWER_BACKUP_MESSAGE)
            }
        } catch (e: Exception) {
            ImportState.Message(INVALID_BACKUP_MESSAGE)
        }
    }

    fun confirmImport() {
        val confirm = _importState.value as? ImportState.Confirm ?: return
        _importState.value = ImportState.Importing
        viewModelScope.launch {
            _importState.value = try {
                backups.replaceAll(confirm.file)
                val hasFolder = settingsStore.settings.first().backupFolderUri != null
                try { syncBackups(confirm.file.settings.autoBackupEnabled, hasFolder) } catch (_: Exception) { }
                ImportState.Message("Import complete.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: SettingsRestoreException) {
                val hasFolder = try { settingsStore.settings.first().backupFolderUri != null } catch (_: Exception) { false }
                try { syncBackups(settingsStore.settings.first().autoBackupEnabled, hasFolder) } catch (_: Exception) { }
                ImportState.Message("Import finished, but some settings could not be restored.")
            } catch (e: Exception) {
                ImportState.Message("Import failed. Nothing was changed.")
            }
        }
    }

    fun cancelImport() { _importState.value = ImportState.Idle }

    fun dismissImportMessage() { _importState.update { if (it is ImportState.Message) ImportState.Idle else it } }

    fun onFolderChosen(uri: String) {
        viewModelScope.launch {
            settingsStore.setBackupFolder(uri)
            val enabled = settingsStore.settings.first().autoBackupEnabled
            syncBackups(enabled, true)
            runBackupNow()
        }
    }

    fun setHandedness(h: Handedness) { viewModelScope.launch { settingsStore.setHandedness(h) } }

    fun setTheme(choice: ThemeChoice) { viewModelScope.launch { settingsStore.setTheme(choice) } }

    fun setAutoBackup(on: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoBackupEnabled(on)
            syncBackups(on, settingsStore.settings.first().backupFolderUri != null)
        }
    }
}
