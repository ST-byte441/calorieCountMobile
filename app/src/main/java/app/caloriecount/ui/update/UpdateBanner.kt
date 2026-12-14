package app.caloriecount.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.caloriecount.update.UpdateState

/** "Later" only silences the offer itself, never an update the user has started. */
fun shouldShowUpdateBanner(state: UpdateState, dismissedVersion: String?): Boolean = when (state) {
    UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate -> false
    is UpdateState.Available -> state.release.version != dismissedVersion
    is UpdateState.Failed -> state.release != null
    is UpdateState.Downloading, is UpdateState.NeedsPermission,
    is UpdateState.ConfirmInstall, is UpdateState.Installing -> true
}

@Composable
fun UpdateBanner(
    state: UpdateState,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onCancel: () -> Unit,
    onAllow: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            UpdateProgress(state, Arrangement.End, onUpdate, onLater, onCancel, onAllow)
        }
    }
}

/** Text and buttons for an update on offer or under way; [onLater] null leaves that button out. */
@Composable
internal fun UpdateProgress(
    state: UpdateState,
    buttonAlignment: Arrangement.Horizontal,
    onUpdate: () -> Unit,
    onLater: (() -> Unit)?,
    onCancel: () -> Unit,
    onAllow: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (state) {
            UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate -> Unit
            is UpdateState.Available -> {
                Text("Version ${state.release.version} is available", style = MaterialTheme.typography.titleMedium)
                state.notice?.let { Text(it) }
                if (state.release.notes.isNotBlank()) {
                    Text(
                        state.release.notes, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 6, overflow = TextOverflow.Ellipsis,
                    )
                }
                Buttons(buttonAlignment) {
                    if (onLater != null) TextButton(onClick = onLater) { Text("Later") }
                    Button(onClick = onUpdate) { Text("Update") }
                }
            }
            is UpdateState.Downloading -> {
                Text("Downloading version ${state.release.version}… ${state.percent}%")
                LinearProgressIndicator(progress = { state.percent / 100f }, modifier = Modifier.fillMaxWidth())
                Buttons(buttonAlignment) { TextButton(onClick = onCancel) { Text("Cancel") } }
            }
            is UpdateState.NeedsPermission -> {
                Text("Allow Calorie Tracker to install updates, then come back here.")
                Buttons(buttonAlignment) {
                    TextButton(onClick = onCancel) { Text("Cancel") }
                    Button(onClick = onAllow) { Text("Open settings") }
                }
            }
            is UpdateState.ConfirmInstall -> Installing(state.release.version, buttonAlignment, onCancel)
            is UpdateState.Installing -> Installing(state.release.version, buttonAlignment, onCancel)
            is UpdateState.Failed -> {
                Text(state.message)
                if (state.release != null) {
                    Buttons(buttonAlignment) {
                        if (onLater != null) TextButton(onClick = onLater) { Text("Later") }
                        Button(onClick = onUpdate) { Text("Try again") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Installing(version: String, buttonAlignment: Arrangement.Horizontal, onCancel: () -> Unit) {
    Text("Installing version $version. The app will close when it's done.")
    Buttons(buttonAlignment) { TextButton(onClick = onCancel) { Text("Cancel") } }
}

@Composable
private fun Buttons(alignment: Arrangement.Horizontal, content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = alignment, modifier = Modifier.fillMaxWidth()) { content() }
}
