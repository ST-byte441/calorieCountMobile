package app.caloriecount.settings

import java.time.LocalDate
import app.caloriecount.domain.Pace
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.Sex
import app.caloriecount.domain.BodyDetails
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.caloriecount.update.Release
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

    @Test
    fun updateFieldsRoundTrip() = runTest {
        val s = store()
        val release = Release("1.2", "- \"Notes\"\n", "https://example.com/a.apk", 5, "ab")
        assertEquals(AppSettings(), s.settings.first())
        s.setAutoUpdateCheck(false)
        s.recordUpdateCheck(Instant.parse("2026-12-12T10:00:00Z"), release)
        s.dismissUpdate("1.2")
        val r = s.settings.first()
        assertFalse(r.autoUpdateCheck)
        assertEquals(Instant.parse("2026-12-12T10:00:00Z"), r.lastUpdateCheckAt)
        assertEquals(release, r.cachedRelease)
        assertEquals("1.2", r.dismissedUpdateVersion)
        s.recordUpdateCheck(Instant.parse("2026-12-13T10:00:00Z"), null)
        assertNull(s.settings.first().cachedRelease)
    }

    @Test
    fun unreadableCachedReleaseIsNull() = runTest {
        val ds = PreferenceDataStoreFactory.create { File(tmp.root, "settings.preferences_pb") }
        ds.edit { it[stringPreferencesKey("cached_release")] = "{broken" }
        assertNull(SettingsStore(ds).settings.first().cachedRelease)
    }
    @Test
    fun handednessDefaultsToRightAndRoundTrips() = runTest {
        val s = store()
        assertEquals(Handedness.RIGHT, s.settings.first().handedness)
        s.setHandedness(Handedness.LEFT)
        assertEquals(Handedness.LEFT, s.settings.first().handedness)
        s.setHandedness(Handedness.RIGHT)
        assertEquals(Handedness.RIGHT, s.settings.first().handedness)
    }

    @Test
    fun unknownHandednessIsRight() = runTest {
        val ds = PreferenceDataStoreFactory.create { File(tmp.root, "settings.preferences_pb") }
        ds.edit { it[stringPreferencesKey("handedness")] = "UPSIDE_DOWN" }
        assertEquals(Handedness.RIGHT, SettingsStore(ds).settings.first().handedness)
    }

    @Test
    fun themeIsSaved() = runTest {
        val ds = PreferenceDataStoreFactory.create { File(tmp.root, "settings.preferences_pb") }
        assertEquals(ThemeChoice.LIGHT, SettingsStore(ds).settings.first().theme)
        SettingsStore(ds).setTheme(ThemeChoice.WARM)
        assertEquals(ThemeChoice.WARM, SettingsStore(ds).settings.first().theme)
    }

    @Test
    fun unknownThemeFallsBackToLight() = runTest {
        val ds = PreferenceDataStoreFactory.create { File(tmp.root, "settings.preferences_pb") }
        ds.edit { it[stringPreferencesKey("theme")] = "NEON" }
        assertEquals(ThemeChoice.LIGHT, SettingsStore(ds).settings.first().theme)
    }

    private val body = BodyDetails(66, LocalDate.of(1995, 3, 4), Sex.FEMALE, ActivityLevel.ACTIVE, Pace.ONE_AND_HALF)

    @Test
    fun bodyDetailsRoundTrip() = runTest {
        val s = store()
        s.setBodyDetails(body)
        assertEquals(body, s.settings.first().bodyDetails)
        s.setBodyDetails(null)
        assertNull(s.settings.first().bodyDetails)
    }

    @Test
    fun unreadableBodyDetailsAreNull() = runTest {
        val ds = PreferenceDataStoreFactory.create { File(tmp.root, "settings.preferences_pb") }
        val s = SettingsStore(ds)
        s.setBodyDetails(body)
        ds.edit { it[stringPreferencesKey("body_sex")] = "UNKNOWN" }
        assertNull(s.settings.first().bodyDetails)
        s.setBodyDetails(body)
        ds.edit { it[stringPreferencesKey("body_birthday")] = "soon" }
        assertNull(s.settings.first().bodyDetails)
    }
}
