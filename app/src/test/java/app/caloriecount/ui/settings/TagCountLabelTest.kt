package app.caloriecount.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class TagCountLabelTest {
    @Test fun countReadsNaturally() {
        assertEquals("No tags", tagCountLabel(0))
        assertEquals("1 tag", tagCountLabel(1))
        assertEquals("5 tags", tagCountLabel(5))
    }
}
