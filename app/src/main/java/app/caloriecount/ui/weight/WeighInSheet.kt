package app.caloriecount.ui.weight

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.caloriecount.data.db.WeightLog
import app.caloriecount.ui.format.formatClock
import app.caloriecount.ui.format.formatDayHeader
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** What the sheet is for: a new weigh-in on [date], timed with the clock when [isToday], or changing [log]'s weight. */
sealed interface SheetMode {
    data class New(val date: LocalDate, val isToday: Boolean) : SheetMode
    data class Edit(val log: WeightLog) : SheetMode
}

/**
 * Adds or edits one weigh-in. [onSave] returns false for a weight it won't take, which shows the error; once it
 * returns true the buttons stay disabled until the sheet closes, so quick taps log only once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeighInSheet(
    mode: SheetMode,
    sheetState: SheetState,
    now: () -> LocalDateTime,
    onSave: (String) -> Boolean,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val today = now().toLocalDate()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var input by remember {
        val start = (mode as? SheetMode.Edit)?.let { String.format(Locale.US, "%.1f", it.log.weightLb) } ?: ""
        mutableStateOf(TextFieldValue(start, TextRange(0, start.length)))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    // The time a new weigh-in today will get, kept current while the sheet is open.
    var clock by remember { mutableStateOf(now()) }
    if (mode is SheetMode.New && mode.isToday) {
        LaunchedEffect(Unit) {
            while (true) {
                delay((60_000L - clock.second * 1_000L - clock.nano / 1_000_000L).coerceAtLeast(1L))
                clock = now()
            }
        }
    }

    // The icon and the line under the title describe the weigh-in this sheet saves or changes. A new weigh-in
    // today goes on the clock's date, which may have moved past midnight since the sheet opened.
    val shown = when (mode) {
        is SheetMode.New ->
            if (mode.isToday) WeightLog(0, clock.toLocalDate(), clock.hour * 60 + clock.minute, 0.0)
            else WeightLog(0, mode.date, null, 0.0)
        is SheetMode.Edit -> mode.log
    }
    val day = if (shown.date == today) "Today" else formatDayHeader(shown.date, today)
    val time = shown.minuteOfDay?.let(::formatClock) ?: "No time"

    fun save() {
        if (busy) return
        if (onSave(input.text)) busy = true else error = true
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (mode is SheetMode.Edit) "Edit weigh-in" else "New weigh-in",
                style = MaterialTheme.typography.titleLarge,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("$day · $time", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TimeIcon(shown)
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; error = false },
                label = { Text("Weight") },
                suffix = { Text("lb") },
                isError = error,
                supportingText = if (error) {
                    { Text("Enter a weight between 50 and 1,000 lb.") }
                } else null,
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            Button(onClick = ::save, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(if (mode is SheetMode.Edit) "Save changes" else "Save weight")
            }
            if (mode is SheetMode.Edit) {
                TextButton(
                    onClick = { if (!busy) { busy = true; onDelete() } },
                    enabled = !busy,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete") }
            }
        }
    }
}
