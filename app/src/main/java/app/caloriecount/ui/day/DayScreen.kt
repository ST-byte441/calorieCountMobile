package app.caloriecount.ui.day

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caloriecount.R
import app.caloriecount.data.ReplacedFolder
import app.caloriecount.data.SuggestionAdd
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.FoodFolder
import app.caloriecount.data.db.serving
import app.caloriecount.domain.DayItem
import app.caloriecount.domain.DayState
import app.caloriecount.domain.DragItem
import app.caloriecount.domain.DropAction
import app.caloriecount.domain.ItemRef
import app.caloriecount.domain.parseServing
import app.caloriecount.settings.Handedness
import app.caloriecount.ui.common.ArrowButton
import app.caloriecount.ui.common.ServingFields
import app.caloriecount.ui.common.TagPicker
import app.caloriecount.ui.common.servingTexts
import app.caloriecount.ui.format.formatCalories
import app.caloriecount.domain.SortBy
import app.caloriecount.ui.format.formatDayHeader
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(
    viewModel: DayViewModel,
    addFoodSheet: @Composable (date: java.time.LocalDate, folderId: Long?, onDismiss: () -> Unit, onSuggestionAdded: (SuggestionAdd) -> Unit) -> Unit,
    reestimateSheet: @Composable (folderId: Long, onDismiss: () -> Unit, onSaved: (ReplacedFolder) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    backupBanner: @Composable () -> Unit = {},
    /** Shows a back arrow that calls this, for a day opened from another screen. */
    onBack: (() -> Unit)? = null,
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val calendar by viewModel.calendar.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<FoodEntry?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    /** The folder the add sheet adds to; null adds outside folders. */
    var addingTo by remember { mutableStateOf<Long?>(null) }
    /** The food to pick a folder for, and the foods waiting for a new folder's name. */
    var moving by remember { mutableStateOf<FoodEntry?>(null) }
    var naming by remember { mutableStateOf<List<FoodEntry>?>(null) }
    var renaming by remember { mutableStateOf<FoodFolder?>(null) }
    /** The folder the re-estimate sheet is open for. */
    var reestimating by remember { mutableStateOf<Long?>(null) }
    val openFolders by viewModel.openFolders.collectAsStateWithLifecycle()
    val handleOnLeft = viewModel.handedness.collectAsStateWithLifecycle().value == Handedness.RIGHT

    val listState = rememberLazyListState()
    val drag = remember(listState) { FoodDragState(listState) }
    drag.items = s.items
    drag.open = openFolders
    DragAutoScroll(drag)
    // The message would cover the remove area.
    LaunchedEffect(drag.removing) { if (drag.removing) snackbar.currentSnackbarData?.dismiss() }
    val onDrop by rememberUpdatedState { action: DropAction ->
        when (action) {
            DropAction.None -> Unit
            is DropAction.Insert -> viewModel.move(action.ref, action.dest)
            is DropAction.NewFolder -> naming = listOf(action.target, action.dragged)
            is DropAction.MoveInto -> viewModel.moveToFolder(action.dragged, action.folderId)
            is DropAction.TakeOut -> viewModel.moveToFolder(action.dragged, null)
        }
    }

    fun offerUndo(message: String, undo: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showUndo(message) == SnackbarResult.ActionPerformed) undo()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.folderMessages.collect { m -> offerUndo(m.text) { viewModel.undoFolderChange(m.change) } }
    }

    LaunchedEffect(viewModel) {
        viewModel.orderMessages.collect { m -> offerUndo(m.text) { viewModel.undoSort(m.before, m.date) } }
    }

    val foodRow: @Composable (FoodEntry, Modifier) -> Unit = { e, rowModifier ->
        FoodRow(
            e, tagEmoji = s.tags.firstOrNull { it.id == e.tagId }?.emoji, onEdit = { editing = e }, onChangeAmount = { viewModel.changeAmount(e, it) },
            onDelete = { viewModel.delete(e); offerUndo("Deleted") { viewModel.undoDelete() } },
            onMove = { moving = e }, onMoveBy = { viewModel.moveBy(ItemRef.Food(e.id), it) },
            handleModifier = Modifier.dragHandle(drag, DragItem.Food(e)), handleOnLeft = handleOnLeft,
            modifier = rowModifier.insertLine(drag, foodKey(e.id)).dropHighlight(drag, foodKey = e.id, folderId = e.folderId)
                .alpha(if ((drag.dragged as? DragItem.Food)?.entry?.id == e.id) 0.4f else 1f),
        )
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back") }
                    }
                },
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
        Box(
            Modifier.padding(padding).padding(16.dp).onGloballyPositioned(drag::onContainer)
                .pointerInput(drag) { with(drag) { trackPointer { onDrop(it) } } },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Banners and totals scroll with the list, so they can never push "Add food" off a small screen.
                LazyColumn(Modifier.weight(1f).onGloballyPositioned(drag::onList), state = drag.listState) {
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
                            if (s.state == DayState.LOGGED) {
                                var sortOpen by remember { mutableStateOf(false) }
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                    TextButton(onClick = { sortOpen = true }) { Text("Sort") }
                                    DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                                        listOf(
                                            "Time added" to SortBy.TIME_ADDED, "Category" to SortBy.CATEGORY,
                                            "Calories" to SortBy.CALORIES, "Name" to SortBy.NAME,
                                        ).forEach { (label, by) ->
                                            DropdownMenuItem(text = { Text(label) }, onClick = { sortOpen = false; viewModel.sort(by) })
                                        }
                                    }
                                }
                            }
                        }
                    }
                    s.items.forEach { item ->
                        when (item) {
                            is DayItem.Food -> item(key = foodKey(item.entry.id)) { foodRow(item.entry, Modifier) }
                            is DayItem.Folder -> {
                                val folder = item.folder
                                val open = folder.id in openFolders
                                item(key = folderKey(folder.id)) {
                                    FolderRow(
                                        item, open, onToggle = { viewModel.toggleFolder(folder.id) },
                                        onRename = { renaming = folder }, onUngroup = { viewModel.ungroup(folder.id) },
                                        onReestimate = { reestimating = folder.id }, canReestimate = s.hasApiKey,
                                        onMoveBy = { viewModel.moveBy(ItemRef.Folder(folder.id), it) },
                                        handleModifier = Modifier.dragHandle(drag, DragItem.Folder(folder.id)), handleOnLeft = handleOnLeft,
                                        modifier = Modifier.insertLine(drag, folderKey(folder.id))
                                            .dropHighlight(drag, foodKey = null, folderId = folder.id)
                                            .alpha(if (drag.dragged == DragItem.Folder(folder.id)) 0.4f else 1f),
                                    )
                                }
                                if (open) {
                                    items(item.entries, key = { foodKey(it.id) }) { foodRow(it, Modifier.padding(start = 16.dp)) }
                                    item(key = addKey(folder.id)) {
                                        Box(Modifier.fillMaxWidth().insertLine(drag, addKey(folder.id))) {
                                            TextButton(
                                                onClick = { addingTo = folder.id; showAdd = true },
                                                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
                                                    .semantics { contentDescription = "Add food to ${folder.name}" },
                                            ) { Text("+ Add food") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val removing = drag.removing
                Button(
                    onClick = { if (!removing) { addingTo = null; if (viewModel.requestAddFood()) showAdd = true } },
                    colors = if (removing) {
                        val over = drag.action is DropAction.TakeOut
                        ButtonDefaults.buttonColors(
                            containerColor = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (over) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onErrorContainer,
                        )
                    } else ButtonDefaults.buttonColors(),
                    modifier = Modifier.fillMaxWidth().onGloballyPositioned(drag::onRemoveArea),
                ) { Text(if (removing) "Remove from folder" else "+ Add food") }
            }
            DraggedFood(drag)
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
        addFoodSheet(s.date, addingTo, { showAdd = false }) { added ->
            offerUndo("Added") { viewModel.undoAdded(added) }
        }
    }

    reestimating?.let { id ->
        reestimateSheet(id, { reestimating = null }) { replaced ->
            offerUndo("Folder re-estimated") { viewModel.undoReplace(replaced) }
        }
    }

    moving?.let { e ->
        MoveToFolderDialog(
            s.items.filterIsInstance<DayItem.Folder>().map { it.folder }, e.folderId,
            onPick = { viewModel.moveToFolder(e, it); moving = null },
            onNew = { naming = listOf(e); moving = null }, onCancel = { moving = null },
        )
    }

    naming?.let { foods ->
        FolderNameDialog(
            "New folder", "", "Create",
            onConfirm = { viewModel.createFolder(it, foods); naming = null }, onCancel = { naming = null },
        )
    }

    renaming?.let { f ->
        FolderNameDialog(
            "Rename folder", f.name, "Save",
            onConfirm = { viewModel.renameFolder(f.id, it); renaming = null }, onCancel = { renaming = null },
        )
    }

    editing?.let { e ->
        var name by remember(e.id) { mutableStateOf(e.name) }
        val texts = remember(e.id) { servingTexts(e.serving) }
        var cal by remember(e.id) { mutableStateOf(texts.first) }
        var per by remember(e.id) { mutableStateOf(texts.second) }
        var amount by remember(e.id) { mutableStateOf(texts.third) }
        var tagId by remember(e.id) { mutableStateOf(e.tagId) }
        val valid = name.isNotBlank() && parseServing(cal, per, amount) != null
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit entry") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ServingFields(cal, per, amount, { cal = it }, { per = it }, { amount = it })
                    TagPicker(s.tags, tagId, { tagId = it }, Modifier.fillMaxWidth())
                    // Saves first, so nothing typed here is lost.
                    TextButton(
                        onClick = { if (viewModel.updateEntry(e, name, cal, per, amount, tagId)) { editing = null; moving = e } }, enabled = valid,
                    ) { Text("Move to folder") }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { if (viewModel.updateEntry(e, name, cal, per, amount, tagId)) editing = null },
                    enabled = valid,
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}

/** Goes away after 10 seconds. By default a message with an action stays, and this one covers "+ Add food". */
private suspend fun SnackbarHostState.showUndo(message: String): SnackbarResult =
    showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)

/** Outlines what the dragged food would join: the food it was dropped on, or a folder and the foods in it. */
@Composable
private fun Modifier.dropHighlight(drag: FoodDragState, foodKey: Long?, folderId: Long?): Modifier {
    val on = when (val action = drag.action) {
        is DropAction.NewFolder -> action.target.id == foodKey
        is DropAction.MoveInto -> action.folderId == folderId
        else -> false
    }
    return if (on) border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium) else this
}

/** Row keys of the day's list. */
internal fun foodKey(id: Long) = "food-$id"
internal fun folderKey(id: Long) = "folder-$id"
internal fun addKey(folderId: Long) = "add-$folderId"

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
