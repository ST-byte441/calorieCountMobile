package app.caloriecount.domain

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EmojiCatalogTest {
    @Test fun validAcceptsSingleAndSkinToneAndFlag() {
        assertTrue(isValidEmoji("🍎"))
        assertTrue(isValidEmoji("👍🏽")) // thumbs up, medium skin tone
        assertTrue(isValidEmoji("🇺🇸")) // US flag
        assertTrue(isValidEmoji("🍎🍌")) // two
    }

    @Test fun rejectsLongText() {
        assertFalse(isValidEmoji(""))
        assertFalse(isValidEmoji("   "))
        assertFalse(isValidEmoji("🍎🍌🍊"))
        assertFalse(isValidEmoji("abc"))
    }

    @Test fun starterEmojisAreInCatalog() {
        val all = EMOJI_GROUPS.flatMap { it.second }.toSet()
        DEFAULT_GROUPS.flatMap { it.tags }.forEach { assertTrue("${it.first} missing", it.first in all) }
        assertEquals(
            listOf("Drinks", "Grains & noodles", "Meat & seafood", "Eggs & dairy", "Vegetables", "Fruit", "Snacks & sweets", "Meals & dishes"),
            EMOJI_GROUPS.map { it.first },
        )
        assertTrue(all.size in 70..100)
        assertTrue(all.all(::isValidEmoji))
    }
}
