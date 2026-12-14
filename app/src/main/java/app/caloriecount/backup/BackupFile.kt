package app.caloriecount.backup

import kotlinx.serialization.Serializable

/** 2 added servings to food entries, 3 added folders. */
const val BACKUP_FORMAT_VERSION = 3

@Serializable
data class BackupFile(
    val formatVersion: Int,
    val exportedAt: String,
    val foodEntries: List<FoodEntryDto>,
    val fastDays: List<String>,
    val weights: List<WeightDto>,
    val goals: List<GoalDto>,
    val hiddenSuggestions: List<String>,
    val settings: SettingsDto,
    val foodFolders: List<FoodFolderDto> = emptyList(),
)

@Serializable
data class FoodEntryDto(
    val id: Long,
    val date: String,
    val name: String,
    val calories: Int,
    val source: String,
    val createdAt: String,
    /** Null in version 1 files, where an entry is one unit of [calories]. */
    val labelCalories: Int? = null,
    val labelPer: Double = 1.0,
    val amount: Double = 1.0,
    /** Null means the same as [amount]. */
    val portion: Double? = null,
    val folderId: Long? = null,
)

@Serializable data class FoodFolderDto(val id: Long, val date: String, val name: String, val createdAt: String)

@Serializable data class WeightDto(val date: String, val weightLb: Double)

@Serializable data class GoalDto(val effectiveFrom: String, val calories: Int)

@Serializable data class SettingsDto(val goalWeightLb: Double?, val autoBackupEnabled: Boolean)
