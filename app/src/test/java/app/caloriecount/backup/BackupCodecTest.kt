package app.caloriecount.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupCodecTest {
    private fun file(
        version: Int = BACKUP_FORMAT_VERSION,
        entries: List<FoodEntryDto> = listOf(FoodEntryDto(1, "2026-12-10", "Toast", 200, "MANUAL", "2026-12-10T08:00:00Z")),
        fasts: List<String> = emptyList(),
        weights: List<WeightDto> = emptyList(),
        goals: List<GoalDto> = emptyList(),
    ) = BackupFile(version, "2026-12-12T10:00:00Z", entries, fasts, weights, goals, emptyList(), SettingsDto(175.0, true))

    @Test fun encodeDecodeRoundTrip() {
        val f = file(weights = listOf(WeightDto("2026-12-01", 180.5)), goals = listOf(GoalDto("2026-01-01", 2000)))
        assertEquals(DecodeResult.Ok(f), BackupCodec.decode(BackupCodec.encode(f)))
    }

    @Test fun duplicateTagNamesInvalid() {
        fun tags(vararg t: FoodTagDto) = file().copy(foodTags = t.toList())
        assertTrue(BackupCodec.decode(BackupCodec.encode(tags(FoodTagDto(1, "a", "Rice", 0), FoodTagDto(2, "b", "Meat", 1)))) is DecodeResult.Ok)
        assertEquals(DecodeResult.Invalid, BackupCodec.decode(BackupCodec.encode(tags(FoodTagDto(1, "a", "Rice", 0), FoodTagDto(2, "b", "rICE", 1)))))
        assertEquals(DecodeResult.Invalid, BackupCodec.decode(BackupCodec.encode(tags(FoodTagDto(1, "a", "Rice", 0), FoodTagDto(1, "b", "Meat", 1)))))
    }

    @Test fun badTagGroupsInvalid() {
        fun decode(vararg g: FoodTagGroupDto) = BackupCodec.decode(BackupCodec.encode(file().copy(foodTagGroups = g.toList())))
        assertTrue(decode(FoodTagGroupDto(1, "Sides", 0), FoodTagGroupDto(2, "Mains", 1)) is DecodeResult.Ok)
        assertEquals(DecodeResult.Invalid, decode(FoodTagGroupDto(1, "Sides", 0), FoodTagGroupDto(2, "sIDES", 1)))
        assertEquals(DecodeResult.Invalid, decode(FoodTagGroupDto(1, "Sides", 0), FoodTagGroupDto(1, "Mains", 1)))
        assertEquals(DecodeResult.Invalid, decode(FoodTagGroupDto(1, " ", 0)))
        assertEquals(DecodeResult.Invalid, decode(FoodTagGroupDto(1, "other", 0)))
    }

    @Test fun unknownKeysIgnored() {
        val text = BackupCodec.encode(file()).replaceFirst("{", "{\"futureField\": [1,2],")
        assertTrue(BackupCodec.decode(text) is DecodeResult.Ok)
    }

    @Test fun newerVersionRejected() {
        assertEquals(DecodeResult.NewerVersion, BackupCodec.decode(BackupCodec.encode(file(version = 8))))
        assertEquals(DecodeResult.NewerVersion, BackupCodec.decode("""{"formatVersion": 8, "somethingNew": true}"""))
    }

    @Test fun format5AllowsSeveralWeighInsPerDate() {
        val f = file(weights = listOf(
            WeightDto("2026-12-01", 180.0),
            WeightDto("2026-12-01", 181.0, "06:58"),
            WeightDto("2026-12-01", 179.5, "21:05"),
        ))
        assertEquals(DecodeResult.Ok(f), BackupCodec.decode(BackupCodec.encode(f)))
    }

    @Test fun rejectsBadTime() {
        for (t in listOf("7:05", "24:00", "ab:cd", "12:60")) {
            assertEquals(t, DecodeResult.Invalid, BackupCodec.decode(BackupCodec.encode(file(weights = listOf(WeightDto("2026-12-01", 180.0, t))))))
        }
    }

    @Test fun format4WeightsDecodeUntimed() {
        val text = """{"formatVersion": 4, "exportedAt": "2026-12-12T10:00:00Z", "foodEntries": [],
            "fastDays": [], "weights": [{"date": "2026-12-01", "weightLb": 180.5}], "goals": [], "hiddenSuggestions": [],
            "settings": {"goalWeightLb": null, "autoBackupEnabled": true}}"""
        val r = BackupCodec.decode(text) as DecodeResult.Ok
        assertEquals(listOf(WeightDto("2026-12-01", 180.5, null)), r.file.weights)
    }

    @Test fun invalidInputs() {
        val good = BackupCodec.encode(file())
        val bad = listOf(
            good.take(good.length / 2),
            "\"hello\"",
            "",
            "[]",
            """{"formatVersion": 1}""",
            BackupCodec.encode(file(version = 0)),
            BackupCodec.encode(file(fasts = listOf("2026-12-10"))),
            BackupCodec.encode(file(fasts = listOf("2026-12-09", "2026-12-09"))),
            BackupCodec.encode(file(goals = listOf(GoalDto("2026-01-01", 2000), GoalDto("2026-01-01", 1900)))),
            BackupCodec.encode(file(entries = listOf(FoodEntryDto(1, "2026-13-40", "x", 1, "MANUAL", "2026-12-10T08:00:00Z")))),
            BackupCodec.encode(file(entries = listOf(FoodEntryDto(1, "2026-12-10", "x", 1, "MANUAL", "yesterday")))),
            BackupCodec.encode(file(entries = listOf(FoodEntryDto(1, "2026-12-10", "x", 1, "ROBOT", "2026-12-10T08:00:00Z")))),
            BackupCodec.encode(file(entries = listOf(FoodEntryDto(1, "2026-12-10", "x", -5, "MANUAL", "2026-12-10T08:00:00Z")))),
            BackupCodec.encode(file(weights = listOf(WeightDto("2026-12-01", 49.9)))),
            BackupCodec.encode(file(weights = listOf(WeightDto("2026-12-01", 1000.1)))),
            BackupCodec.encode(file(entries = listOf(
                FoodEntryDto(1, "2026-12-10", "x", 1, "MANUAL", "2026-12-10T08:00:00Z"),
                FoodEntryDto(1, "2026-12-10", "y", 1, "MANUAL", "2026-12-10T08:00:00Z"),
            ))),
        )
        bad.forEachIndexed { i, t -> assertEquals("case $i", DecodeResult.Invalid, BackupCodec.decode(t)) }
    }

    @Test fun badServingsRejected() {
        fun decode(labelCalories: Int?, per: Double, amount: Double) = BackupCodec.decode(
            BackupCodec.encode(
                file(entries = listOf(FoodEntryDto(1, "2026-12-10", "x", 625, "MANUAL", "2026-12-10T08:00:00Z", labelCalories, per, amount))),
            ),
        )
        assertTrue(decode(500, 4.0, 5.0) is DecodeResult.Ok)
        assertEquals(DecodeResult.Invalid, decode(500, 0.0, 5.0))
        assertEquals(DecodeResult.Invalid, decode(500, 4.0, -1.0))
        assertEquals(DecodeResult.Invalid, decode(-5, 4.0, 5.0))
        assertEquals(DecodeResult.Invalid, decode(500, 4.0, 6.0)) // would be 750
        val badPortion = FoodEntryDto(1, "2026-12-10", "x", 1, "MANUAL", "2026-12-10T08:00:00Z", portion = 0.0)
        assertEquals(DecodeResult.Invalid, BackupCodec.decode(BackupCodec.encode(file(entries = listOf(badPortion)))))
    }

    @Test fun badFoldersRejected() {
        fun entry(id: Long, folderId: Long?, date: String = "2026-12-10") =
            FoodEntryDto(id, date, "x", 1, "MANUAL", "2026-12-10T08:00:00Z", folderId = folderId)
        fun folder(id: Long, date: String = "2026-12-10", created: String = "2026-12-10T08:00:00Z") = FoodFolderDto(id, date, "Dinner", created)
        fun decode(entries: List<FoodEntryDto>, vararg folders: FoodFolderDto) =
            BackupCodec.decode(BackupCodec.encode(file(entries = entries).copy(foodFolders = folders.toList())))
        assertTrue(decode(listOf(entry(1, 5), entry(2, null)), folder(5)) is DecodeResult.Ok)
        val bad = listOf(
            decode(listOf(entry(1, 5), entry(2, 5)), folder(5), folder(5)),
            decode(listOf(entry(1, 5)), folder(5, date = "2026-13-40")),
            decode(listOf(entry(1, 5)), folder(5, created = "yesterday")),
            decode(listOf(entry(1, 6))),
            decode(listOf(entry(1, 5, date = "2026-12-11")), folder(5)),
            decode(listOf(entry(1, null)), folder(5)),
        )
        bad.forEachIndexed { i, r -> assertEquals("case $i", DecodeResult.Invalid, r) }
    }

    @Test fun weightBoundsAccepted() {
        val f = file(weights = listOf(WeightDto("2026-12-01", 50.0), WeightDto("2026-12-02", 1000.0)))
        assertTrue(BackupCodec.decode(BackupCodec.encode(f)) is DecodeResult.Ok)
    }

    @Test fun fileNames() {
        val d = LocalDate.of(2026, 12, 12)
        assertEquals("calorie-tracker-backup-2026-12-12.json", backupFileName(d, auto = false))
        assertEquals("calorie-tracker-auto-2026-12-12.json", backupFileName(d, auto = true))
        assertFalse(backupFileName(d, true).startsWith("calorie-tracker-backup"))
    }

    private fun decodeBody(body: BodyDetailsDto): DecodeResult =
        BackupCodec.decode(BackupCodec.encode(file().copy(settings = SettingsDto(175.0, true, body))))

    private val body = BodyDetailsDto(66, "1995-03-04", "MALE", "LIGHT", "ONE")

    @Test fun bodyDetailsRoundTrip() {
        assertEquals(body, (decodeBody(body) as DecodeResult.Ok).file.settings.bodyDetails)
    }

    @Test fun badBodyDetailsRejected() {
        val bad = listOf(
            body.copy(heightIn = 47), body.copy(heightIn = 96), body.copy(birthday = "1995-02-30"),
            body.copy(birthday = "2026-12-13"), body.copy(sex = "x"), body.copy(activity = "x"), body.copy(pace = "x"),
        )
        for (b in bad) assertEquals(b.toString(), DecodeResult.Invalid, decodeBody(b))
    }

    /** Otherwise a backup would stop restoring as its owner gets older. */
    @Test fun bodyDetailsOfAnyAgeAccepted() {
        assertTrue(decodeBody(body.copy(birthday = "1936-01-01")) is DecodeResult.Ok)
    }
}
