package app.caloriecount.ui.settings

import app.caloriecount.backup.ImportPreview
import app.caloriecount.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class BackupTextTest {
    @Test fun bannerLogic() {
        assertFalse(shouldShowBackupBanner(AppSettings()))
        assertFalse(shouldShowBackupBanner(AppSettings(backupBannerDismissed = true)))
        assertTrue(shouldShowBackupBanner(AppSettings(lastBackupError = "x")))
        assertFalse(shouldShowBackupBanner(AppSettings(lastBackupError = "x", backupBannerDismissed = true)))
    }

    @Test fun lastBackupTextCases() {
        val zone = ZoneId.of("America/New_York")
        assertEquals("Choose a folder to turn on automatic backups.", lastBackupText(AppSettings(), zone))
        assertEquals("No automatic backup yet", lastBackupText(AppSettings(backupFolderUri = "content://x"), zone))
        assertEquals(
            "Last backup: Dec 10",
            lastBackupText(AppSettings(backupFolderUri = "content://x", lastBackupAt = Instant.parse("2026-12-10T15:00:00Z")), zone),
        )
    }

    @Test fun previewTextExample() {
        val p = ImportPreview(412, 58, 3, LocalDate.of(2026, 3, 3), LocalDate.of(2026, 12, 10))
        assertEquals(
            "412 food entries, 58 weigh-ins, 3 fast days, Mar 3, 2026 to Dec 10, 2026. This replaces all current data.",
            previewText(p),
        )
    }

    @Test fun maskKeepsOnlyLastFour() {
        assertEquals("Saved ••••1234", maskApiKey("sk-ant-abcd1234"))
    }
}
