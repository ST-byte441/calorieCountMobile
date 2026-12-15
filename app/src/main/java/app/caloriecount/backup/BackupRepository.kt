package app.caloriecount.backup

import androidx.room.withTransaction
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.CalorieGoal
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FastDay
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import app.caloriecount.data.db.HiddenSuggestion
import app.caloriecount.data.db.WeightEntry
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate

data class ImportPreview(
    val foodEntries: Int,
    val weighIns: Int,
    val fastDays: Int,
    val firstDate: LocalDate?,
    val lastDate: LocalDate?,
)

/** Thrown by [BackupRepository.replaceAll] when the database was replaced but settings could not be restored. */
class SettingsRestoreException(cause: Throwable) : Exception(cause)

class BackupRepository(private val db: AppDatabase, private val settings: SettingsStore) {

    suspend fun snapshot(now: Instant): BackupFile {
        val s = settings.settings.first()
        return db.withTransaction {
            BackupFile(
                formatVersion = BACKUP_FORMAT_VERSION,
                exportedAt = now.toString(),
                foodEntries = db.foodDao().all().map {
                    FoodEntryDto(
                        it.id, it.date.toString(), it.name, it.calories, it.source.name, it.createdAt.toString(),
                        it.labelCalories, it.labelPer, it.amount, it.portion, it.folderId,
                    )
                },
                fastDays = db.fastDayDao().all().map { it.date.toString() },
                weights = db.weightDao().all().map { WeightDto(it.date.toString(), it.weightLb) },
                goals = db.goalDao().all().map { GoalDto(it.effectiveFrom.toString(), it.calories) },
                hiddenSuggestions = db.suggestionDao().allHidden().map { it.normalizedName },
                settings = SettingsDto(s.goalWeightLb, s.autoBackupEnabled),
                foodFolders = db.folderDao().all().map { FoodFolderDto(it.id, it.date.toString(), it.name, it.createdAt.toString()) },
            )
        }
    }

    fun preview(file: BackupFile): ImportPreview {
        val dates = file.foodEntries.map { LocalDate.parse(it.date) } +
            file.weights.map { LocalDate.parse(it.date) } +
            file.fastDays.map { LocalDate.parse(it) }
        return ImportPreview(
            foodEntries = file.foodEntries.size,
            weighIns = file.weights.size,
            fastDays = file.fastDays.size,
            firstDate = dates.minOrNull(),
            lastDate = dates.maxOrNull(),
        )
    }

    /** Replaces all data. The file must come from [BackupCodec.decode]. API key and device-specific settings are untouched. */
    suspend fun replaceAll(file: BackupFile) {
        db.withTransaction {
            db.foodDao().deleteAll()
            db.folderDao().deleteAll()
            db.fastDayDao().deleteAll()
            db.weightDao().deleteAll()
            db.goalDao().deleteAll()
            db.suggestionDao().deleteAllHidden()

            db.folderDao().insertAll(file.foodFolders.map {
                FoodFolder(it.id, LocalDate.parse(it.date), it.name, Instant.parse(it.createdAt))
            })
            db.foodDao().insertAll(file.foodEntries.map {
                FoodEntry(
                    it.id, LocalDate.parse(it.date), it.name, it.calories, EntrySource.valueOf(it.source), Instant.parse(it.createdAt),
                    it.labelCalories ?: it.calories, it.labelPer, it.amount, it.portion ?: it.amount, it.folderId,
                )
            })
            db.fastDayDao().insertAll(file.fastDays.map { FastDay(LocalDate.parse(it)) })
            db.weightDao().insertAll(file.weights.map { WeightEntry(LocalDate.parse(it.date), it.weightLb) })
            db.goalDao().insertAll(file.goals.map { CalorieGoal(LocalDate.parse(it.effectiveFrom), it.calories) })
            db.suggestionDao().insertAllHidden(file.hiddenSuggestions.map { HiddenSuggestion(it) })
        }
        try {
            settings.setGoalWeight(file.settings.goalWeightLb)
            settings.setAutoBackupEnabled(file.settings.autoBackupEnabled)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw SettingsRestoreException(e)
        }
    }
}
