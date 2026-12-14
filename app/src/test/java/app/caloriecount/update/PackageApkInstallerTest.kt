package app.caloriecount.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowPackageInstaller
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/** Robolectric's own session throws written bytes away; this one keeps them. */
@Implements(PackageInstaller.Session::class)
class CapturingSession : ShadowPackageInstaller.ShadowSession() {
    @Implementation
    override fun openWrite(name: String, offsetBytes: Long, lengthBytes: Long): OutputStream {
        declaredLength = lengthBytes
        return written
    }

    companion object {
        val written = ByteArrayOutputStream()
        var declaredLength = -1L
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [CapturingSession::class])
class PackageApkInstallerTest {
    @get:Rule val tmp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val system get() = context.packageManager.packageInstaller
    private val installer = PackageApkInstaller(context)
    private val events = mutableListOf<InstallEvent>()
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @Before fun setUp() {
        CapturingSession.written.reset()
        scope.launch { installer.events.collect { events += it } }
    }

    @After fun tearDown() = scope.cancel()

    private fun install(bytes: ByteArray = byteArrayOf(1, 2, 3)) = runBlocking {
        installer.install(tmp.newFile().apply { writeBytes(bytes) })
    }

    private fun result(session: Int, status: Int, confirm: Intent? = null) = installer.onResult(
        Intent().putExtra(PackageInstaller.EXTRA_SESSION_ID, session)
            .putExtra(PackageInstaller.EXTRA_STATUS, status)
            .putExtra(Intent.EXTRA_INTENT, confirm),
    )

    @Test fun sessionHoldsApkBytes() {
        val bytes = ByteArray(200_000) { (it % 13).toByte() }
        install(bytes)
        assertArrayEquals(bytes, CapturingSession.written.toByteArray())
        assertEquals(200_000L, CapturingSession.declaredLength)
        assertEquals(context.packageName, system.mySessions.single().appPackageName)
    }

    @Test fun mapsInstallResults() {
        install()
        val id = system.mySessions.single().sessionId
        val confirm = Intent("confirm")
        result(id + 100, PackageInstaller.STATUS_FAILURE)
        assertTrue(events.isEmpty())
        result(id, PackageInstaller.STATUS_PENDING_USER_ACTION, confirm)
        assertEquals("confirm", (events.single() as InstallEvent.NeedsConfirmation).intent.action)
        result(id, PackageInstaller.STATUS_FAILURE_ABORTED)
        assertEquals(InstallEvent.Failed(cancelled = true), events.last())
        install()
        result(system.mySessions.last().sessionId, PackageInstaller.STATUS_FAILURE_CONFLICT)
        assertEquals(InstallEvent.Failed(cancelled = false), events.last())
        assertEquals(3, events.size)
    }

    @Test fun abandonIgnoresLaterResults() {
        install()
        val id = system.mySessions.single().sessionId
        installer.abandon()
        result(id, PackageInstaller.STATUS_FAILURE_ABORTED)
        assertTrue(events.isEmpty())
    }
}
