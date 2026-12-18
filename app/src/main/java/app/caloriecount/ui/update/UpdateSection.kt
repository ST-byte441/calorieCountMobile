package app.caloriecount.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.caloriecount.ui.common.AccentOutlinedButton
import app.caloriecount.update.UpdateState

/** The "App updates" part of Settings. */
@Composable
fun UpdateSection(
    state: UpdateState,
    installedVersion: String,
    autoCheck: Boolean,
    onAutoCheckChange: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onUpdate: () -> Unit,
    onCancel: () -> Unit,
    onAllow: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("App updates", style = MaterialTheme.typography.titleMedium)
        Text("Version $installedVersion")
        when (state) {
            UpdateState.Idle -> Unit
            UpdateState.Checking -> Text("Checking…")
            UpdateState.UpToDate -> Text("Up to date")
            else -> UpdateProgress(state, Arrangement.Start, onUpdate, onLater = null, onCancel, onAllow)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Check automatically", Modifier.weight(1f))
            Switch(autoCheck, onAutoCheckChange)
        }
        val canCheck = when (state) {
            UpdateState.Idle, UpdateState.UpToDate, is UpdateState.Available, is UpdateState.Failed -> true
            else -> false
        }
        AccentOutlinedButton("Check now", onClick = onCheckNow, enabled = canCheck)
    }
}
