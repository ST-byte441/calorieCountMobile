package app.caloriecount.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caloriecount.R
import app.caloriecount.domain.ActivityLevel
import app.caloriecount.domain.BodyDetails
import app.caloriecount.domain.BodyNumbers
import app.caloriecount.domain.Pace
import app.caloriecount.domain.Sex
import app.caloriecount.ui.format.formatCalories
import app.caloriecount.ui.format.formatWeight
import app.caloriecount.ui.theme.glassPanel
import java.time.LocalDate
import java.util.Locale

/** Works out BMI and a daily goal from the owner's details and latest weigh-in. */
@Composable
fun GoalDetailsScreen(vm: GoalDetailsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by vm.state.collectAsStateWithLifecycle()
    var pickingBirthday by rememberSaveable { mutableStateOf(false) }
    var pickingActivity by rememberSaveable { mutableStateOf(false) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.onResume() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back") }
            Text("Suggest a goal", style = MaterialTheme.typography.titleLarge)
        }
        val s = state ?: return@Column

        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HeightField("Height (ft)", s.feet, vm::setFeet, s.heightError != null, Modifier.weight(1f))
                HeightField("Height (in)", s.inches, vm::setInches, s.heightError != null, Modifier.weight(1f))
            }
            s.heightError?.let { ErrorText(it) }
        }
        Column {
            PickerRow(
                "Birthday", s.birthday?.let { "${fullDate.format(it)} (${s.age})" }, onClick = { pickingBirthday = true },
            )
            s.birthdayError?.let { ErrorText(it) }
        }
        Choice("Sex", listOf(Sex.MALE to "Male", Sex.FEMALE to "Female"), s.sex, vm::setSex)
        PickerRow("Activity", s.activity?.label, onClick = { pickingActivity = true })
        Choice("Pace (lb a week)", Pace.entries.map { it to it.label }, s.pace, vm::setPace)

        HorizontalDivider()
        val weight = s.weightLb
        if (weight == null) {
            Text("Log your weight to see your numbers.")
        } else {
            NumberRow("Weight", "${formatWeight(weight)}, latest weigh-in")
            if (s.numbers != null && s.details != null) Results(s.numbers, s.details, s.currentGoal, vm::useSuggestion)
        }
        Text(
            "Estimates for adults, not medical advice.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (pickingBirthday) {
        BirthdayDialog(state?.birthday, onPick = vm::setBirthday, onDismiss = { pickingBirthday = false })
    }
    if (pickingActivity) {
        ActivityDialog(state?.activity, onPick = { vm.setActivity(it); pickingActivity = false }, onDismiss = { pickingActivity = false })
    }
}

@Composable
private fun Results(n: BodyNumbers, details: BodyDetails, currentGoal: Int, onUse: () -> Unit) {
    NumberRow("BMI", "${oneDecimal(n.bmi)} ${n.category.label}")
    NumberRow("Healthy weight", "${oneDecimal(n.healthyLowLb)}-${oneDecimal(n.healthyHighLb)} lb")
    NumberRow("BMR", formatCalories(n.bmr))
    NumberRow("To stay the same weight", formatCalories(n.maintenance))
    val calories = n.suggestion.calories
    if (calories != null) NumberRow("Suggested goal", formatCalories(calories), bold = true)
    reasonText(n.suggestion.reason, details)?.let { Text(it) }
    if (calories != null) UseGoalButton(calories, currentGoal, onUse)
}

/** Shows "✓ Using" while the goal is already [calories]. */
@Composable
internal fun UseGoalButton(calories: Int, currentGoal: Int, onUse: () -> Unit) {
    val using = calories == currentGoal
    Button(
        onClick = onUse,
        enabled = !using,
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Text(
            if (using) "✓ Using ${formatCalories(calories)}" else "Use ${formatCalories(calories)}",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

private fun oneDecimal(n: Double): String = String.format(Locale.US, "%.1f", n)

@Composable
private fun HeightField(label: String, text: String, onTextChange: (String) -> Unit, isError: Boolean, modifier: Modifier) {
    OutlinedTextField(
        text, onTextChange, modifier, label = { Text(label) }, singleLine = true, isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun ErrorText(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun NumberRow(label: String, value: String, bold: Boolean = false) {
    val weight = if (bold) FontWeight.Bold else null
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), fontWeight = weight)
        Text(value, fontWeight = weight, textAlign = TextAlign.End)
    }
}

/** A value picked in a dialog. */
@Composable
private fun PickerRow(label: String, value: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label)
        Text(value ?: "Choose", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label)
        Box {
            // The buttons are 40.dp tall inside the 48.dp they need for touch.
            Box(Modifier.matchParentSize().padding(vertical = 4.dp).glassPanel(CircleShape))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { i, (option, text) ->
                    SegmentedButton(
                        selected = option == selected,
                        onClick = { onSelect(option) },
                        shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        colors = SegmentedButtonDefaults.colors(inactiveContainerColor = Color.Transparent),
                    ) { Text(text) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthdayDialog(birthday: LocalDate?, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val today = LocalDate.now()
    val todayMillis = birthdayToPicker(today)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = birthday?.let(::birthdayToPicker),
        yearRange = 1900..today.year,
        // A birthday is many years back, so typing it beats paging to it.
        initialDisplayMode = DisplayMode.Input,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onPick(birthdayFromPicker(it)) }; onDismiss() },
                enabled = state.selectedDateMillis != null,
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

@Composable
private fun ActivityDialog(selected: ActivityLevel?, onPick: (ActivityLevel) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Activity") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ActivityLevel.entries.forEach { level ->
                    Row(
                        Modifier.fillMaxWidth().selectable(level == selected, role = Role.RadioButton) { onPick(level) }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = level == selected, onClick = null)
                        Text(level.label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Text("Exercise: 15-30 minutes with a raised heart rate.", style = MaterialTheme.typography.bodySmall)
                Text("Intense exercise: 45-120 minutes with a raised heart rate.", style = MaterialTheme.typography.bodySmall)
                Text("Very intense exercise: 2 hours or more with a raised heart rate.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
