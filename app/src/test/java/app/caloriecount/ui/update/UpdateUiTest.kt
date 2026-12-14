package app.caloriecount.ui.update

import android.content.Intent
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.caloriecount.AppContainer
import app.caloriecount.CalorieApp
import app.caloriecount.MainActivity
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.security.MessageDigest
import java.time.Instant

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h900dp-xhdpi")
class UpdateUiTest {
    @get:Rule(order = 0) val tmp = TemporaryFolder()
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    private val release = Release("1.2", "- Faster charts", "https://example.invalid/a.apk", 1, "00")
    private val buttons = listOf("Later", "Update", "Cancel", "Open settings", "Try again")

    private fun show(content: @Composable () -> Unit) {
        rule.runOnUiThread { rule.activity.setContent { MaterialTheme { content() } } }
        rule.waitForIdle()
    }

    private fun assertButtons(expected: List<String>) =
        assertEquals(expected, buttons.filter { rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() })

    /** State, its text, and its buttons. */
    private val copy = listOf(
        Triple(UpdateState.Available(release), "Version 1.2 is available", listOf("Later", "Update")),
        Triple(UpdateState.Downloading(release, 40), "Downloading version 1.2… 40%", listOf("Cancel")),
        Triple(
            UpdateState.NeedsPermission(release),
            "Allow Calorie Tracker to install updates, then come back here.", listOf("Cancel", "Open settings"),
        ),
        Triple(
            UpdateState.ConfirmInstall(release, Intent()),
            "Installing version 1.2. The app will close when it's done.", listOf("Cancel"),
        ),
        Triple(
            UpdateState.Installing(release),
            "Installing version 1.2. The app will close when it's done.", listOf("Cancel"),
        ),
        Triple(UpdateState.Failed(release, "Broken."), "Broken.", listOf("Later", "Try again")),
    )

    @Test fun bannerVisibility() {
        copy.forEach { (state) -> assertEquals(state.toString(), true, shouldShowUpdateBanner(state, null)) }
        listOf(UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate, UpdateState.Failed(null, "x"))
            .forEach { assertEquals(it.toString(), false, shouldShowUpdateBanner(it, null)) }
        val available = UpdateState.Available(release)
        assertEquals(false, shouldShowUpdateBanner(available, "1.2"))
        assertEquals(true, shouldShowUpdateBanner(available, "1.1")) // a newer one than was dismissed
        assertEquals(true, shouldShowUpdateBanner(UpdateState.Downloading(release, 1), "1.2"))
    }

    @Test fun bannerShowsCopyForEachState() {
        copy.forEach { (state, text, expected) ->
            val taps = mutableListOf<String>()
            show { UpdateBanner(state, { taps += "update" }, { taps += "later" }, { taps += "cancel" }, { taps += "allow" }) }
            rule.onNodeWithText(text).assertIsDisplayed()
            assertButtons(expected)
            expected.forEach { rule.onNodeWithText(it).performClick() }
            val names = mapOf("Later" to "later", "Update" to "update", "Cancel" to "cancel", "Open settings" to "allow", "Try again" to "update")
            assertEquals(expected.map { names[it] }, taps)
        }
    }

    @Test fun availableShowsNotes() {
        show { UpdateBanner(UpdateState.Available(release), {}, {}, {}, {}) }
        rule.onNodeWithText("- Faster charts").assertIsDisplayed()
    }

    private fun showSection(state: UpdateState, onCheck: () -> Unit = {}, onAuto: (Boolean) -> Unit = {}) = show {
        UpdateSection(state, "1.1", autoCheck = true, onAuto, onCheck, onUpdate = {}, onCancel = {}, onAllow = {})
    }

