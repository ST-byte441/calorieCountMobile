package app.caloriecount.ui.weight

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import app.caloriecount.R
import app.caloriecount.data.db.WeightLog
import app.caloriecount.ui.common.ArrowButton
import app.caloriecount.domain.timeOfDay
import app.caloriecount.ui.theme.Fill
import app.caloriecount.ui.theme.LocalAppStyle
import app.caloriecount.ui.theme.captionColor
import app.caloriecount.ui.theme.panel
import app.caloriecount.ui.format.formatClock
import app.caloriecount.ui.format.formatDayHeader
import app.caloriecount.ui.format.formatWeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeightScreen(
    vm: WeightViewModel,
    /** Told the color at the bottom of the sky, for what comes below this screen. */
    onSkyBottom: (Color) -> Unit = {},
) {
    val ui by vm.state.collectAsState()
    // The time of day for the sky above the scale, moved on at the start of each minute.
    val now by produceState(vm.now()) {
        while (true) {
            delay((60_000L - value.second * 1_000L - value.nano / 1_000_000L).coerceAtLeast(1L))
            value = vm.now()
        }
    }
    // One source for "today": the header, the scale tap and the date picker all go by the view model's day.
    val today = ui.today
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    var sheet by remember { mutableStateOf<SheetMode?>(null) }
    // Counts each opening, so a new sheet never keeps an earlier one's state, even for an equal mode.
    var sheetOpenings by remember { mutableIntStateOf(0) }
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    var showPicker by remember { mutableStateOf(false) }

    // Save feedback: the scale flashes, the saved row glows and a pill confirms the weight.
    var savedCount by remember { mutableIntStateOf(0) }
    var flash by remember { mutableStateOf(false) }
    var highlightId by remember { mutableStateOf<Long?>(null) }
    var pillShown by remember { mutableStateOf(false) }
    var pillWeight by remember { mutableDoubleStateOf(0.0) }

    fun openSheet(mode: SheetMode) {
        sheetOpenings++
        sheet = mode
    }

    fun closeSheet() {
        val closing = sheet ?: return
        scope.launch { sheetState.hide() }.invokeOnCompletion { if (sheet === closing) sheet = null }
    }

    // The tab keeps its view model in the background, so coming back on a new day moves "today" on.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.onResume() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun delete(log: WeightLog) {
        vm.delete(log)
        scope.launch {
            // Only the last delete can be undone, so an older message mustn't offer Undo any more.
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Deleted", actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) vm.undoDelete()
        }
    }

    LaunchedEffect(vm) {
        vm.saved.collect { s ->
            closeSheet()
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            flash = true
            highlightId = s.logId
            pillWeight = s.weightLb
            pillShown = true
            savedCount++
        }
    }
    LaunchedEffect(vm) {
        // The weigh-in was deleted while its sheet was open: nothing to save, so just close.
        vm.editFailed.collect { closeSheet() }
    }
    LaunchedEffect(savedCount) {
        if (savedCount == 0) return@LaunchedEffect
        delay(600)
        flash = false
        delay(900)
        highlightId = null
        delay(500)
        pillShown = false
    }

    // Where the scale is laid out, so the sky's arc and hills follow it as the list scrolls.
    var scaleLayout by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }

    val sky = LocalAppStyle.current.weight.skies.getValue(timeOfDay(now.hour * 60 + now.minute))
    LaunchedEffect(sky.bottom) { onSkyBottom(sky.bottom) }

    Box(Modifier.fillMaxSize()) {
        SkyBackdrop(now, scale = { scaleLayout }, modifier = Modifier.matchParentSize())
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            DateRow(
                label = if (ui.isToday) "Today, ${formatDayHeader(ui.date, today)}" else formatDayHeader(ui.date, today),
                canGoForward = ui.canGoForward,
                onPrevious = vm::previousDay,
                onNext = vm::nextDay,
                onOpenCalendar = { showPicker = true },
            )
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                item {
                    Scale(
                        ui.shown, flash,
                        // The same "today" as the header: a day shown as today logs with the clock's date and time.
                        onClick = { openSheet(SheetMode.New(ui.date, isToday = ui.isToday)) },
                        modifier = Modifier
                            .padding(top = 8.dp, bottom = 12.dp)
                            .onGloballyPositioned { scaleLayout = it },
                        caption = captionColor(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onSurface, sky),
                    )
                }
                items(ui.logs, key = { it.id }) { log ->
                    WeighInRow(
                        log,
                        highlighted = log.id == highlightId,
                        onEdit = { openSheet(SheetMode.Edit(log)) },
                        onDelete = { delete(log) },
                    )
                }
            }
        }

        // Always composed, so screen readers announce the change; they hear "Saved 182.4 lb", without the tick.
        val announcement = if (pillShown) "Saved ${formatWeight(pillWeight)}" else ""
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp)
                .clearAndSetSemantics {
                    liveRegion = LiveRegionMode.Polite
                    if (announcement.isNotEmpty()) contentDescription = announcement
                },
        ) {
            AnimatedVisibility(
                visible = pillShown,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut(),
            ) {
                Text(
                    "✓ Saved ${formatWeight(pillWeight)}",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(SavedGreen, RoundedCornerShape(50))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    sheet?.let { mode ->
        key(sheetOpenings) {
            WeighInSheet(
                mode = mode,
                sheetState = sheetState,
                now = vm::now,
                onSave = { input ->
                    when (mode) {
                        is SheetMode.Edit -> vm.editWeight(mode.log, input)
                        is SheetMode.New -> if (mode.isToday) vm.addNow(input) else vm.addUntimed(input, mode.date)
                    }
                },
                onDelete = {
                    if (mode is SheetMode.Edit) delete(mode.log)
                    closeSheet()
                },
                onDismiss = { sheet = null },
            )
        }
    }

    if (showPicker) {
        val todayMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = ui.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { vm.selectDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun DateRow(
    label: String,
    canGoForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenCalendar: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ArrowButton(R.drawable.ic_chevron_left, "Previous day", onPrevious)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            TextButton(onClick = onOpenCalendar, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                Icon(painterResource(R.drawable.ic_arrow_drop_down), contentDescription = "Open calendar")
            }
        }
        ArrowButton(R.drawable.ic_chevron_right, "Next day", onNext, enabled = canGoForward)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeighInRow(log: WeightLog, highlighted: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    // Not saveable: Undo brings the row back under the same key, and a restored swipe would delete it again.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    val style = LocalAppStyle.current.weight
    // A solid green behind a just-saved row; it fades out.
    val glow by animateColorAsState(if (highlighted) style.savedRow else style.savedRow.copy(alpha = 0f), label = "savedRow")
    SwipeToDismissBox(
        state, backgroundContent = {}, onDismiss = { onDelete() },
        modifier = Modifier.widthIn(max = 480.dp).padding(vertical = 3.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                // The sky shows through softly, but the text stays easy to read.
                .panel(RoundedCornerShape(14.dp), Fill(style.row))
                .background(glow)
                .clickable(onClickLabel = "Edit", onClick = onEdit)
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TimeIcon(log)
            Text(
                log.minuteOfDay?.let(::formatClock) ?: "—",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(formatWeight(log.weightLb), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
