package app.caloriecount.backup

import app.caloriecount.domain.Pace
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.Sex
import app.caloriecount.domain.BodyDetails
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.data.db.*
import app.caloriecount.domain.Serving
import app.caloriecount.domain.parseServing
import app.caloriecount.settings.KeystoreApiKeyStore
import app.caloriecount.settings.SecretKeyProvider
import app.caloriecount.settings.SettingsStore
import app.caloriecount.settings.ThemeChoice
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
import javax.crypto.KeyGenerator

@RunWith(AndroidJUnit4::class)
class BackupRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbs = mutableListOf<AppDatabase>()
    private val now = Instant.parse("2026-12-12T10:00:00Z")

    private fun newDb() = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries().build().also { dbs += it }

    private fun newSettings(name: String) =
        SettingsStore(PreferenceDataStoreFactory.create { File(tmp.root, "$name.preferences_pb") })

    @After fun tearDown() { dbs.forEach { it.close() } }

    private suspend fun seed(db: AppDatabase, settings: SettingsStore) {
        db.foodDao().insertAll(listOf(
            FoodEntry(1, LocalDate.of(2026, 12, 10), "Toast", 200, EntrySource.MANUAL, Instant.parse("2026-12-10T08:00:00.123Z")),
            FoodEntry(2, LocalDate.of(2026, 12, 10), "Chicken salad", 450, EntrySource.LLM, Instant.parse("2026-12-10T12:30:00.456Z")),
            FoodEntry(7, LocalDate.of(2026, 12, 11), "Soup", 300, EntrySource.MANUAL, Instant.parse("2026-12-11T19:00:00Z")),
        ))
        db.fastDayDao().insert(FastDay(LocalDate.of(2026, 12, 9)))
        db.weightDao().insert(WeightLog(date = LocalDate.of(2026, 12, 1), minuteOfDay = null, weightLb = 181.4))
        db.weightDao().insert(WeightLog(date = LocalDate.of(2026, 12, 8), minuteOfDay = null, weightLb = 180.2))
        db.goalDao().upsert(CalorieGoal(LocalDate.of(2026, 1, 1), 2000))
        db.goalDao().upsert(CalorieGoal(LocalDate.of(2026, 11, 1), 1800))
        db.suggestionDao().hide(HiddenSuggestion("soup"))
        settings.setGoalWeight(175.0)
        settings.setAutoBackupEnabled(false)
    }

    @Test fun roundTripKeepsTimesAndOrder() = runTest {
        val day = LocalDate.of(2026, 12, 3)
        val db1 = newDb()
        db1.weightDao().insert(WeightLog(date = day, minuteOfDay = 1260, weightLb = 179.0))
        db1.weightDao().insert(WeightLog(date = day, minuteOfDay = null, weightLb = 181.0))
        db1.weightDao().insert(WeightLog(date = day, minuteOfDay = 418, weightLb = 180.0))
        val expected = db1.weightDao().all().map { it.copy(id = 0) }
        assertEquals(listOf(null, 418, 1260), expected.map { it.minuteOfDay })
        val file = BackupRepository(db1, newSettings("t1")).snapshot(now)
        assertEquals(listOf(null, "06:58", "21:00"), file.weights.map { it.time })
        val db2 = newDb()
        BackupRepository(db2, newSettings("t2")).replaceAll((BackupCodec.decode(BackupCodec.encode(file)) as DecodeResult.Ok).file)
        assertEquals(expected, db2.weightDao().all().map { it.copy(id = 0) })
    }

    @Test fun exportUsesAsciiDigitsInNonAsciiLocale() = runTest {
        val saved = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("fa-IR-u-nu-arabext"))
            val db1 = newDb()
            db1.weightDao().insert(WeightLog(date = LocalDate.of(2026, 12, 3), minuteOfDay = 418, weightLb = 180.0))
            val text = BackupCodec.encode(BackupRepository(db1, newSettings("fa1")).snapshot(now))
            assertTrue(text.contains("\"06:58\""))
            val db2 = newDb()
            BackupRepository(db2, newSettings("fa2")).replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
            assertEquals(listOf(418), db2.weightDao().all().map { it.minuteOfDay })
        } finally {
            java.util.Locale.setDefault(saved)
        }
    }

    @Test fun restoresVersion4FileUntimed() = runTest {
        val text = """{"formatVersion": 4, "exportedAt": "2026-12-12T10:00:00Z", "foodEntries": [],
            "fastDays": [], "weights": [{"date": "2026-12-01", "weightLb": 180.5}, {"date": "2026-12-02", "weightLb": 180.0}],
            "goals": [], "hiddenSuggestions": [],
            "settings": {"goalWeightLb": null, "autoBackupEnabled": true}}"""
        val db = newDb()
        BackupRepository(db, newSettings("v4w")).replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
        assertEquals(listOf(null, null), db.weightDao().all().map { it.minuteOfDay })
        assertEquals(listOf(180.5, 180.0), db.weightDao().all().map { it.weightLb })
    }

    @Test fun roundTripIsExact() = runTest {
        val db1 = newDb(); val s1 = newSettings("a")
        seed(db1, s1)
        val first = BackupRepository(db1, s1).snapshot(now)
        val decoded = BackupCodec.decode(BackupCodec.encode(first))
        assertTrue(decoded is DecodeResult.Ok)

        val db2 = newDb(); val s2 = newSettings("b")
        val repo2 = BackupRepository(db2, s2)
        repo2.replaceAll((decoded as DecodeResult.Ok).file)
        val second = repo2.snapshot(now.plusSeconds(60))
        assertEquals(first.copy(exportedAt = ""), second.copy(exportedAt = ""))
        assertEquals(3, second.foodEntries.size)
        assertEquals(listOf(1L, 2L, 7L), second.foodEntries.map { it.id })
        assertEquals(175.0, s2.settings.first().goalWeightLb!!, 0.0)
        assertFalse(s2.settings.first().autoBackupEnabled)
    }

    @Test fun importKeepsTheTheme() = runTest {
        val db = newDb()
        val settings = newSettings("theme").apply { setTheme(ThemeChoice.DARK) }
        val repo = BackupRepository(db, settings)
        val text = """{"formatVersion": 4, "exportedAt": "2026-12-12T10:00:00Z", "foodEntries": [],
            "fastDays": [], "weights": [], "goals": [], "hiddenSuggestions": [],
            "settings": {"goalWeightLb": null, "autoBackupEnabled": true}}"""
        repo.replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
        assertEquals(ThemeChoice.DARK, settings.settings.first().theme)
    }

    @Test fun version1FileImports() = runTest {
        val text = """{"formatVersion": 1, "exportedAt": "2026-12-12T10:00:00Z", "foodEntries": [
            {"id": 4, "date": "2026-12-10", "name": "Toast", "calories": 200, "source": "MANUAL", "createdAt": "2026-12-10T08:00:00Z"}
            ], "fastDays": [], "weights": [], "goals": [], "hiddenSuggestions": [],
            "settings": {"goalWeightLb": null, "autoBackupEnabled": true}}"""
        val db = newDb()
        BackupRepository(db, newSettings("v1")).replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
        val e = db.foodDao().all().single()
        assertEquals(200, e.calories)
        assertEquals(Serving(200), e.serving)
    }

    @Test fun version2FileImports() = runTest {
        val text = """{"formatVersion": 2, "exportedAt": "2026-12-12T10:00:00Z", "foodEntries": [
            {"id": 4, "date": "2026-12-10", "name": "Dumplings", "calories": 625, "source": "MANUAL", "createdAt": "2026-12-10T08:00:00Z",
             "labelCalories": 500, "labelPer": 4.0, "amount": 5.0, "portion": 5.0}
            ], "fastDays": [], "weights": [], "goals": [], "hiddenSuggestions": [],
            "settings": {"goalWeightLb": null, "autoBackupEnabled": true}}"""
        val db = newDb()
        BackupRepository(db, newSettings("v2")).replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
        val e = db.foodDao().all().single()
        assertEquals(625 to Serving(500, 4.0, 5.0), e.calories to e.serving)
        assertNull(e.folderId)
    }

    @Test fun roundTripKeepsPositionsAndTags() = runTest {
        val day = LocalDate.of(2026, 12, 10)
        val created = Instant.parse("2026-12-10T08:00:00Z")
        val tags = listOf(FoodTag(5, "x", "Zed", 1), FoodTag(9, "y", "Why", 0))
        val folder = FoodFolder(3, day, "Snacks", created, position = 2)
        val foods = listOf(
            FoodEntry(1, day, "A", 100, EntrySource.MANUAL, created, position = 0, tagId = 9),
            FoodEntry(2, day, "B", 100, EntrySource.MANUAL, created, folderId = 3, position = 1, tagId = 5),
            FoodEntry(3, day, "C", 100, EntrySource.MANUAL, created, folderId = 3, position = 0),
            FoodEntry(4, day, "D", 100, EntrySource.MANUAL, created, position = 1),
        )
        val db1 = newDb()
        db1.tagDao().deleteAll(); db1.tagDao().insertAll(tags)
        db1.folderDao().insert(folder); db1.foodDao().insertAll(foods)
        val text = BackupCodec.encode(BackupRepository(db1, newSettings("p1")).snapshot(now))
        val db2 = newDb()
        BackupRepository(db2, newSettings("p2")).replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
        assertEquals(tags.sortedBy { it.position }, db2.tagDao().all())
        assertEquals(listOf(folder), db2.folderDao().all())
        assertEquals(foods, db2.foodDao().all())
    }

    @Test fun version3FileGetsStarterTagsAndTimeOrder() = runTest {
        val text = """{"formatVersion": 3, "exportedAt": "2026-12-12T10:00:00Z", "foodEntries": [
            {"id": 1, "date": "2026-12-10", "name": "Late", "calories": 100, "source": "MANUAL", "createdAt": "2026-12-10T20:00:00Z"},
            {"id": 2, "date": "2026-12-10", "name": "Early", "calories": 100, "source": "MANUAL", "createdAt": "2026-12-10T08:00:00Z"},
            {"id": 3, "date": "2026-12-10", "name": "InFolder", "calories": 100, "source": "MANUAL", "createdAt": "2026-12-10T12:00:00Z", "folderId": 7}
            ], "foodFolders": [{"id": 7, "date": "2026-12-10", "name": "F", "createdAt": "2026-12-10T12:00:00Z"}],
            "fastDays": [], "weights": [], "goals": [], "hiddenSuggestions": [],
            "settings": {"goalWeightLb": null, "autoBackupEnabled": true}}"""
        val db = newDb()
        db.tagDao().deleteAll(); db.tagDao().insert(FoodTag(99, "q", "Old", 0))
        BackupRepository(db, newSettings("v3")).replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
        assertEquals(app.caloriecount.domain.ORIGINAL_TAGS.toSet(), db.tagDao().all().map { it.emoji to it.name }.toSet())
        assertEquals(12, db.tagDao().all().size)
        assertTrue("Entrees: Noodles, Rice, Bread, Meat, Seafood, Eggs & dairy, Vegetables" in grouped(db))
        val pos = db.foodDao().all().associate { it.id to it.position }
        assertEquals(mapOf(1L to 2, 2L to 0, 3L to 0), pos)
        assertEquals(1, db.folderDao().all().single().position)
    }

    /** Each group and Other as "Name: tag, tag", checking the positions. */
    private suspend fun grouped(db: AppDatabase): List<String> {
        val tags = db.tagDao().all()
        assertEquals(tags.indices.toList(), tags.map { it.position })
        return (db.tagDao().allGroups().map { it.id to it.name } + (null to "Other"))
            .map { (id, name) -> "$name: ${tags.filter { it.groupId == id }.joinToString { it.name }}" }
    }

    private fun tagFile(version: Int, tags: String, extra: String = "") =
        (BackupCodec.decode("""{"formatVersion": $version, "exportedAt": "2026-12-12T10:00:00Z", "foodEntries": [], "foodTags": [$tags], $extra
            "fastDays": [], "weights": [], "goals": [], "hiddenSuggestions": [],
            "settings": {"goalWeightLb": null, "autoBackupEnabled": true}}""") as DecodeResult.Ok).file

    @Test fun olderFilesGetTheDefaultGroups() = runTest {
        for (version in listOf(4, 6)) {
            val db = newDb()
            db.tagDao().insertGroup(FoodTagGroup(1, "Old group", 0))
            BackupRepository(db, newSettings("og$version")).replaceAll(
                tagFile(version, """{"id": 5, "emoji": "x", "name": "Pizza", "position": 0}, {"id": 6, "emoji": "x", "name": "meat", "position": 1},
                    {"id": 7, "emoji": "x", "name": "Rice", "position": 2}"""),
            )
            assertEquals(listOf("Entrees: meat, Rice", "Sides: ", "Snacks: ", "Desserts: ", "Beverages: ", "Other: Pizza"), grouped(db))
        }
    }

    @Test fun version7FileKeepsItsGroups() = runTest {
        val db = newDb()
        val repo = BackupRepository(db, newSettings("v7"))
        repo.replaceAll(
            tagFile(
                7, """{"id": 5, "emoji": "x", "name": "Rice", "position": 0, "groupId": 42}, {"id": 6, "emoji": "x", "name": "Pie", "position": 1, "groupId": 3}""",
                """"foodTagGroups": [{"id": 3, "name": "Mine", "position": 0}],""",
            ),
        )
        assertEquals(listOf("Mine: Pie", "Other: Rice"), grouped(db))
        val snapshot = repo.snapshot(now)
        assertEquals(listOf(FoodTagGroupDto(3, "Mine", 0)), snapshot.foodTagGroups)
        assertEquals(listOf(3L, null), snapshot.foodTags.map { it.groupId })
        repo.replaceAll(tagFile(7, """{"id": 5, "emoji": "x", "name": "Rice", "position": 0}"""))
        assertEquals(listOf("Other: Rice"), grouped(db))
    }

    @Test fun unknownTagIdRestoresUntagged() = runTest {
        val text = """{"formatVersion": 4, "exportedAt": "2026-12-12T10:00:00Z", "foodEntries": [
            {"id": 1, "date": "2026-12-10", "name": "A", "calories": 100, "source": "MANUAL", "createdAt": "2026-12-10T08:00:00Z", "position": 0, "tagId": 42},
            {"id": 2, "date": "2026-12-10", "name": "B", "calories": 100, "source": "MANUAL", "createdAt": "2026-12-10T09:00:00Z", "position": 1, "tagId": 5}
            ], "foodTags": [{"id": 5, "emoji": "x", "name": "Five", "position": 0}],
            "fastDays": [], "weights": [], "goals": [], "hiddenSuggestions": [],
            "settings": {"goalWeightLb": null, "autoBackupEnabled": true}}"""
        val db = newDb()
        BackupRepository(db, newSettings("u")).replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
        assertEquals(listOf(null, 5L), db.foodDao().all().sortedBy { it.id }.map { it.tagId })
    }

    @Test fun foldersRoundTripAndReplaceOldOnes() = runTest {
        val day = LocalDate.of(2026, 12, 10)
        val created = Instant.parse("2026-12-10T08:00:00Z")
        val folders = listOf(FoodFolder(3, day, "Snacks", created), FoodFolder(8, day, "Snacks", created))
        val foods = listOf<Long?>(3, 8, 3, null).mapIndexed { i, f ->
            FoodEntry(i + 1L, day, "Food $i", 100, EntrySource.MANUAL, created, folderId = f)
        }
        val db1 = newDb()
        db1.folderDao().insertAll(folders)
        db1.foodDao().insertAll(foods)
        val text = BackupCodec.encode(BackupRepository(db1, newSettings("f1")).snapshot(now))
        val db2 = newDb()
        db2.folderDao().insert(FoodFolder(8, day, "Old", created))
        BackupRepository(db2, newSettings("f2")).replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
        assertEquals(folders, db2.folderDao().all())
        assertEquals(foods, db2.foodDao().all())
    }

    @Test fun servingsRoundTrip() = runTest {
        val db1 = newDb()
        val e = FoodEntry(1, LocalDate.of(2026, 12, 10), "Dumplings", 0, EntrySource.MANUAL, Instant.parse("2026-12-10T08:00:00Z"))
            .withServing(Serving(500, 4.0, 10.0)).copy(portion = 5.0)
        db1.foodDao().insertAll(listOf(e))
        val text = BackupCodec.encode(BackupRepository(db1, newSettings("s1")).snapshot(now))
        val db2 = newDb()
        BackupRepository(db2, newSettings("s2")).replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
        assertEquals(listOf(e), db2.foodDao().all())
    }

    @Test fun replaceAllOverwritesExistingDataAndKeepsDeviceSettings() = runTest {
        val db = newDb(); val s = newSettings("c")
        seed(db, s)
        s.setBackupFolder("content://folder")
        val repo = BackupRepository(db, s)
        val empty = BackupFile(BACKUP_FORMAT_VERSION, now.toString(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), SettingsDto(null, true))
        repo.replaceAll(empty)
        assertEquals(empty, repo.snapshot(now))
        assertNull(s.settings.first().goalWeightLb)
        assertEquals("content://folder", s.settings.first().backupFolderUri)
        // FTS stays in sync after wipe and re-insert
        assertTrue(db.suggestionDao().matchingEntries("toast*").isEmpty())
    }

    @Test fun encodeNeverContainsApiKey() = runTest {
        val prefs = context.getSharedPreferences("test_secure_backup", Context.MODE_PRIVATE)
        val secret = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val keys = KeystoreApiKeyStore(prefs, SecretKeyProvider { secret })
        keys.set("sk-ant-test-123")
        val db = newDb(); val s = newSettings("d")
        seed(db, s)
        val text = BackupCodec.encode(BackupRepository(db, s).snapshot(now))
        assertFalse(text.contains("sk-ant-test-123"))
        val names = Regex("\"([^\"]+)\"\\s*:").findAll(text).map { it.groupValues[1] }.toList()
        assertTrue(names.isNotEmpty())
        assertTrue(names.none { it.contains("key", ignoreCase = true) })
        assertEquals("sk-ant-test-123", keys.get())
    }

    @Test fun invalidImportLeavesDataUntouched() = runTest {
        val db = newDb(); val s = newSettings("e")
        seed(db, s)
        val repo = BackupRepository(db, s)
        val before = repo.snapshot(now)
        val good = BackupCodec.encode(before)
        val inputs = listOf(
            good.take(good.length / 2),
            "\"hello\"",
            good.replace("\"weights\": [", "\"weights\": [{\"date\":\"2026-12-01\",\"weightLb\":181.4,\"time\":\"7:05\"},"),
            good.replace("\"fastDays\": [\n        \"2026-12-09\"", "\"fastDays\": [\n        \"2026-12-10\""),
        )
        inputs.forEachIndexed { i, text ->
            val r = BackupCodec.decode(text)
            assertFalse("case $i should not be Ok", r is DecodeResult.Ok)
            (r as? DecodeResult.Ok)?.let { repo.replaceAll(it.file) }
        }
        assertEquals(before, repo.snapshot(now))
    }

    @Test fun previewCounts() = runTest {
        val start = LocalDate.of(2026, 3, 3)
        val end = LocalDate.of(2026, 12, 10)
        val entries = (0 until 412).map { i ->
            val date = if (i == 411) end else start.plusDays(i % 200L)
            FoodEntryDto(i + 1L, date.toString(), "Food $i", 100, "MANUAL", "2026-12-10T08:00:00Z")
        }
        val weights = (0 until 58).map { WeightDto(start.plusDays(it * 4L).toString(), 180.0) }
        val fasts = listOf(250L, 260L, 270L).map { start.plusDays(it).toString() }
        val file = BackupFile(BACKUP_FORMAT_VERSION, now.toString(), entries, fasts, weights, emptyList(), emptyList(), SettingsDto(null, true))
        assertEquals(
            ImportPreview(412, 58, 3, start, end),
            BackupRepository(newDb(), newSettings("f")).preview(file),
        )
        assertTrue(BackupCodec.decode(BackupCodec.encode(file)) is DecodeResult.Ok)
    }

    @Test fun roundTripKeepsFractions() = runTest {
        val serving = parseServing("1060", "2/7", "1/132")!!
        val db1 = newDb()
        db1.foodDao().insertAll(listOf(
            FoodEntry(1, LocalDate.of(2026, 12, 10), "Spicy chicken", 0, EntrySource.MANUAL, now).withServing(serving),
        ))
        val file = BackupRepository(db1, newSettings("f1")).snapshot(now)
        val db2 = newDb()
        BackupRepository(db2, newSettings("f2")).replaceAll((BackupCodec.decode(BackupCodec.encode(file)) as DecodeResult.Ok).file)
        assertEquals(serving, db2.foodDao().forDate(LocalDate.of(2026, 12, 10)).single().serving)
    }

    private val body = BodyDetails(66, LocalDate.of(1995, 3, 4), Sex.MALE, ActivityLevel.LIGHT, Pace.ONE)

    private fun emptyFile(version: Int) = (BackupCodec.decode(
        """{"formatVersion": $version, "exportedAt": "2026-12-12T10:00:00Z", "foodEntries": [],
            "fastDays": [], "weights": [], "goals": [], "hiddenSuggestions": [],
            "settings": {"goalWeightLb": null, "autoBackupEnabled": true}}""",
    ) as DecodeResult.Ok).file

    @Test fun bodyDetailsRoundTrip() = runTest {
        val from = newSettings("body1").apply { setBodyDetails(body) }
        val text = BackupCodec.encode(BackupRepository(newDb(), from).snapshot(now))
        val to = newSettings("body2")
        BackupRepository(newDb(), to).replaceAll((BackupCodec.decode(text) as DecodeResult.Ok).file)
        assertEquals(body, to.settings.first().bodyDetails)
    }

    @Test fun version5FileKeepsBodyDetails() = runTest {
        val s = newSettings("body5").apply { setBodyDetails(body) }
        BackupRepository(newDb(), s).replaceAll(emptyFile(5))
        assertEquals(body, s.settings.first().bodyDetails)
    }

    @Test fun version6FileWithoutDetailsClearsThem() = runTest {
        val s = newSettings("body6").apply { setBodyDetails(body) }
        BackupRepository(newDb(), s).replaceAll(emptyFile(6))
        assertEquals(null, s.settings.first().bodyDetails)
    }
}
