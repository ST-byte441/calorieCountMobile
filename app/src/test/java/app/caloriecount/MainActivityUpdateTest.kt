package app.caloriecount

import android.content.Intent
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.settings.SettingsStore
import app.caloriecount.update.ApkDownloader
import app.caloriecount.update.ApkInstaller
import app.caloriecount.update.InstallEvent
import app.caloriecount.update.Release
import app.caloriecount.update.ReleaseSource
import app.caloriecount.update.UpdateManager
import app.caloriecount.update.UpdateState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class MainActivityUpdateTest {
    @get:Rule val tmp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 4)

    @After fun tearDown() = scope.cancel()

    private fun settle(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Thread.sleep(5) }
        assertTrue(done())
    }

    @Test fun confirmationWaitsForResume() {
        val apk = byteArrayOf(1, 2, 3)
        val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
        val manager = UpdateManager(
            source = object : ReleaseSource {
                override suspend fun latest() = Release("9.9", "", "https://example.invalid/a.apk", 3, sha)
            },
            downloader = ApkDownloader(OkHttpClient(), tmp.root),
            installer = object : ApkInstaller {
                override fun canInstall() = true
                override suspend fun install(apk: File) = Unit
                override fun abandon() = Unit
                override val events = this@MainActivityUpdateTest.events
            },
            settings = SettingsStore(PreferenceDataStoreFactory.create { File(tmp.newFolder(), "s.preferences_pb") }),
            installedVersion = "1.0", autoCheckAllowed = false, scope = scope,
        )
        val app = ApplicationProvider.getApplicationContext<CalorieApp>()
        app.container = AppContainer(app, manager)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            manager.checkNow()
            settle { manager.state.value is UpdateState.Available }
            File(tmp.root, "calorieCount-9.9.apk").writeBytes(apk) // already downloaded, so no network is needed
            manager.update()
            settle { manager.state.value is UpdateState.Installing }

            scenario.moveToState(Lifecycle.State.CREATED)
            events.tryEmit(InstallEvent.NeedsConfirmation(Intent("confirm")))
            settle { manager.state.value is UpdateState.ConfirmInstall }
            scenario.onActivity { assertNull(shadowOf(it).nextStartedActivity) }

            scenario.moveToState(Lifecycle.State.RESUMED)
            settle { manager.state.value is UpdateState.Installing }
            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            scenario.onActivity {
                assertEquals("confirm", shadowOf(it).nextStartedActivity.action)
                assertNull(shadowOf(it).nextStartedActivity)
            }
        }
    }
}
