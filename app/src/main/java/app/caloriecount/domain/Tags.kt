package app.caloriecount.domain

/**
 * (emoji, name) of the tags the app started with before there were groups. Don't change it: old databases and
 * backups are upgraded with it. New defaults go in [DEFAULT_GROUPS].
 */
val ORIGINAL_TAGS: List<Pair<String, String>> = listOf(
    "\uD83E\uDD64" to "Beverage",
    "\u2615" to "Coffee & tea",
    "\uD83C\uDF5C" to "Noodles",
    "\uD83C\uDF5A" to "Rice",
    "\uD83C\uDF5E" to "Bread",
    "\uD83C\uDF56" to "Meat",
    "\uD83D\uDC1F" to "Seafood",
    "\uD83E\uDD5A" to "Eggs & dairy",
    "\uD83E\uDD57" to "Vegetables",
    "\uD83C\uDF4E" to "Fruit",
    "\uD83C\uDF6A" to "Snack",
    "\uD83C\uDF70" to "Dessert",
)
