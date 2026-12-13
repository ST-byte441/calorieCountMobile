package app.caloriecount.domain

import java.time.LocalDate
import java.time.ZoneId

fun interface Today {
    fun date(): LocalDate

    companion object {
        val system = Today { LocalDate.now(ZoneId.systemDefault()) }
    }
}
