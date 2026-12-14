package app.caloriecount.update

import android.content.Intent

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    /** [notice] says why a later check failed, without hiding the update already found. */
    data class Available(val release: Release, val notice: String? = null) : UpdateState
    data class Downloading(val release: Release, val percent: Int) : UpdateState
    data class NeedsPermission(val release: Release) : UpdateState
    data class ConfirmInstall(val release: Release, val intent: Intent) : UpdateState
    data class Installing(val release: Release) : UpdateState

    /** [release] is null when the check itself failed. */
    data class Failed(val release: Release?, val message: String) : UpdateState
}
