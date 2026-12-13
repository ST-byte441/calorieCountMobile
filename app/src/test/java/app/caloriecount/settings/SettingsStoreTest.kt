package app.caloriecount.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class SettingsStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun store() = SettingsStore(
        PreferenceDataStoreFactory.create { File(tmp.root, "settings.preferences_pb") },
    )

    @Test
    fun successClearsErrorAndResetsBanner() = runTest {
        val s = store()
        val t = Instant.parse("2026-12-12T10:00:00Z")
        s.recordBackupFailure("x")
        s.dismissBackupBanner()
        s.recordBackupSuccess(t)
        val r = s.settings.first()
        assertNull(r.lastBackupError)
        assertEquals(t, r.lastBackupAt)
        assertFalse(r.backupBannerDismissed)
    }
}
