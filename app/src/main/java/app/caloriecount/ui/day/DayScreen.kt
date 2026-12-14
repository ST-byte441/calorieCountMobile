package app.caloriecount.ui.day

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caloriecount.R
import app.caloriecount.data.SuggestionAdd
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.serving
import app.caloriecount.domain.DayState
import app.caloriecount.domain.formatAmount
import app.caloriecount.domain.parseServing
import app.caloriecount.ui.common.ArrowButton
import app.caloriecount.ui.common.ServingFields
import app.caloriecount.ui.common.servingTexts
import app.caloriecount.ui.format.formatCalories
import app.caloriecount.ui.format.formatDayHeader
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(
    viewModel: DayViewModel,
    addFoodSheet: @Composable (date: java.time.LocalDate, folderId: Long?, onDismiss: () -> Unit, onSuggestionAdded: (SuggestionAdd) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    backupBanner: @Composable () -> Unit = {},
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val calendar by viewModel.calendar.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<FoodEntry?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    // A fixed width keeps the arrows near the date without moving as its length changes.
                    Row(Modifier.widthIn(max = 300.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        ArrowButton(R.drawable.ic_chevron_left, "Previous day", viewModel::previousDay)
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            TextButton(onClick = viewModel::openCalendar, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Text(
                                    formatDayHeader(s.date, s.today),
                                    style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                                )
                                Icon(painterResource(R.drawable.ic_arrow_drop_down), contentDescription = "Open calendar")
                            }
                        }
                        ArrowButton(R.drawable.ic_chevron_right, "Next day", viewModel::nextDay, enabled = s.canGoNext)
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Banners and totals scroll with the list, so they can never push "Add food" off a small screen.
            LazyColumn(Modifier.weight(1f)) {
                item {
                    Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        backupBanner()
                        val color = if (s.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        Text(
                            if (s.state == DayState.FAST) "Fast day · 0 Cal" else "${formatCalories(s.total)} Cal",
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (s.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                        Text("Goal: ${formatCalories(s.goal)}", style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(
                            progress = { if (s.goal <= 0) 0f else (s.total.toFloat() / s.goal).coerceIn(0f, 1f) },
                            color = color,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (s.state != DayState.FAST) Text(s.remaining, color = color)

                        when (s.state) {
                            DayState.FAST -> OutlinedButton(onClick = viewModel::unmarkFast) { Text("Undo fast") }
                            DayState.LOGGED -> Unit
                            else -> {
                                Text(if (s.isToday) "Nothing logged yet" else "Nothing logged for this day")
                                if (s.state != DayState.FUTURE) {
                                    OutlinedButton(onClick = viewModel::markFast) { Text("Mark as fast day") }
                                }
                            }
                        }
                    }
                }
                items(s.entries, key = { it.id }) { e ->
                    ListItem(
                        modifier = Modifier.clickable { editing = e },
                        headlineContent = {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(e.name, Modifier.weight(1f))
                                Text("${formatCalories(e.calories)} Cal", style = MaterialTheme.typography.bodyMedium)
                            }
                        },
                        // A second line of its own, so the buttons fit next to long names on narrow screens.
                        supportingContent = {
                            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                AmountStepper(e, onChange = { viewModel.changeAmount(e, it) })
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = {
                                    viewModel.delete(e)
                                    scope.launch {
                                        snackbar.currentSnackbarData?.dismiss()
                                        val r = snackbar.showUndo("Deleted")
                                        if (r == SnackbarResult.ActionPerformed) viewModel.undoDelete()
                                    }
                                }) { Text("Delete") }
                            }
                        },
                    )
                }
            }

            Button(
                onClick = { if (viewModel.requestAddFood()) showAdd = true },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("+ Add food") }
        }
    }

    if (s.confirmAddOnFastDay) {
        AlertDialog(
            onDismissRequest = viewModel::dismissFastDayConfirm,
            text = { Text("This day is marked as a fast. Adding food will remove the fast mark. Continue?") },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmAddOnFastDay(); showAdd = true }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissFastDayConfirm) { Text("Cancel") } },
        )
    }

    calendar?.let { c ->
        CalendarDialog(
            c, onPick = viewModel::pickDate, onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth, onClose = viewModel::closeCalendar,
        )
    }

    if (showAdd) {
        addFoodSheet(s.date, null, { showAdd = false }) { added ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val r = snackbar.showUndo("Added")
                if (r == SnackbarResult.ActionPerformed) viewModel.undoAdded(added)
            }
        }
    }

    editing?.let { e ->
        var name by remember(e.id) { mutableStateOf(e.name) }
        val texts = remember(e.id) { servingTexts(e.serving) }
        var cal by remember(e.id) { mutableStateOf(texts.first) }
        var per by remember(e.id) { mutableStateOf(texts.second) }
        var amount by remember(e.id) { mutableStateOf(texts.third) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit entry") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ServingFields(cal, per, amount, { cal = it }, { per = it }, { amount = it })
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { if (viewModel.updateEntry(e, name, cal, per, amount)) editing = null },
                    enabled = name.isNotBlank() && parseServing(cal, per, amount) != null,
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}

/** Goes away after 10 seconds. By default a message with an action stays, and this one covers "+ Add food". */
private suspend fun SnackbarHostState.showUndo(message: String): SnackbarResult =
    showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)

@Composable
private fun AmountStepper(entry: FoodEntry, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ArrowButton(
            R.drawable.ic_remove, "One less ${entry.name}", { onChange(-1) }, enabled = entry.serving.step(-1) != null,
        )
        Text(
            formatAmount(entry.amount), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, modifier = Modifier.widthIn(min = 40.dp).padding(horizontal = 4.dp),
        )
        ArrowButton(
            R.drawable.ic_add, "One more ${entry.name}", { onChange(1) }, enabled = entry.serving.step(1) != null,
        )
    }
}

@Composable
fun BackupFailureBanner(onFix: () -> Unit, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("Automatic backup failed: choose the folder again.", color = MaterialTheme.colorScheme.onErrorContainer)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onDismiss) { Text("Dismiss") }
                TextButton(onClick = onFix) { Text("Fix") }
            }
        }
    }
}
