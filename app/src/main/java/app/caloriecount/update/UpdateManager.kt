package app.caloriecount.update

import app.caloriecount.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant

private val CHECK_INTERVAL: Duration = Duration.ofHours(24)
private const val CHECK_FAILED = "Couldn't check for updates. Try again later."
private const val DOWNLOAD_FAILED = "Download failed. Check your connection and try again."
private const val DOWNLOAD_DAMAGED = "The download was damaged. Try again."
private const val INSTALL_FAILED = "The update couldn't be installed. Your current version still works."

/**
 * Finds, downloads and installs updates. One instance lives as long as the process, so a download carries on
 * across screens. Call every function on the thread [scope] runs on.
 */
class UpdateManager(
    private val source: ReleaseSource,
    private val downloader: ApkDownloader,
    private val installer: ApkInstaller,
    private val settings: SettingsStore,
    val installedVersion: String,
    private val autoCheckAllowed: Boolean,
    private val scope: CoroutineScope,
    private val now: () -> Instant = Instant::now,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    /** The current check or update. */
    private var job: Job? = null

    /** A cancelled update can take a moment to let go of its file and session; the next one waits for it. */
    private val updateLock = Mutex()

    init {
        scope.launch { installer.events.collect(::onInstallEvent) }
    }

    /** Offers the update found by an earlier check, then checks again if a day has passed. */
    fun onAppOpened(): Job {
        job?.let { if (it.isActive) return it }
        return scope.launch {
            try {
                val s = settings.settings.first()
                val known = s.cachedRelease?.takeIf(::isNewer)
                val current = _state.value
                if (current is UpdateState.Idle || current is UpdateState.Failed && current.release == null) {
                    if (known != null) _state.value = UpdateState.Available(known) else clearDownloads()
                }
                if (autoCheckAllowed && s.autoUpdateCheck && isDue(s.lastUpdateCheckAt) && !isUpdating()) check()
            } catch (_: IOException) {
                // Stay quiet; the next open tries again.
            }
        }.also { job = it }
    }

    fun checkNow() {
        if (isUpdating() || _state.value is UpdateState.Checking) return
        job?.cancel()
        val known = (_state.value as? UpdateState.Available)?.release
        _state.value = UpdateState.Checking
        job = scope.launch {
            try {
                check()
            } catch (_: IOException) {
                _state.value =
                    if (known != null) UpdateState.Available(known, CHECK_FAILED) else UpdateState.Failed(null, CHECK_FAILED)
            }
        }
    }

    fun update() {
        val release = when (val s = _state.value) {
            is UpdateState.Available -> s.release
            is UpdateState.NeedsPermission -> s.release
            is UpdateState.Failed -> s.release
            else -> null
        } ?: return
        job?.cancel()
        _state.value = UpdateState.Downloading(release, 0)
        job = scope.launch { updateLock.withLock { downloadAndInstall(release) } }
    }

    /** Continues once the user comes back from allowing installs. */
    fun onResumed() {
        if (_state.value is UpdateState.NeedsPermission && installer.canInstall()) update()
    }

    fun onConfirmationShown() {
        _state.update { if (it is UpdateState.ConfirmInstall) UpdateState.Installing(it.release) else it }
    }

    fun cancel() {
        val before = _state.value
        val release = when (val s = before) {
            is UpdateState.Downloading -> s.release
            is UpdateState.NeedsPermission -> s.release
            is UpdateState.ConfirmInstall -> s.release
            is UpdateState.Installing -> s.release
            else -> return
        }
        job?.cancel()
        _state.value = UpdateState.Available(release)
        if (before is UpdateState.ConfirmInstall || before is UpdateState.Installing) installer.abandon()
    }

    /** Stops offering this version on the Today screen, also after it failed. */
    fun dismiss() {
        val release = when (val s = _state.value) {
            is UpdateState.Available -> s.release
            is UpdateState.Failed -> s.release
            else -> null
        } ?: return
        _state.value = UpdateState.Available(release)
        scope.launch { try { settings.dismissUpdate(release.version) } catch (_: IOException) { } }
    }

    private fun isUpdating() = when (_state.value) {
        is UpdateState.Downloading, is UpdateState.NeedsPermission,
        is UpdateState.ConfirmInstall, is UpdateState.Installing -> true
        else -> false
    }

    private fun isNewer(release: Release): Boolean {
        val installed = AppVersion.parse(installedVersion) ?: return false
        return AppVersion.parse(release.version)?.let { it > installed } ?: false
    }

    private fun isDue(last: Instant?): Boolean {
        val elapsed = Duration.between(last ?: return true, now())
        return elapsed.isNegative || elapsed >= CHECK_INTERVAL // negative: the clock was moved back
    }

    private suspend fun check() {
        val release = source.latest()?.takeIf(::isNewer)
        settings.recordUpdateCheck(now(), release)
        if (release == null) clearDownloads()
        _state.value = if (release != null) UpdateState.Available(release) else UpdateState.UpToDate
    }

    private suspend fun downloadAndInstall(release: Release) {
        val apk: File = try {
            downloader.fetch(release) { percent ->
                // Arrives on another thread, so it must not overwrite a state set by cancel().
                _state.update { if (it is UpdateState.Downloading) it.copy(percent = percent) else it }
            }
        } catch (_: BadDownloadException) {
            currentCoroutineContext().ensureActive() // after cancel() the state is no longer this job's to set
            _state.value = UpdateState.Failed(release, DOWNLOAD_DAMAGED)
            return
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            _state.value = UpdateState.Failed(release, DOWNLOAD_FAILED)
            return
        }
        if (!installer.canInstall()) {
            _state.value = UpdateState.NeedsPermission(release)
            return
        }
        _state.value = UpdateState.Installing(release)
        try {
            installer.install(apk)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) { // PackageInstaller also throws SecurityException and IllegalStateException
            currentCoroutineContext().ensureActive() // cancel() abandons the session, which also ends up here
            _state.value = UpdateState.Failed(release, INSTALL_FAILED)
        }
    }

    private fun onInstallEvent(event: InstallEvent) {
        val release = when (val s = _state.value) {
            is UpdateState.Installing -> s.release
            is UpdateState.ConfirmInstall -> s.release
            else -> return
        }
        _state.value = when (event) {
            is InstallEvent.NeedsConfirmation -> UpdateState.ConfirmInstall(release, event.intent)
            is InstallEvent.Failed ->
                if (event.cancelled) UpdateState.Available(release) else UpdateState.Failed(release, INSTALL_FAILED)
        }
    }

    private suspend fun clearDownloads() = withContext(Dispatchers.IO) { downloader.clear() }
}
