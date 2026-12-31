package app.caloriecount.backup

import app.caloriecount.data.db.EntrySource
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.HEIGHT_RANGE_IN
import app.caloriecount.domain.OTHER_GROUP
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Serving
import app.caloriecount.domain.Sex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

sealed interface DecodeResult {
    data class Ok(val file: BackupFile) : DecodeResult
    data object Invalid : DecodeResult
    data object NewerVersion : DecodeResult
}

fun backupFileName(date: LocalDate, auto: Boolean): String =
    "calorie-tracker-${if (auto) "auto" else "backup"}-$date.json"

object BackupCodec {
    private val TIME_FORMAT = Regex("""^\d{2}:\d{2}$""")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    fun decode(text: String): DecodeResult = try {
        val root = json.parseToJsonElement(text) as? JsonObject ?: return DecodeResult.Invalid
        val version = (root["formatVersion"] as? JsonPrimitive)?.int ?: return DecodeResult.Invalid
        when {
            version > BACKUP_FORMAT_VERSION -> DecodeResult.NewerVersion
            version < 1 -> DecodeResult.Invalid
            else -> {
                val file = json.decodeFromJsonElement(BackupFile.serializer(), root)
                if (isValid(file)) DecodeResult.Ok(file) else DecodeResult.Invalid
            }
        }
    } catch (e: IllegalArgumentException) { // SerializationException and NumberFormatException are subtypes
        DecodeResult.Invalid
    } catch (e: java.time.DateTimeException) {
        DecodeResult.Invalid
    }

    private fun isValid(f: BackupFile): Boolean {
        val entryDates = f.foodEntries.map { LocalDate.parse(it.date) }.toSet()
        if (f.foodEntries.any { it.calories < 0 }) return false
        // Amount changes recalculate the total from the label, so a mismatch would change history later.
        if (f.foodEntries.any {
                val total = Serving(it.labelCalories ?: it.calories, it.labelPer, it.amount).rawTotal()
                total == null || total.compareTo(it.calories.toBigDecimal()) != 0
            }
        ) return false
        if (f.foodEntries.any { it.portion != null && !(it.portion.isFinite() && it.portion > 0) }) return false
        f.foodEntries.forEach {
            Instant.parse(it.createdAt)
            EntrySource.valueOf(it.source)
        }
        if (f.foodEntries.map { it.id }.toSet().size != f.foodEntries.size) return false
        Instant.parse(f.exportedAt)

        val folderDates = f.foodFolders.associate { it.id to LocalDate.parse(it.date) }
        if (folderDates.size != f.foodFolders.size) return false
        f.foodFolders.forEach { Instant.parse(it.createdAt) }
        val inFolders = f.foodEntries.filter { it.folderId != null }
        if (inFolders.any { folderDates[it.folderId] != LocalDate.parse(it.date) }) return false
        if (folderDates.keys != inFolders.mapNotNull { it.folderId }.toSet()) return false // a folder without foods

        if (f.foodTags.map { it.id }.toSet().size != f.foodTags.size) return false
        if (f.foodTags.map { it.name.lowercase() }.toSet().size != f.foodTags.size) return false
        val groupNames = f.foodTagGroups.map { it.name.trim().lowercase() }
        if (f.foodTagGroups.map { it.id }.toSet().size != groupNames.size || groupNames.toSet().size != groupNames.size) return false
        if (groupNames.any { it.isEmpty() || it == OTHER_GROUP.lowercase() }) return false

        val fastDates = f.fastDays.map { LocalDate.parse(it) }
        if (fastDates.toSet().size != fastDates.size) return false
        if (fastDates.any { it in entryDates }) return false

        f.weights.forEach {
            LocalDate.parse(it.date)
            if (it.time != null) {
                if (!TIME_FORMAT.matches(it.time)) return false
                java.time.LocalTime.parse(it.time)
            }
        }
        if (f.weights.any { it.weightLb !in 50.0..1000.0 }) return false

        val goalDates = f.goals.map { LocalDate.parse(it.effectiveFrom) }
        if (goalDates.toSet().size != goalDates.size) return false
        if (f.goals.any { it.calories < 0 }) return false

        val gw = f.settings.goalWeightLb
        if (gw != null && !(gw.isFinite() && gw > 0)) return false

        // The age isn't checked, or a backup would stop restoring as its owner gets older.
        f.settings.bodyDetails?.let {
            if (it.heightIn !in HEIGHT_RANGE_IN) return false
            if (LocalDate.parse(it.birthday) > Instant.parse(f.exportedAt).atOffset(ZoneOffset.UTC).toLocalDate()) return false
            Sex.valueOf(it.sex)
            ActivityLevel.valueOf(it.activity)
            Pace.valueOf(it.pace)
        }
        return true
    }
}
