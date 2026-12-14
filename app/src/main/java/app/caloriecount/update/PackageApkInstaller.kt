package app.caloriecount.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.os.Build
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import java.io.File

private const val NO_SESSION = -1

class PackageApkInstaller(
    private val context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ApkInstaller {
    private val packageInstaller get() = context.packageManager.packageInstaller

    @Volatile private var sessionId = NO_SESSION

    private val _events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 8)
    override val events: SharedFlow<InstallEvent> = _events

    override fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    override suspend fun install(apk: File) = withContext(io) {
        abandonAll() // sessions left by an earlier attempt keep a copy of their APK
        val params = SessionParams(SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = packageInstaller.createSession(params)
        packageInstaller.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            ensureActive()
            sessionId = id
            session.commit(resultIntent(id).intentSender)
        }
    }

    override fun abandon() {
        sessionId = NO_SESSION
        abandonAll()
    }

    /** Called by [InstallResultReceiver]. */
    fun onResult(result: Intent) {
        if (result.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, NO_SESSION) != sessionId || sessionId == NO_SESSION) return
        when (result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = confirmationIntent(result)
                _events.tryEmit(if (confirm != null) InstallEvent.NeedsConfirmation(confirm) else InstallEvent.Failed(false))
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> _events.tryEmit(InstallEvent.Failed(cancelled = true))
            else -> _events.tryEmit(InstallEvent.Failed(cancelled = false))
        }
    }

    private fun confirmationIntent(result: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION") result.getParcelableExtra(Intent.EXTRA_INTENT)
        }

    private fun abandonAll() {
        packageInstaller.mySessions.forEach {
            try {
                packageInstaller.abandonSession(it.sessionId)
            } catch (_: SecurityException) {
                // It finished in the meantime.
            }
        }
    }

    private fun resultIntent(id: Int): PendingIntent {
        // Mutable because Android adds the result to it; the explicit target keeps that safe.
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context, id, Intent(context, InstallResultReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        )
    }
}
