package app.caloriecount.ui.addfood

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caloriecount.data.SuggestionAdd
import app.caloriecount.domain.Suggestion
import app.caloriecount.domain.formatAmount
import app.caloriecount.ui.format.formatCalories

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFoodSheet(
    viewModel: AddFoodViewModel,
    onDismiss: () -> Unit,
    onSuggestionAdded: (SuggestionAdd) -> Unit,
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val added by viewModel.lastAdded.collectAsStateWithLifecycle()
    val close = { viewModel.reset(); onDismiss() }
    LaunchedEffect(s.mode) {
        if (s.mode == AddFoodMode.Saved) {
            added?.let(onSuggestionAdded)
            close()
        }
    }
    ModalBottomSheet(onDismissRequest = close) {
        Column(
            Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val m = s.mode) {
                is AddFoodMode.Review -> ReviewContent(m, s.canSave, viewModel)
                AddFoodMode.Estimating -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("Estimating...")
                }
                else -> InputContent(s, viewModel)
            }
        }
    }
}

@Composable
private fun InputContent(s: AddFoodUiState, vm: AddFoodViewModel) {
    val showManual = s.showManual || s.error != null
    OutlinedTextField(
        s.text, vm::onTextChange, label = { Text("What did you eat?") },
        modifier = Modifier.fillMaxWidth(),
    )
    if (showManual) {
        OutlinedTextField(
            s.manualCalories, vm::onManualCaloriesChange, label = { Text("Calories") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    // Wraps whole buttons to a new line instead of squeezing their labels.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = vm::estimate, enabled = s.text.isNotBlank()) { Text("Estimate with AI") }
        OutlinedButton(onClick = vm::showManualField) { Text("Enter calories") }
    }
    if (showManual) {
        Button(onClick = vm::save, enabled = s.canSave, modifier = Modifier.fillMaxWidth()) { Text("Save") }
    }
    val list = if (s.text.isBlank()) s.quickAdd else s.suggestions
    list.forEach { sug ->
        SuggestionRow(sug, onAdd = { vm.addSuggestion(sug) }, onEdit = {
            vm.onTextChange(sug.name)
            vm.onManualCaloriesChange((sug.serving.total ?: 0).toString())
            vm.showManualField()
        }, onHide = { vm.hideSuggestion(sug) })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestionRow(s: Suggestion, onAdd: () -> Unit, onEdit: () -> Unit, onHide: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        ListItem(
            modifier = Modifier.combinedClickable(onClick = onAdd, onLongClick = { menu = true }),
            headlineContent = { Text(if (s.serving.amount == 1.0) s.name else "${s.name} × ${formatAmount(s.serving.amount)}") },
            trailingContent = { Text("${formatCalories(s.serving.total ?: 0)} Cal") },
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Edit before adding") }, onClick = { menu = false; onEdit() })
            DropdownMenuItem(text = { Text("Hide from suggestions") }, onClick = { menu = false; onHide() })
        }
    }
}

@Composable
private fun ReviewContent(m: AddFoodMode.Review, canSave: Boolean, vm: AddFoodViewModel) {
    m.items.forEachIndexed { i, item ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                item.name, { vm.editItem(i, item.copy(name = it)) }, label = { Text("Name") },
                singleLine = true, modifier = Modifier.weight(1f), isError = item.name.isBlank(),
            )
            OutlinedTextField(
                item.caloriesText, { vm.editItem(i, item.copy(caloriesText = it)) }, label = { Text("Calories") },
                singleLine = true, modifier = Modifier.width(110.dp), isError = !item.isValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            TextButton(onClick = { vm.removeItem(i) }) { Text("Remove") }
        }
    }
    Button(onClick = vm::save, enabled = canSave, modifier = Modifier.fillMaxWidth()) { Text("Save") }
}
