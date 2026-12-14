package app.caloriecount.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ApkDownloaderTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var server: MockWebServer
    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private val dir get() = File(tmp.root, "updates")

    @Before fun setUp() { server = MockWebServer().apply { start() } }
    @After fun tearDown() { try { server.shutdown() } catch (_: IOException) {} }

    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun release(version: String = "1.2", bytes: ByteArray = apk) =
        Release(version, "", server.url("/a.apk").toString(), bytes.size.toLong(), sha256(bytes))

    private fun serve(bytes: ByteArray = apk) = MockResponse().setBody(Buffer().write(bytes))

    private val downloader by lazy { ApkDownloader(OkHttpClient(), dir) }
    private fun fetch(r: Release = release(), onProgress: (Int) -> Unit = {}) = runBlocking { downloader.fetch(r, onProgress) }
    private fun names() = dir.list().orEmpty().toList()

    @Test fun downloadsAndVerifies() {
        server.enqueue(serve())
        val progress = mutableListOf<Int>()
        val file = fetch { progress += it }
        assertArrayEquals(apk, file.readBytes())
        assertEquals(100, progress.last())
        assertEquals(progress.distinct().sorted(), progress)
        assertEquals(listOf("calorieCount-1.2.apk"), names())
        assertEquals(USER_AGENT, server.takeRequest().getHeader("User-Agent"))
    }

    @Test fun wrongChecksumIsDeleted() {
        server.enqueue(serve(apk.copyOf().also { it[5] = 99 }))
        assertThrows(BadDownloadException::class.java) { fetch() }
        assertEquals(emptyList<String>(), names())
    }

    @Test fun truncatedDownloadIsDeleted() {
        server.enqueue(serve().setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        assertThrows(IOException::class.java) { fetch() }
        assertEquals(emptyList<String>(), names())
    }

    @Test fun httpErrorThrows() {
        server.enqueue(MockResponse().setResponseCode(404))
        assertThrows(IOException::class.java) { fetch() }
        assertEquals(emptyList<String>(), names())
    }

    @Test fun oversizedDownloadStops() {
        // At this rate the whole body would take over a minute, so finishing in time means it stopped early.
        val huge = ByteArray(3_000_000)
        server.enqueue(serve(huge).throttleBody(40_000, 1, TimeUnit.SECONDS))
        val small = release(bytes = ByteArray(1_000))
        runBlocking { withTimeout(10_000) { assertThrows(BadDownloadException::class.java) { fetch(small) } } }
        assertEquals(emptyList<String>(), names())
    }

    @Test fun reusesVerifiedFile() {
        server.enqueue(serve())
        val file = fetch()
        fetch()
        assertEquals(1, server.requestCount)
        file.writeBytes(byteArrayOf(1))
        server.enqueue(serve())
        assertArrayEquals(apk, fetch().readBytes())
        assertEquals(2, server.requestCount)
    }

    @Test fun removesOtherVersions() {
        server.enqueue(serve())
        server.enqueue(serve())
        fetch(release("1.2"))
        fetch(release("1.3"))
        assertEquals(listOf("calorieCount-1.3.apk"), names())
        downloader.clear()
        assertEquals(emptyList<String>(), names())
    }

    @Test fun cancelDeletesPart() = runBlocking {
        server.enqueue(serve().throttleBody(30_000, 5, TimeUnit.SECONDS))
        val started = CountDownLatch(1)
        val job = launch(Dispatchers.Default) { downloader.fetch(release()) { if (it > 0) started.countDown() } }
        assertEquals(true, started.await(10, TimeUnit.SECONDS))
        assertFalse(names().isEmpty())
        withTimeout(3_000) { job.cancelAndJoin() } // must not wait for the stalled read
        assertEquals(emptyList<String>(), names())
    }
}
