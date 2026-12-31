package app.caloriecount.backup

import androidx.room.withTransaction
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.CalorieGoal
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FastDay
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import app.caloriecount.data.db.HiddenSuggestion
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.DEFAULT_GROUPS
import app.caloriecount.domain.Pace
import app.caloriecount.domain.ORIGINAL_TAGS
import app.caloriecount.domain.Sex
import app.caloriecount.domain.inShownOrder
import app.caloriecount.domain.originalGroupName
import app.caloriecount.domain.timeAddedPositions
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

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
                        it.labelCalories, it.labelPer, it.amount, it.portion, it.folderId, it.position, it.tagId,
                    )
                },
                fastDays = db.fastDayDao().all().map { it.date.toString() },
                weights = db.weightDao().all().map { WeightDto(it.date.toString(), it.weightLb, it.minuteOfDay?.let(::minuteToTime)) },
                goals = db.goalDao().all().map { GoalDto(it.effectiveFrom.toString(), it.calories) },
                hiddenSuggestions = db.suggestionDao().allHidden().map { it.normalizedName },
                settings = SettingsDto(
                    s.goalWeightLb, s.autoBackupEnabled,
                    s.bodyDetails?.let { BodyDetailsDto(it.heightIn, it.birthday.toString(), it.sex.name, it.activity.name, it.pace.name) },
                ),
                foodFolders = db.folderDao().all().map { FoodFolderDto(it.id, it.date.toString(), it.name, it.createdAt.toString(), it.position) },
                foodTags = db.tagDao().all().map { FoodTagDto(it.id, it.emoji, it.name, it.position, it.groupId) },
                foodTagGroups = db.tagDao().allGroups().map { FoodTagGroupDto(it.id, it.name, it.position) },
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
        // Files from before groups are grouped as an updated install is.
        val hasGroups = file.formatVersion >= 7
        val groups = if (hasGroups) {
            file.foodTagGroups.sortedBy { it.position }.mapIndexed { i, g -> FoodTagGroup(g.id, g.name, i) }
        } else {
            DEFAULT_GROUPS.mapIndexed { i, g -> FoodTagGroup(i + 1L, g.name, i) }
        }
        val fileTags = if (file.formatVersion < 4) {
            ORIGINAL_TAGS.mapIndexed { i, (emoji, name) -> FoodTag(i + 1L, emoji, name, i) }
        } else {
            file.foodTags.map { FoodTag(it.id, it.emoji, it.name, it.position, it.groupId) }
        }
        val tags = inShownOrder(
            if (hasGroups) fileTags else fileTags.map { t -> t.copy(groupId = originalGroupName(t.name)?.let { n -> groups.first { it.name == n }.id }) },
            groups,
        )
        val tagIds = tags.map { it.id }.toSet()
        var folders = file.foodFolders.map {
            FoodFolder(it.id, LocalDate.parse(it.date), it.name, Instant.parse(it.createdAt), it.position ?: 0)
        }
        var foods = file.foodEntries.map {
            FoodEntry(
                it.id, LocalDate.parse(it.date), it.name, it.calories, EntrySource.valueOf(it.source), Instant.parse(it.createdAt),
                it.labelCalories ?: it.calories, it.labelPer, it.amount, it.portion ?: it.amount, it.folderId,
                it.position ?: 0, it.tagId?.takeIf { id -> id in tagIds },
            )
        }
        // A day with any unnumbered item is numbered by time added, so no day ends up half and half.
        val unnumbered = file.foodEntries.filter { it.position == null }.map { it.date } +
            file.foodFolders.filter { it.position == null }.map { it.date }
        if (unnumbered.isNotEmpty()) {
            val dates = unnumbered.map { LocalDate.parse(it) }.toSet()
            val (numberedFoods, numberedFolders) = timeAddedPositions(foods.filter { it.date in dates }, folders.filter { it.date in dates })
            val foodPos = numberedFoods.associate { it.id to it.position }
            val folderPos = numberedFolders.associate { it.id to it.position }
            foods = foods.map { f -> foodPos[f.id]?.let { f.copy(position = it) } ?: f }
            folders = folders.map { f -> folderPos[f.id]?.let { f.copy(position = it) } ?: f }
        }
        db.withTransaction {
            db.foodDao().deleteAll()
            db.folderDao().deleteAll()
            db.tagDao().deleteAll()
            db.tagDao().deleteAllGroups()
            db.fastDayDao().deleteAll()
            db.weightDao().deleteAll()
            db.goalDao().deleteAll()
            db.suggestionDao().deleteAllHidden()

            db.tagDao().insertAllGroups(groups)
            db.tagDao().insertAll(tags)
            db.folderDao().insertAll(folders)
            db.foodDao().insertAll(foods)
            db.fastDayDao().insertAll(file.fastDays.map { FastDay(LocalDate.parse(it)) })
            db.weightDao().insertAll(file.weights.map { WeightLog(id = 0, date = LocalDate.parse(it.date), minuteOfDay = it.time?.let(::timeToMinute), weightLb = it.weightLb) })
            db.goalDao().insertAll(file.goals.map { CalorieGoal(LocalDate.parse(it.effectiveFrom), it.calories) })
            db.suggestionDao().insertAllHidden(file.hiddenSuggestions.map { HiddenSuggestion(it) })
        }
        try {
            settings.setGoalWeight(file.settings.goalWeightLb)
            settings.setAutoBackupEnabled(file.settings.autoBackupEnabled)
            // Older files say nothing about body details, so the ones on the phone stay.
            if (file.formatVersion >= 6) {
                settings.setBodyDetails(file.settings.bodyDetails?.let {
                    BodyDetails(
                        it.heightIn, LocalDate.parse(it.birthday), Sex.valueOf(it.sex),
                        ActivityLevel.valueOf(it.activity), Pace.valueOf(it.pace),
                    )
                })
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw SettingsRestoreException(e)
        }
    }
}

/** "HH:mm" with ASCII digits whatever the device locale (LocalTime.toString is locale-independent). */
internal fun minuteToTime(minuteOfDay: Int): String = LocalTime.ofSecondOfDay(minuteOfDay * 60L).toString()

internal fun timeToMinute(time: String): Int = LocalTime.parse(time).let { it.hour * 60 + it.minute }
