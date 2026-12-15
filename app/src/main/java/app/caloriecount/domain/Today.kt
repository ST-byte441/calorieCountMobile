package app.caloriecount.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

fun interface Today {
    fun date(): LocalDate

    companion object {
        val system = Today { LocalDate.now(ZoneId.systemDefault()) }
    }
}

/** The current local date and time. Tests supply a fixed one. */
fun interface LocalClock {
    fun now(): LocalDateTime

    companion object {
        val system = LocalClock { LocalDateTime.now(ZoneId.systemDefault()) }
    }
}
