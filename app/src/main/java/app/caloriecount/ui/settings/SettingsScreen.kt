package app.caloriecount.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import app.caloriecount.ui.common.AccentOutlinedButton
import app.caloriecount.settings.Handedness
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caloriecount.backup.backupFileName
import app.caloriecount.ui.weight.parseWeightInput
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun SettingsScreen(
    vm: SettingsViewModel,
    today: LocalDate,
    modifier: Modifier = Modifier,
    onOpenGoalDetails: () -> Unit = {},
    updateSection: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val goal by vm.currentGoal.collectAsStateWithLifecycle()
    val goalError by vm.goalError.collectAsStateWithLifecycle()
    val goalWeightError by vm.goalWeightError.collectAsStateWithLifecycle()
    val body by vm.body.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val apiKeyLabel by vm.apiKeyLabel.collectAsStateWithLifecycle()
    val importState by vm.importState.collectAsStateWithLifecycle()
    val exportMessage by vm.exportMessage.collectAsStateWithLifecycle()

    var goalText by remember(goal) { mutableStateOf(goal.toString()) }
    var goalWeightText by remember(settings.goalWeightLb) {
        mutableStateOf(formatGoalWeight(settings.goalWeightLb))
    }
    var editingKey by remember { mutableStateOf(false) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.onResume() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val out = try { context.contentResolver.openOutputStream(uri, "wt") } catch (e: Exception) { null }
            if (out == null) vm.reportExportFailure() else out.use { vm.exportTo(it) }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
                }
            } catch (e: Exception) { null }
            vm.onImportFileRead(text ?: "")
        }
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            val ok = try {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                true
            } catch (e: SecurityException) { false }
            if (ok) vm.onFolderChosen(uri.toString()) else vm.reportFolderFailure()
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.titleLarge)

        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            GoalField(
                label = "Daily goal (Calories)",
                text = goalText,
                onTextChange = { goalText = it; vm.clearGoalError() },
                error = goalError,
                keyboardType = KeyboardType.Number,
                saved = parseGoalInput(goalText) == goal,
                savedLabel = "✓ Saved",
                saveLabel = "Save goal",
                onSave = { vm.setGoal(goalText) },
            )
            SuggestedGoalSection(body, goal, onUse = vm::useSuggestedGoal, onOpenDetails = {
                // The text it's about is gone on the way back, and the goal may have been changed there.
                vm.clearGoalError()
                onOpenGoalDetails()
            })
            val savedWeightText = formatGoalWeight(settings.goalWeightLb)
            GoalField(
                label = "Goal weight (lb, optional)",
                text = goalWeightText,
                onTextChange = { goalWeightText = it; vm.clearGoalWeightError() },
                error = goalWeightError,
                keyboardType = KeyboardType.Decimal,
                // Compared as displayed (one decimal), since the box is refilled with the rounded value.
                saved = if (goalWeightText.isBlank()) settings.goalWeightLb == null
                else parseWeightInput(goalWeightText)?.let(::formatGoalWeight) == savedWeightText,
                savedLabel = if (settings.goalWeightLb == null) "✓ No goal weight set" else "✓ Saved",
                saveLabel = "Save goal weight",
                onSave = { vm.setGoalWeight(goalWeightText) },
            )
        }

        HorizontalDivider()
        Text("Anthropic API key", style = MaterialTheme.typography.titleMedium)
        val label = apiKeyLabel
        if (label != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, Modifier.weight(1f))
                TextButton(onClick = { editingKey = true }) { Text("Change") }
                TextButton(onClick = vm::clearApiKey) { Text("Remove") }
            }
        } else {
            AccentOutlinedButton("Add API key", onClick = { editingKey = true })
        }

        HorizontalDivider()
        Text("Theme", style = MaterialTheme.typography.titleMedium)
        ThemePicker(settings.theme, onPick = vm::setTheme)

        HorizontalDivider()
        Text("Handedness", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.selectableGroup()) {
            listOf(Handedness.RIGHT to "Right-handed", Handedness.LEFT to "Left-handed").forEach { (h, label) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(selected = settings.handedness == h, onClick = { vm.setHandedness(h) }, role = Role.RadioButton),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = settings.handedness == h, onClick = null)
                    Text(label, Modifier.padding(start = 12.dp))
                }
            }
        }

        HorizontalDivider()
        TagsSection(tags, onSave = { id, e, n -> vm.saveTag(id, e, n, tags.firstOrNull { it.id == id }?.groupId) }, onDelete = vm::deleteTag, onMove = vm::moveTag)

        HorizontalDivider()
        Text("Backup", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentOutlinedButton("Export now", onClick = { exportLauncher.launch(backupFileName(today, auto = false)) })
            AccentOutlinedButton("Import", onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Automatic backup", Modifier.weight(1f))
            Switch(settings.autoBackupEnabled, vm::setAutoBackup)
        }
        AccentOutlinedButton("Backup folder", onClick = { folderLauncher.launch(null) })
        Text(
            lastBackupText(settings, ZoneId.systemDefault()),
            color = if (settings.lastBackupError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        settings.lastBackupError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        exportMessage?.let { Text(it) }

        HorizontalDivider()
        updateSection()
    }

    if (editingKey) {
        var key by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editingKey = false },
            title = { Text("API key") },
            text = { OutlinedTextField(key, { key = it }, label = { Text("Anthropic API key") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { vm.saveApiKey(key); editingKey = false }, enabled = key.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingKey = false }) { Text("Cancel") } },
        )
    }

    when (val s = importState) {
        ImportState.Idle, ImportState.Importing -> Unit
        is ImportState.Confirm -> AlertDialog(
            onDismissRequest = vm::cancelImport,
            title = { Text("Import backup?") },
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = vm::confirmImport) { Text("Replace") } },
            dismissButton = { TextButton(onClick = vm::cancelImport) { Text("Cancel") } },
        )
        is ImportState.Message -> AlertDialog(
            onDismissRequest = vm::dismissImportMessage,
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = vm::dismissImportMessage) { Text("OK") } },
        )
    }
}

private fun formatGoalWeight(lb: Double?): String = lb?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: ""

/** A text box with its save button, which shows [savedLabel] while the box matches the stored value. */
@Composable
private fun GoalField(
    label: String,
    text: String,
    onTextChange: (String) -> Unit,
    error: String?,
    keyboardType: KeyboardType,
    saved: Boolean,
    savedLabel: String,
    saveLabel: String,
    onSave: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            text, onTextChange, label = { Text(label) }, singleLine = true,
            // Null without an error: an empty supporting text still takes up a line above the button.
            isError = error != null, supportingText = error?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = onSave,
            enabled = !saved,
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
        ) {
            Text(if (saved) savedLabel else saveLabel, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}
