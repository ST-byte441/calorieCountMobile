package app.caloriecount.ui.settings

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.backup.BackupCodec
import app.caloriecount.backup.BackupRepository
import app.caloriecount.backup.DecodeResult
import app.caloriecount.data.BodyRepository
import app.caloriecount.data.GoalRepository
import app.caloriecount.data.TagRepository
import app.caloriecount.data.WeightRepository
import app.caloriecount.data.db.AppDatabase
import app.caloriecount.data.db.EntrySource
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Sex
import app.caloriecount.domain.Today
import app.caloriecount.settings.ApiKeyStore
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SettingsViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var file: File
    private lateinit var store: SettingsStore
    private val today = Today { LocalDate.of(2026, 12, 12) }
    private val created = mutableListOf<SettingsViewModel>()
    private val syncs = mutableListOf<Pair<Boolean, Boolean>>()
    private var runNowCount = 0

    private class FakeKeys : ApiKeyStore {
        var key: String? = null
        override fun get() = key
        override fun set(key: String) { this.key = key }
        override fun clear() { key = null }
    }

    private val keys = FakeKeys()

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        file = File.createTempFile("settings", ".preferences_pb").also { it.delete() }
        store = SettingsStore(PreferenceDataStoreFactory.create { file })
    }

    @After fun tearDown() {
        created.forEach { it.viewModelScope.cancel() }
        Thread.sleep(50)
        db.close()
        file.delete()
        Dispatchers.resetMain()
    }

    private val backups get() = BackupRepository(db, store)

    private fun vm() = SettingsViewModel(
        GoalRepository(db, today), store, keys, backups, TagRepository(db),
        syncBackups = { e, f -> syncs += e to f },
        runBackupNow = { runNowCount++ },
        bodyRepo = BodyRepository(store, WeightRepository(db)), today = today,
        now = { Instant.parse("2026-12-12T10:00:00Z") },
    ).also { created += it }

    private suspend fun <T> StateFlow<T>.await(p: (T) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(10_000) { first(p) } }

    private suspend fun eventually(p: () -> Boolean) = withContext(Dispatchers.Default) {
        withTimeout(10_000) { while (!p()) kotlinx.coroutines.delay(10) }
    }

    private suspend fun seedFood() {
        db.foodDao().insertAll(listOf(FoodEntry(1, LocalDate.of(2026, 12, 10), "Toast", 200, EntrySource.MANUAL, Instant.parse("2026-12-10T08:00:00Z"))))
    }

    @Test fun invalidImportShowsMessageAndChangesNothing() = runTest {
        seedFood()
        val before = backups.snapshot(Instant.EPOCH)
        val vm = vm()
        vm.onImportFileRead("hello")
        assertEquals(ImportState.Message("This file isn't a valid backup. Nothing was changed."), vm.importState.value)
        assertEquals(before, backups.snapshot(Instant.EPOCH))
    }

    @Test fun newerVersionMessage() = runTest {
        val vm = vm()
        vm.onImportFileRead("""{"formatVersion": 99}""")
        assertEquals(
            ImportState.Message("This backup is from a newer version of the app. Nothing was changed."),
            vm.importState.value,
        )
    }

    @Test fun confirmImportReplacesData() = runTest {
        seedFood()
        val text = BackupCodec.encode(backups.snapshot(Instant.parse("2026-12-12T10:00:00Z")))
        db.foodDao().deleteAll()
        store.setGoalWeight(null)
        val vm = vm()
        vm.onImportFileRead(text)
        assertTrue(vm.importState.value is ImportState.Confirm)
        vm.confirmImport()
        assertEquals(ImportState.Message("Import complete."), vm.importState.await { it is ImportState.Message })
        assertEquals(1, db.foodDao().all().size)
    }

    @Test fun doubleConfirmImportRunsOnce() = runTest {
        seedFood()
        val text = BackupCodec.encode(backups.snapshot(Instant.parse("2026-12-12T10:00:00Z")))
        val vm = vm()
        vm.onImportFileRead(text)
        vm.confirmImport()
        vm.confirmImport()
        vm.importState.await { it is ImportState.Message }
        withContext(Dispatchers.Default) { kotlinx.coroutines.delay(500) } // let a (wrongly) second import finish
        assertEquals(1, syncs.size)
    }

    @Test fun goalValidation() = runTest {
        val vm = vm()
        assertTrue(vm.setGoal("1800"))
        assertEquals(1800, vm.currentGoal.await { it == 1800 })
        assertFalse(vm.setGoal("300"))
        assertEquals("Enter a goal between 500 and 10,000 Calories.", vm.goalError.value)
        assertEquals(1800, vm.currentGoal.value)
    }

    @Test fun goalWeightStoresOnlyValidValues() = runTest {
        val vm = vm()
        vm.setGoalWeight("0")
        assertEquals(null, store.settings.first().goalWeightLb)
        assertTrue(vm.goalWeightError.value != null)
        vm.setGoalWeight("175.5")
        eventually { vm.settings.value.goalWeightLb == 175.5 }
        vm.setGoalWeight(" ")
        eventually { vm.settings.value.goalWeightLb == null }
        assertEquals(null, vm.goalWeightError.value)
    }

    @Test fun apiKeyMasked() = runTest {
        val vm = vm()
        assertEquals(null, vm.apiKeyLabel.value)
        vm.saveApiKey("sk-ant-abcd1234")
        assertEquals("Saved ••••1234", vm.apiKeyLabel.value)
        vm.clearApiKey()
        assertEquals(null, vm.apiKeyLabel.value)
    }

    @Test fun exportWritesUtf8JsonAndSurvivesIoFailure() = runTest {
        seedFood()
        val vm = vm()
        val out = ByteArrayOutputStream()
        vm.exportTo(out)
        assertTrue(BackupCodec.decode(out.toString("UTF-8")) is DecodeResult.Ok)
        vm.exportTo(object : OutputStream() {
            override fun write(b: Int) = throw IOException("disk full")
        })
        assertEquals("Export failed. Nothing was saved.", vm.exportMessage.value)
    }

    @Test fun folderChosenSyncsAndRunsNow() = runTest {
        val vm = vm()
        vm.onFolderChosen("content://tree/1")
        eventually { runNowCount == 1 }
        assertEquals("content://tree/1", store.settings.first().backupFolderUri)
        assertEquals(listOf(true to true), syncs)
        assertEquals(1, runNowCount)
        vm.setAutoBackup(false)
        eventually { syncs.size == 2 }
        assertEquals(true to true, syncs.first())
        assertEquals(false to true, syncs.last())
    }

    private suspend fun StateFlow<app.caloriecount.data.BodyState?>.awaitSuggestion(calories: Int) =
        await { it?.numbers?.suggestion?.calories == calories }

    @Test fun usingTheSuggestionSavesItAndClearsTheError() = runTest {
        store.setBodyDetails(BodyDetails(66, LocalDate.of(1995, 3, 4), Sex.MALE, ActivityLevel.LIGHT, Pace.ONE))
        WeightRepository(db).add(today.date(), 400, 169.3)
        val vm = vm()
        vm.body.awaitSuggestion(1790)
        vm.setGoal("300")
        vm.useSuggestedGoal()
        assertEquals(null, vm.goalError.value)
        vm.currentGoal.await { it == 1790 }
    }

    @Test fun aTypedGoalStaysWhenTheSuggestionChanges() = runTest {
        store.setBodyDetails(BodyDetails(66, LocalDate.of(1995, 3, 4), Sex.MALE, ActivityLevel.LIGHT, Pace.ONE))
        val weights = WeightRepository(db)
        weights.add(today.date(), 400, 169.3)
        val vm = vm()
        vm.body.awaitSuggestion(1790)
        vm.useSuggestedGoal()
        vm.currentGoal.await { it == 1790 }
        vm.setGoal("1900")
        vm.currentGoal.await { it == 1900 }
        weights.add(today.date(), 500, 160.0)
        vm.body.awaitSuggestion(1732)
        assertEquals(1900, vm.currentGoal.value)
    }
}
