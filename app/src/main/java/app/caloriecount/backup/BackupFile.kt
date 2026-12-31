package app.caloriecount.backup

import kotlinx.serialization.Serializable

/**
 * 2 added servings to food entries, 3 added folders, 4 added positions and tags, 5 added weigh-in times, 6 added body details,
 * 7 added tag groups.
 */
const val BACKUP_FORMAT_VERSION = 7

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
    val foodTags: List<FoodTagDto> = emptyList(),
    val foodTagGroups: List<FoodTagGroupDto> = emptyList(),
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
    /** Null in files before version 4: restore numbers the day by time added. */
    val position: Int? = null,
    val tagId: Long? = null,
)

@Serializable
data class FoodFolderDto(val id: Long, val date: String, val name: String, val createdAt: String, val position: Int? = null)

@Serializable data class FoodTagDto(val id: Long, val emoji: String, val name: String, val position: Int, val groupId: Long? = null)

@Serializable data class FoodTagGroupDto(val id: Long, val name: String, val position: Int)

@Serializable data class WeightDto(val date: String, val weightLb: Double, val time: String? = null)

@Serializable data class GoalDto(val effectiveFrom: String, val calories: Int)

/** The enums are saved by name. */
@Serializable
data class BodyDetailsDto(val heightIn: Int, val birthday: String, val sex: String, val activity: String, val pace: String)

@Serializable
data class SettingsDto(val goalWeightLb: Double?, val autoBackupEnabled: Boolean, val bodyDetails: BodyDetailsDto? = null)
