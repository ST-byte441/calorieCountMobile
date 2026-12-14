package app.caloriecount.ui.day

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.caloriecount.R
import app.caloriecount.domain.CalendarDay
import app.caloriecount.domain.CalendarMark
import app.caloriecount.domain.leadingBlanks
import app.caloriecount.ui.common.ArrowButton
import app.caloriecount.ui.format.formatFullDay
import app.caloriecount.ui.format.formatMonth
import java.time.LocalDate

/** A month of days to jump to, showing which were logged, fasted or not logged. */
@Composable
fun CalendarDialog(
    state: CalendarUiState,
    onPick: (LocalDate) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(16.dp).widthIn(max = 400.dp),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ArrowButton(R.drawable.ic_chevron_left, "Previous month", onPreviousMonth)
                    Text(
                        formatMonth(state.month), style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                    )
                    ArrowButton(R.drawable.ic_chevron_right, "Next month", onNextMonth, enabled = state.canGoNext)
                }
                MonthGrid(state, onPick)
                Legend()
                TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) { Text("Close") }
            }
        }
    }
}

@Composable
private fun MonthGrid(state: CalendarUiState, onPick: (LocalDate) -> Unit) {
    Column {
        Row(Modifier.clearAndSetSemantics {}) { // each day already reads out its weekday
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(
                    it, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
            }
        }
        val cells = List<CalendarDay?>(leadingBlanks(state.month)) { null } + state.days
        // Always six weeks, so the dialog doesn't jump in height between months.
        repeat(6) { week ->
            Row {
                repeat(7) { weekday ->
                    val day = cells.getOrNull(week * 7 + weekday)
                    if (day == null) Spacer(Modifier.weight(1f).height(CELL_HEIGHT))
                    else DayCell(day, state, onPick, Modifier.weight(1f))
                }
            }
        }
    }
}

private val CELL_HEIGHT = 44.dp

@Composable
private fun DayCell(day: CalendarDay, state: CalendarUiState, onPick: (LocalDate) -> Unit, modifier: Modifier) {
    val selected = day.date == state.selected
    val isToday = day.date == state.today
    val enabled = !day.date.isAfter(state.today)
    val description = listOfNotNull(
        formatFullDay(day.date), "today".takeIf { isToday },
        when (day.mark) {
            CalendarMark.LOGGED -> "logged"
            CalendarMark.FAST -> "fast"
            CalendarMark.NOT_LOGGED -> "not logged"
            CalendarMark.NONE -> null
        },
    ).joinToString(", ")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.height(CELL_HEIGHT).clip(MaterialTheme.shapes.small)
            .then(
                if (selected) Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface), MaterialTheme.shapes.small)
                else Modifier,
            )
            .selectable(selected, enabled = enabled, role = Role.Button) { onPick(day.date) }
            .semantics { contentDescription = description },
    ) {
        Box(Modifier.size(34.dp).dayMark(day.mark), contentAlignment = Alignment.Center) {
            Text(
                day.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday) FontWeight.Bold else null,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    day.mark == CalendarMark.LOGGED -> MaterialTheme.colorScheme.onPrimary
                    day.mark == CalendarMark.FAST -> MaterialTheme.colorScheme.onTertiaryContainer
                    day.mark == CalendarMark.NOT_LOGGED -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1, softWrap = false,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/** Solid, ringed and dashed, so the marks differ in shape as well as color. */
@Composable
private fun Modifier.dayMark(mark: CalendarMark): Modifier = when (mark) {
    CalendarMark.LOGGED -> background(MaterialTheme.colorScheme.primary, CircleShape)
    CalendarMark.FAST -> background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape)
        .border(2.dp, MaterialTheme.colorScheme.tertiary, CircleShape)
    CalendarMark.NOT_LOGGED -> dashedCircle(MaterialTheme.colorScheme.error)
    CalendarMark.NONE -> this
}

private fun Modifier.dashedCircle(color: Color) = drawBehind {
    val width = 1.5.dp.toPx()
    val dash = 3.dp.toPx()
    drawCircle(
        color, radius = (size.minDimension - width) / 2,
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
    )
}

@Composable
private fun Legend() {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        listOf(
            CalendarMark.LOGGED to "Logged", CalendarMark.FAST to "Fast", CalendarMark.NOT_LOGGED to "Not logged",
        ).forEach { (mark, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(16.dp).dayMark(mark))
                Text(label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
