package app.caloriecount.backup

import kotlinx.serialization.Serializable

const val BACKUP_FORMAT_VERSION = 1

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
)

@Serializable
data class FoodEntryDto(
    val id: Long,
    val date: String,
    val name: String,
    val calories: Int,
    val source: String,
    val createdAt: String,
)

@Serializable data class WeightDto(val date: String, val weightLb: Double)

@Serializable data class GoalDto(val effectiveFrom: String, val calories: Int)

@Serializable data class SettingsDto(val goalWeightLb: Double?, val autoBackupEnabled: Boolean)
