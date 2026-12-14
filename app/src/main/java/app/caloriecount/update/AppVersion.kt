package app.caloriecount.update

/** A dotted release number. Missing parts count as zero, so 1.2 and 1.2.0 compare as equal. */
data class AppVersion(val parts: List<Int>) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int {
        for (i in 0 until maxOf(parts.size, other.parts.size)) {
            val c = (parts.getOrElse(i) { 0 }).compareTo(other.parts.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    companion object {
        private val FORMAT = Regex("""v?(\d+(?:\.\d+)*)""")

        /** Accepts "1.2" or "v1.2"; null for anything else. */
        fun parse(s: String): AppVersion? {
            val digits = FORMAT.matchEntire(s)?.groupValues?.get(1) ?: return null
            return AppVersion(digits.split('.').map { it.toIntOrNull() ?: return null })
        }
    }
}
