package app.caloriecount.update

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

const val USER_AGENT = "CalorieTracker"
private const val LATEST_URL = "https://api.github.com/repos/ST-byte441/calorieCountMobile/releases/latest"
private const val ASSET_NAME = "calorieCount.apk"

class GitHubReleaseSource(
    private val client: OkHttpClient,
    private val url: String = LATEST_URL,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ReleaseSource {

    @Serializable
    private data class Reply(
        @SerialName("tag_name") val tag: String,
        val body: String? = null,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    private data class Asset(
        val name: String,
        val size: Long,
        val digest: String? = null,
        @SerialName("browser_download_url") val url: String,
    )

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun latest(): Release? = runInterruptible(io) {
        val request = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/vnd.github+json")
            .build()
        val text = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body!!.string()
        }
        val reply = try {
            json.decodeFromString<Reply>(text)
        } catch (e: SerializationException) {
            throw IOException("Unreadable release", e)
        }
        toRelease(reply)
    }

    private fun toRelease(reply: Reply): Release? {
        if (AppVersion.parse(reply.tag) == null) return null
        val asset = reply.assets.find { it.name == ASSET_NAME } ?: return null
        val sha256 = asset.digest?.let { DIGEST.matchEntire(it) }?.groupValues?.get(1) ?: return null
        return Release(reply.tag.removePrefix("v"), reply.body.orEmpty().trim(), asset.url, asset.size, sha256.lowercase())
    }

    private companion object {
        val DIGEST = Regex("sha256:([0-9a-fA-F]{64})")
    }
}
