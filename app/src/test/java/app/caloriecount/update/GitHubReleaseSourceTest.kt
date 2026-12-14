package app.caloriecount.update

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.io.IOException

class GitHubReleaseSourceTest {
    private lateinit var server: MockWebServer
    private val hash = "AB".repeat(32)

    @Before fun setUp() { server = MockWebServer().apply { start() } }
    @After fun tearDown() { server.shutdown() }

    private fun latest() = runBlocking { GitHubReleaseSource(OkHttpClient(), server.url("/latest").toString()).latest() }

    private fun reply(
        tag: String = "v1.2", asset: String = "calorieCount.apk", digest: String? = "sha256:$hash", body: String? = "- Faster",
    ) = MockResponse().setBody(
        """{"tag_name":"$tag","body":${body?.let { "\"$it\"" }},"id":7,"assets":[
            {"name":"other.txt","size":1,"digest":null,"browser_download_url":"https://example.com/other"},
            {"name":"$asset","size":123,"digest":${digest?.let { "\"$it\"" }},"browser_download_url":"https://example.com/a.apk"}]}""",
    )

    @Test fun readsRelease() {
        server.enqueue(reply())
        assertEquals(Release("1.2", "- Faster", "https://example.com/a.apk", 123, hash.lowercase()), latest())
        assertEquals("CalorieTracker", server.takeRequest().getHeader("User-Agent"))
    }

    @Test fun missingNotesAreEmpty() {
        server.enqueue(reply(body = null))
        assertEquals("", latest()!!.notes)
    }

    @Test fun ignoresUnusableRelease() {
        listOf(
            reply(tag = "nightly"), reply(asset = "renamed.apk"), reply(digest = null),
            reply(digest = "md5:$hash"), reply(digest = "sha256:abc"),
        ).forEach { server.enqueue(it); assertNull(latest()) }
    }

    @Test fun errorsThrowIOException() {
        listOf(
            MockResponse().setResponseCode(403), MockResponse().setResponseCode(500), MockResponse().setBody("<html>"),
        ).forEach { server.enqueue(it); assertThrows(IOException::class.java) { latest() } }
    }
}
