package app.caloriecount.domain

import java.text.BreakIterator

/** True for one or two emoji (a skin tone or a flag counts as one), and false for blank or longer text. */
fun isValidEmoji(s: String): Boolean {
    if (s.isBlank()) return false
    val breaks = BreakIterator.getCharacterInstance()
    breaks.setText(s)
    var count = 0
    while (breaks.next() != BreakIterator.DONE) count++
    // Plain ASCII such as "ab" is two clusters but isn't an emoji.
    return count in 1..2 && s.codePoints().anyMatch { cp -> cp > 0x7F }
}

/** Emojis the tag editor offers, in groups. Every starter tag's emoji is among them. */
val EMOJI_GROUPS: List<Pair<String, List<String>>> = listOf(
    "Drinks" to listOf("🥤", "☕", "🍵", "🧃", "🥛", "🍺", "🍷", "🧋", "🧉", "🍾", "🥃", "🧊"),
    "Grains & noodles" to listOf("🍜", "🍚", "🍞", "🥐", "🥖", "🥯", "🍝", "🍛", "🥞", "🥧", "🍙", "🍘"),
    "Meat & seafood" to listOf("🍖", "🥩", "🍗", "🥓", "🐟", "🍣", "🦐", "🦞", "🌭", "🦑", "🦀", "🍤"),
    "Eggs & dairy" to listOf("🥚", "🧀", "🧈", "🍳", "🍨", "🍮"),
    "Vegetables" to listOf("🥗", "🥕", "🥦", "🍅", "🥒", "🌽", "🥔", "🍄", "🥬", "🧅", "🧄", "🌶"),
    "Fruit" to listOf("🍎", "🍌", "🍇", "🍓", "🍊", "🍉", "🍑", "🥑", "🍍", "🥝", "🍈", "🍋"),
    "Snacks & sweets" to listOf("🍪", "🍰", "🍫", "🍩", "🍦", "🍿", "🥜", "🍬", "🍭", "🍯", "🧁", "🥨"),
    "Meals & dishes" to listOf("🍕", "🍔", "🌮", "🌯", "🍲", "🥪", "🍟", "🥘", "🥙", "🍱", "🧆", "🥡"),
)
