package app.caloriecount.update

import android.content.Intent
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class UpdateManagerTest {
    @get:Rule val tmp = TemporaryFolder()

    private class FakeSource : ReleaseSource {
        var reply: () -> Release? = { null }
        var requests = 0
        override suspend fun latest(): Release? { requests++; return reply() }
    }

    private class FakeInstaller : ApkInstaller {
        var allowed = true
        var failure: Exception? = null
        val installed = mutableListOf<File>()
        var abandoned = 0
        override val events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 8)
        override fun canInstall() = allowed
        var onInstall: suspend () -> Unit = {}
        override suspend fun install(apk: File) { failure?.let { throw it }; installed += apk; onInstall() }
        override fun abandon() { abandoned++ }
    }

    private lateinit var server: MockWebServer
    private val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + main)
    private val source = FakeSource()
    private val installer = FakeInstaller()
    private val apk = ByteArray(200_000) { 7 }
    private val dir get() = File(tmp.root, "updates")
    private lateinit var settings: SettingsStore
    private var now = Instant.parse("2026-12-14T10:00:00Z")

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        settings = SettingsStore(PreferenceDataStoreFactory.create { File(tmp.root, "s.preferences_pb") })
    }

    @After fun tearDown() {
        scope.cancel()
        main.close()
        try { server.shutdown() } catch (_: IOException) {}
    }

    private fun manager(installed: String = "1.1", auto: Boolean = true) =
        UpdateManager(source, ApkDownloader(OkHttpClient(), dir), installer, settings, installed, auto, scope) { now }

    private fun release(version: String = "1.2") = Release(
        version, "- Notes", server.url("/a.apk").toString(), apk.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) },
    )

    private fun serve(bytes: ByteArray = apk) = MockResponse().setBody(Buffer().write(bytes))

    private fun onMain(block: suspend () -> Unit) = runBlocking { withContext(main) { block() } }
    private fun UpdateManager.open() = runBlocking { withContext(main) { onAppOpened() }.join() }
    private inline fun <reified S : UpdateState> UpdateManager.await(): S =
        runBlocking { withTimeout(10_000) { state.first { it is S } as S } }
    private fun stored() = runBlocking { settings.settings.first() }

    /** A manager already offering 1.2. */
    private fun offering(): UpdateManager {
        source.reply = { release() }
        return manager().also { it.open(); it.await<UpdateState.Available>() }
    }

    private fun installing(): UpdateManager {
        server.enqueue(serve())
        val m = offering()
        onMain { m.update() }
        runBlocking { withTimeout(10_000) { while (installer.installed.isEmpty()) kotlinx.coroutines.delay(5) } }
        m.await<UpdateState.Installing>()
        return m
    }

    @Test fun newerReleaseIsAvailable() {
        assertEquals(release(), offering().await<UpdateState.Available>().release)
        assertEquals(now, stored().lastUpdateCheckAt)
    }

    @Test fun sameOrOlderReleaseIsUpToDate() {
        listOf("1.1", "1.0", null).forEach { v ->
            source.reply = { v?.let { release(it) } }
            val m = manager()
            onMain { m.checkNow() }
            m.await<UpdateState.UpToDate>()
        }
    }

    @Test fun autoCheckRunsAtMostOncePerDay() {
        val m = manager()
        m.open()
        assertEquals(1, source.requests)
        now += Duration.ofHours(24) - Duration.ofMinutes(1)
        m.open()
        assertEquals(1, source.requests)
        now += Duration.ofMinutes(1)
        m.open()
        assertEquals(2, source.requests)
    }

    @Test fun clockMovedBackStillChecks() {
        val m = manager()
        m.open()
        now -= Duration.ofDays(30)
        m.open()
        assertEquals(2, source.requests)
    }

    @Test fun noAutoCheckWhenOffOrDebuggable() {
        val debug = manager(auto = false)
        debug.open()
        runBlocking { settings.setAutoUpdateCheck(false) }
        val off = manager()
        off.open()
        assertEquals(0, source.requests)
        onMain { off.checkNow() }
        off.await<UpdateState.UpToDate>()
        assertEquals(1, source.requests)
    }

    @Test fun autoCheckFailureIsSilent() {
        source.reply = { throw IOException("offline") }
        val m = manager()
        m.open()
        assertEquals(UpdateState.Idle, m.state.value)
        assertNull(stored().lastUpdateCheckAt)
        m.open()
        assertEquals(2, source.requests)
    }

    @Test fun checkNowFailureShowsMessage() {
        source.reply = { throw IOException("offline") }
        val m = manager()
        onMain { m.checkNow() }
        assertEquals(UpdateState.Failed(null, "Couldn't check for updates. Try again later."), m.await<UpdateState.Failed>())
    }

    @Test fun failedCheckNowKeepsKnownUpdate() {
        val m = offering()
        source.reply = { throw IOException("offline") }
        onMain { m.checkNow() }
        assertEquals(
            UpdateState.Available(release(), "Couldn't check for updates. Try again later."),
            m.await<UpdateState.Available>(),
        )
    }

    @Test fun cancelDuringInstallStaysAvailable() {
        // Like Android: abandoning the session makes the write in progress fail with IOException.
        installer.onInstall = {
            withContext(kotlinx.coroutines.NonCancellable) {
                while (installer.abandoned == 0) kotlinx.coroutines.delay(5)
                kotlinx.coroutines.delay(50)
            }
            throw IOException("session abandoned")
        }
        val m = installing()
        onMain { m.cancel() }
        runBlocking { kotlinx.coroutines.delay(400) }
        assertEquals(UpdateState.Available(release()), m.state.value)
    }

    @Test fun cancelledUpdateFinishesBeforeTheNextStarts() {
        var running = 0
        var most = 0
        installer.onInstall = {
            most = maxOf(most, ++running)
            withContext(kotlinx.coroutines.NonCancellable) { kotlinx.coroutines.delay(300) }
            running--
        }
        val m = installing()
        repeat(3) { onMain { m.cancel(); m.update() } }
        runBlocking { withTimeout(10_000) { while (installer.installed.size < 2) kotlinx.coroutines.delay(5) } }
        m.await<UpdateState.Installing>()
        runBlocking { kotlinx.coroutines.delay(500) }
        assertEquals(1, most)
        assertEquals(UpdateState.Installing(release()), m.state.value)
    }

    @Test fun permissionRequestCanBeCancelled() {
        installer.allowed = false
        server.enqueue(serve())
        val m = offering()
        onMain { m.update() }
        m.await<UpdateState.NeedsPermission>()
        onMain { m.cancel() }
        assertEquals(UpdateState.Available(release()), m.state.value)
        assertEquals(0, installer.abandoned)
    }

    @Test fun failureCanBeDismissed() {
        server.enqueue(MockResponse().setResponseCode(500))
        val m = offering()
        onMain { m.update() }
        m.await<UpdateState.Failed>()
        onMain { m.dismiss() }
        assertEquals(UpdateState.Available(release()), m.state.value)
        runBlocking { withTimeout(5_000) { settings.settings.first { it.dismissedUpdateVersion == "1.2" } } }
    }

    @Test fun cachedReleaseSurvivesRestart() {
        offering()
        val restarted = manager()
        restarted.open()
        assertEquals(UpdateState.Available(release()), restarted.state.value)
        assertEquals(1, source.requests)
    }

    @Test fun afterUpdatingNothingIsOfferedAndDownloadIsRemoved() {
        installing()
        assertEquals(1, dir.list()!!.size)
        val updated = manager(installed = "1.2")
        updated.open()
        assertEquals(UpdateState.Idle, updated.state.value)
        assertEquals(0, dir.list()!!.size)
    }

    @Test fun updateDownloadsThenInstalls() {
        installing()
        assertEquals("calorieCount-1.2.apk", installer.installed.single().name)
    }

    @Test fun asksForPermissionThenContinues() {
        installer.allowed = false
        server.enqueue(serve())
        val m = offering()
        onMain { m.update() }
        m.await<UpdateState.NeedsPermission>()
        onMain { m.onResumed() }
        assertEquals(UpdateState.NeedsPermission(release()), m.state.value)
        installer.allowed = true
        onMain { m.onResumed() }
        m.await<UpdateState.Installing>()
        assertEquals(1, server.requestCount)
    }

    @Test fun failedDownloadShowsMessageAndCanRetry() {
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(serve(ByteArray(apk.size)))
        server.enqueue(serve())
        val m = offering()
        onMain { m.update() }
        assertEquals("Download failed. Check your connection and try again.", m.await<UpdateState.Failed>().message)
        onMain { m.update() }
        runBlocking { withTimeout(10_000) { m.state.first { it is UpdateState.Failed && it.message == "The download was damaged. Try again." } } }
        onMain { m.update() }
        m.await<UpdateState.Installing>()
    }

    @Test fun failedInstallShowsMessage() {
        val message = "The update couldn't be installed. Your current version still works."
        val m = installing()
        onMain { installer.events.emit(InstallEvent.Failed(cancelled = false)) }
        assertEquals(UpdateState.Failed(release(), message), m.await<UpdateState.Failed>())
        installer.failure = SecurityException("no")
        onMain { m.update() }
        m.await<UpdateState.Failed>()
    }

    @Test fun cancelledInstallReturnsToAvailable() {
        val m = installing()
        val intent = Intent("confirm")
        onMain { installer.events.emit(InstallEvent.NeedsConfirmation(intent)) }
        assertEquals(intent, m.await<UpdateState.ConfirmInstall>().intent)
        onMain { m.onConfirmationShown() }
        assertEquals(UpdateState.Installing(release()), m.state.value)
        onMain { installer.events.emit(InstallEvent.Failed(cancelled = true)) }
        m.await<UpdateState.Available>()
    }

    private fun slowDownload(): UpdateManager {
        server.enqueue(serve().throttleBody(20_000, 1, TimeUnit.SECONDS))
        val m = offering()
        onMain { m.update() }
        runBlocking { withTimeout(10_000) { m.state.first { it is UpdateState.Downloading && it.percent > 0 } } }
        return m
    }

    @Test fun secondTapDoesNothing() {
        val m = slowDownload()
        onMain { m.update() }
        runBlocking { kotlinx.coroutines.delay(300) }
        assertEquals(1, server.requestCount)
    }

    @Test fun checkDuringDownloadIsIgnored() {
        val m = slowDownload()
        now += Duration.ofDays(2)
        onMain { m.checkNow() }
        onMain { m.onAppOpened() } // not joined: the job it returns is the running download
        assertEquals(1, source.requests)
        assertEquals(true, m.state.value is UpdateState.Downloading)
    }

    @Test fun cancelStopsDownloadAndAbandonsInstall() {
        val m = slowDownload()
        onMain { m.cancel() }
        assertEquals(UpdateState.Available(release()), m.state.value)
        runBlocking { withTimeout(5_000) { while (dir.list()!!.isNotEmpty()) kotlinx.coroutines.delay(5) } }
        assertEquals(UpdateState.Available(release()), m.state.value)

        server.enqueue(serve())
        onMain { m.update() }
        m.await<UpdateState.Installing>()
        onMain { m.cancel() }
        assertEquals(UpdateState.Available(release()), m.state.value)
        assertEquals(1, installer.abandoned)
        onMain { installer.events.emit(InstallEvent.Failed(cancelled = true)) } // late result changes nothing
        assertEquals(UpdateState.Available(release()), m.state.value)
    }

    @Test fun dismissStoresVersion() {
        val m = offering()
        onMain { m.dismiss() }
        runBlocking { withTimeout(5_000) { settings.settings.first { it.dismissedUpdateVersion == "1.2" } } }
        assertNotNull(m.await<UpdateState.Available>())
    }
}
