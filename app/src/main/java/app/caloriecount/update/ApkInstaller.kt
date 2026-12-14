package app.caloriecount.update

import android.content.Intent
import kotlinx.coroutines.flow.Flow
import java.io.File

sealed interface InstallEvent {
    /** Android wants the user to confirm; [intent] shows its prompt. */
    data class NeedsConfirmation(val intent: Intent) : InstallEvent
    data class Failed(val cancelled: Boolean) : InstallEvent
}

/** Hands an APK to Android. There is no success event, because Android closes the app to replace it. */
interface ApkInstaller {
    /** Whether the user has allowed this app to install apps. */
    fun canInstall(): Boolean

    /** Starts the install; the outcome arrives in [events]. Throws IOException if it can't start. */
    suspend fun install(apk: File)

    fun abandon()

    val events: Flow<InstallEvent>
}
