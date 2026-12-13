package app.caloriecount.backup

import app.caloriecount.domain.Today
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.LocalDate

private val AUTO_NAME = Regex("""calorie-tracker-auto-(\d{4}-\d{2}-\d{2})\.json""")

/** Auto-backup file names to delete, keeping the [keep] newest by date. Other files are ignored. */
fun autoBackupsToPrune(names: List<String>, keep: Int = 5): List<String> =
    names.mapNotNull { n ->
        AUTO_NAME.matchEntire(n)?.let { m ->
            runCatching { LocalDate.parse(m.groupValues[1]) }.getOrNull()?.let { it to n }
        }
    }.sortedByDescending { it.first }.drop(keep).map { it.second }

sealed interface AutoBackupOutcome {
    data object Success : AutoBackupOutcome
    data class Failed(val message: String) : AutoBackupOutcome
}

class AutoBackupRunner(
    private val backups: BackupRepository,
    private val settings: SettingsStore,
    private val today: Today,
    private val clock: () -> Instant,
) {
    /** [folderConfigured] = a folder URI is saved; a null [folder] then means it could not be opened. */
    suspend fun run(folder: BackupFolder?, folderConfigured: Boolean = false): AutoBackupOutcome {
        if (folder == null) {
            if (!folderConfigured) return AutoBackupOutcome.Failed("Choose a backup folder")
            settings.recordBackupFailure(FAILURE_MESSAGE)
            return AutoBackupOutcome.Failed(FAILURE_MESSAGE)
        }
        return try {
            val now = clock()
            val text = BackupCodec.encode(backups.snapshot(now))
            folder.write(backupFileName(today.date(), auto = true), text.toByteArray(Charsets.UTF_8))
            autoBackupsToPrune(folder.listFileNames()).forEach { folder.delete(it) }
            settings.recordBackupSuccess(now)
            AutoBackupOutcome.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            settings.recordBackupFailure(FAILURE_MESSAGE)
            AutoBackupOutcome.Failed(FAILURE_MESSAGE)
        }
    }

    private companion object {
        const val FAILURE_MESSAGE = "Automatic backup failed: choose the folder again."
    }
}
