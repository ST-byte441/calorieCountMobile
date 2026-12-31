package app.caloriecount.ui.day

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caloriecount.data.ReplacedFolder
import app.caloriecount.ui.common.ReviewList
import app.caloriecount.ui.common.SheetHandle
import app.caloriecount.ui.format.formatCalories

/** Asks the AI to correct a folder's foods, then reviews the result before it replaces them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReestimateSheet(viewModel: ReestimateViewModel, onDismiss: () -> Unit, onSaved: (ReplacedFolder) -> Unit) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    // However the sheet goes away, stop any estimate and start clean next time.
    DisposableEffect(viewModel) { onDispose { viewModel.reset() } }
    LaunchedEffect(s.mode) {
        (s.mode as? ReestimateMode.Saved)?.let { onSaved(it.replaced); onDismiss() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // A tap outside is usually an accident, and would lose what was typed.
        properties = ModalBottomSheetProperties(shouldDismissOnClickOutside = false),
        dragHandle = { SheetHandle() },
    ) {
        Column(
            Modifier.imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Re-estimate ${s.folderName}", style = MaterialTheme.typography.titleLarge)
            when (val m = s.mode) {
                ReestimateMode.Input -> {
                    s.current.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(e.name, Modifier.weight(1f))
                            Text("${formatCalories(e.calories)} Cal")
                        }
                    }
                    OutlinedTextField(
                        s.correction, viewModel::onCorrectionChange, label = { Text("What should change?") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(onClick = viewModel::estimate, enabled = s.canSend, modifier = Modifier.fillMaxWidth()) { Text("Send") }
                }
                ReestimateMode.Estimating -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("Estimating...")
                }
                is ReestimateMode.Review -> {
                    ReviewList(m.items, s.tags, s.tagGroups, viewModel::editItem, viewModel::removeItem)
                    s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(onClick = viewModel::save, enabled = s.canSave, modifier = Modifier.fillMaxWidth()) { Text("Save") }
                }
                is ReestimateMode.Saved -> Unit
            }
        }
    }
}
