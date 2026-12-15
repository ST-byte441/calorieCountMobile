package app.caloriecount.ui.weight

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import app.caloriecount.data.db.WeightLog
import app.caloriecount.ui.format.formatDayHeader
import app.caloriecount.ui.format.formatShortDate
import app.caloriecount.ui.format.formatWeight
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeightScreen(vm: WeightViewModel, today: LocalDate) {
    val ui by vm.state.collectAsState()
    val entries = ui.logs
    var input by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today) }
    var editing by remember { mutableStateOf<WeightLog?>(null) }
    var error by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
        LaunchedEffect(date) { vm.selectDate(date) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Log weight", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = input,
            onValueChange = { input = it; error = false },
            label = { Text("Weight (lb)") },
            isError = error,
            supportingText = if (error) {
                { Text("Enter a weight between 50 and 1,000 lb.") }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { showPicker = true }) { Text(formatShortDate(date)) }
            Button(onClick = {
                val e = editing
                val ok = if (e != null) vm.editWeight(e, input) else if (date == today) vm.addNow(input) else vm.addUntimed(input, date)
                if (ok) { input = ""; editing = null; error = false } else error = true
            }) { Text("Save") }
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(entries, key = { it.id }) { entry ->
                WeightRow(
                    entry,
                    onEdit = { input = "%.1f".format(java.util.Locale.US, entry.weightLb); editing = entry; error = false },
                    onDelete = {
                        vm.delete(entry)
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            val r = snackbar.showSnackbar("Deleted", actionLabel = "Undo", withDismissAction = false)
                            if (r == SnackbarResult.ActionPerformed) vm.undoDelete()
                        }
                    },
                )
            }
        }
    }
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (showPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeightRow(entry: WeightLog, onEdit: () -> Unit, onDelete: () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it != SwipeToDismissBoxValue.Settled) { onDelete(); true } else false
    })
    SwipeToDismissBox(state, backgroundContent = {}) {
        Text(
            "${formatDayHeader(entry.date)} · ${formatWeight(entry.weightLb)}",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onEdit)
                .padding(vertical = 14.dp),
        )
    }
}
