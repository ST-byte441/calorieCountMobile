package app.caloriecount.data.db

import androidx.room.TypeConverter
import java.time.Instant
import java.time.LocalDate

class Converters {
    @TypeConverter fun localDateToLong(value: LocalDate): Long = value.toEpochDay()
    @TypeConverter fun longToLocalDate(value: Long): LocalDate = LocalDate.ofEpochDay(value)
    @TypeConverter fun instantToLong(value: Instant): Long = value.toEpochMilli()
    @TypeConverter fun longToInstant(value: Long): Instant = Instant.ofEpochMilli(value)
    @TypeConverter fun sourceToString(value: EntrySource): String = value.name
    @TypeConverter fun stringToSource(value: String): EntrySource = EntrySource.valueOf(value)
}
