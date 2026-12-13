package app.caloriecount.backup

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.domain.Today
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.LocalDate

private class FakeBackupFolder(var failOnWrite: Boolean = false) : BackupFolder {
    val files = linkedMapOf<String, ByteArray>()
    override fun listFileNames() = files.keys.toList()
    override fun write(name: String, bytes: ByteArray) {
        if (failOnWrite) throw java.io.IOException("boom")
        files[name] = bytes
    }
    override fun delete(name: String) { files.remove(name) }
}

@RunWith(AndroidJUnit4::class)
class AutoBackupRunnerTest {
    @get:Rule val tmp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    private val settings = SettingsStore(PreferenceDataStoreFactory.create { File(tmp.root, "s.preferences_pb") })
    private val now = Instant.parse("2026-12-13T10:00:00Z")
    private val runner = AutoBackupRunner(BackupRepository(db, settings), settings, { LocalDate.of(2026, 12, 13) }, { now })

    @After fun tearDown() { db.close() }

    private fun auto(day: Int) = "calorie-tracker-auto-2026-12-%02d.json".format(day)

    @Test fun prunesOnlyOldAutoFiles() {
        val names = (1..7).map { auto(it) } + listOf("calorie-tracker-backup-2026-12-01.json", "notes.txt")
        assertEquals(setOf(auto(1), auto(2)), autoBackupsToPrune(names).toSet())
        assertEquals(2, autoBackupsToPrune(names).size)
    }

    @Test fun writesValidBackupAndRecordsSuccess() = runTest {
        val folder = FakeBackupFolder()
        assertEquals(AutoBackupOutcome.Success, runner.run(folder))
        assertEquals(listOf(auto(13)), folder.listFileNames())
        assertTrue(BackupCodec.decode(String(folder.files.getValue(auto(13)))) is DecodeResult.Ok)
        assertEquals(now, settings.settings.first().lastBackupAt)
    }

    @Test fun sameDayRerunLeavesOneFile() = runTest {
        val folder = FakeBackupFolder()
        runner.run(folder); runner.run(folder)
        assertEquals(listOf(auto(13)), folder.listFileNames())
    }

    @Test fun failureRecordedAndOldFilesKept() = runTest {
        val folder = FakeBackupFolder()
        folder.files[auto(6)] = ByteArray(0)
        folder.failOnWrite = true
        val r = runner.run(folder)
        assertTrue(r is AutoBackupOutcome.Failed)
        assertEquals("Automatic backup failed: choose the folder again.", settings.settings.first().lastBackupError)
        assertEquals(listOf(auto(6)), folder.listFileNames())
    }

    @Test fun nullFolderFails() = runTest {
        assertEquals(AutoBackupOutcome.Failed("Choose a backup folder"), runner.run(null))
    }

    @Test fun unopenableFolderRecordsFailure() = runTest {
        val r = runner.run(null, folderConfigured = true)
        assertEquals(AutoBackupOutcome.Failed("Automatic backup failed: choose the folder again."), r)
        assertEquals("Automatic backup failed: choose the folder again.", settings.settings.first().lastBackupError)
    }
}
