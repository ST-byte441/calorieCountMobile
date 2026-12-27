package app.caloriecount.ui.settings

import app.caloriecount.backup.BackupFile
import app.caloriecount.backup.ImportPreview
import app.caloriecount.settings.AppSettings
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthDay = DateTimeFormatter.ofPattern("MMM d", Locale.US)
internal val fullDate: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

fun shouldShowBackupBanner(s: AppSettings): Boolean = s.lastBackupError != null && !s.backupBannerDismissed

fun lastBackupText(s: AppSettings, zone: ZoneId): String = when {
    s.backupFolderUri == null -> "Choose a folder to turn on automatic backups."
    s.lastBackupAt == null -> "No automatic backup yet"
    else -> "Last backup: " + monthDay.format(s.lastBackupAt.atZone(zone))
}

private fun plural(n: Int, one: String, many: String) = "${"%,d".format(Locale.US, n)} ${if (n == 1) one else many}"

fun previewText(p: ImportPreview): String {
    val counts = listOf(
        plural(p.foodEntries, "food entry", "food entries"),
        plural(p.weighIns, "weigh-in", "weigh-ins"),
        plural(p.fastDays, "fast day", "fast days"),
    ).joinToString(", ")
    val range = if (p.firstDate != null && p.lastDate != null) {
        ", ${fullDate.format(p.firstDate)} to ${fullDate.format(p.lastDate)}"
    } else ""
    return "$counts$range. This replaces all current data."
}

sealed interface ImportState {
    data object Idle : ImportState
    data class Confirm(val file: BackupFile, val text: String) : ImportState
    data object Importing : ImportState
    data class Message(val text: String) : ImportState
}

/** "Saved ••••" plus the last 4 characters; never the full key. */
fun maskApiKey(key: String?): String? = key?.takeIf { it.isNotEmpty() }?.let { "Saved ••••" + it.takeLast(4) }