    @Test fun sectionShowsCopyForEachState() {
        copy.forEach { (state, text, expected) ->
            showSection(state)
            rule.onNodeWithText(text).assertIsDisplayed()
            assertButtons(expected - "Later")
            rule.onNodeWithText("Version 1.1").assertIsDisplayed()
        }
        showSection(UpdateState.Checking)
        rule.onNodeWithText("Checking…").assertIsDisplayed()
        showSection(UpdateState.Failed(null, "No luck."))
        rule.onNodeWithText("No luck.").assertIsDisplayed()
        assertButtons(emptyList())
        var checks = 0
        showSection(UpdateState.UpToDate, onCheck = { checks++ })
        rule.onNodeWithText("Up to date").assertIsDisplayed()
        rule.onNodeWithText("Check now").performClick()
        assertEquals(1, checks)
    }

    @Test fun sectionShowsFailedCheckNextToKnownUpdate() {
        showSection(UpdateState.Available(release, "No luck."))
        rule.onNodeWithText("No luck.").assertIsDisplayed()
        assertButtons(listOf("Update"))
    }

    /** Restarts the app's screen with an updater that finds version 9.9. */
    private fun launchOfferingUpdate(notes: String = "", apk: ByteArray? = null): UpdateManager {
        val app = rule.activity.application as CalorieApp
        val manager = UpdateManager(
            source = object : ReleaseSource { 
                override suspend fun latest() = release.copy(
                    version = "9.9", notes = notes, sizeBytes = apk?.size?.toLong() ?: 1,
                    sha256 = apk?.let { MessageDigest.getInstance("SHA-256").digest(it).joinToString("") { b -> "%02x".format(b) } } ?: "00",
                )
            },
            downloader = ApkDownloader(OkHttpClient(), File(tmp.root, "updates")),
            installer = object : ApkInstaller {
                override fun canInstall() = false
                override suspend fun install(apk: File) = Unit
                override fun abandon() = Unit
                override val events = MutableSharedFlow<InstallEvent>()
            },
            settings = app.container.settings, installedVersion = "1.1", autoCheckAllowed = true,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        )
        runBlocking { // the settings store outlives a single test
            app.container.settings.dismissUpdate("")
            app.container.settings.recordUpdateCheck(Instant.EPOCH, null)
        }
        rule.runOnUiThread { app.container = AppContainer(app, manager) }
        rule.activityRule.scenario.recreate()

        rule.waitUntilExactlyOneExists(hasText("Version 9.9 is available"), 10_000)
        apk?.let { File(tmp.root, "updates").apply { mkdirs() }.resolve("calorieCount-9.9.apk").writeBytes(it) }
        return manager
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun bannerLeavesAddFoodUsable() = assertAddFoodUsable()

    @Test @Config(qualifiers = "w640dp-h360dp-xhdpi") fun bannerLeavesAddFoodUsableInLandscape() = assertAddFoodUsable()

    private fun assertAddFoodUsable() {
        launchOfferingUpdate(notes = (1..8).joinToString("\n") { "- Change $it" })
        rule.onNodeWithText("+ Add food").assertIsDisplayed().assertHeightIsAtLeast(40.dp)
        rule.onNodeWithText("Update").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(40.dp)
        rule.onNodeWithText("+ Add food").performClick()
        rule.onNodeWithText("What did you eat?").assertExists()
    }

    @Test fun missingPermissionPageDoesNotCrash() {
        val manager = launchOfferingUpdate(apk = byteArrayOf(1, 2, 3))
        rule.onNodeWithText("Update").performClick()
        rule.waitUntil(10_000) {
            ShadowLooper.idleMainLooper()
            manager.state.value is UpdateState.NeedsPermission
        }
        shadowOf(rule.activity.application).checkActivities(true) // as on a device without that page
        rule.onNodeWithText("Open settings").performClick()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("Version 9.9 is available").assertIsDisplayed()
    }

    @Test fun laterHidesBannerButSettingsStillOffersUpdate() {
        launchOfferingUpdate()
        rule.onNodeWithText("Later").performClick()
        rule.waitUntilDoesNotExist(hasText("Version 9.9 is available"), 10_000)
        rule.onNode(hasText("Settings") and hasClickAction()).performClick()
        rule.onNodeWithText("Version 9.9 is available").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Update").performScrollTo().assertIsDisplayed()
    }
}
