package app.caloriecount.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    private fun v(s: String) = AppVersion.parse(s)!!

    @Test fun comparesNumerically() {
        assertTrue(v("1.10") > v("1.9"))
        assertTrue(v("1.2.1") > v("1.2"))
        assertEquals(0, v("1.2").compareTo(v("1.2.0")))
        assertEquals(0, v("v1.2").compareTo(v("1.2")))
    }

    @Test fun rejectsOtherFormats() {
        listOf("", "v", "1.2-beta", "1..2", "99999999999").forEach { assertNull(it, AppVersion.parse(it)) }
    }
}
