package app.caloriecount.update

import kotlinx.serialization.Serializable

/** A published version. [version] has no leading "v"; [sha256] is lowercase hex. */
@Serializable
data class Release(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String,
)

interface ReleaseSource {
    /** The latest release, or null if there is none the app can use. Throws IOException if it can't be read. */
    suspend fun latest(): Release?
}
