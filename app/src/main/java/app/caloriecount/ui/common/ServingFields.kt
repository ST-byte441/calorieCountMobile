package app.caloriecount.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.caloriecount.domain.Serving
import app.caloriecount.domain.formatAmount
import app.caloriecount.domain.parseAmount
import app.caloriecount.domain.parseServing
import app.caloriecount.ui.format.formatCalories

/** The texts that stand for [s] in [ServingFields]: calories, per and amount, with 1 left blank. */
fun servingTexts(s: Serving): Triple<String, String, String> {
    fun text(value: Double) = if (value == 1.0) "" else formatAmount(value)
    return Triple(s.calories.toString(), text(s.per), text(s.amount))
}

/** "500 Calories per 4, you had 5 = 625 Cal". Per and amount may stay blank, which means 1. */
@Composable
fun ServingFields(
    calories: String,
    per: String,
    amount: String,
    onCalories: (String) -> Unit,
    onPer: (String) -> Unit,
    onAmount: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val started = calories.isNotBlank() || per.isNotBlank() || amount.isNotBlank()
    val total = parseServing(calories, per, amount)?.total
    val caloriesOk = parseServing(calories, "", "") != null
    val onlyTotalTooHigh = total == null && caloriesOk && parseAmount(per) != null && parseAmount(amount) != null
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Two per row: three don't leave room for the labels in a dialog.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                calories, onCalories, label = { Text("Calories") }, singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = calories.isNotBlank() && !caloriesOk,
            )
            AmountField("Per", per, onPer, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AmountField("You had", amount, onAmount, Modifier.weight(1f))
            Text(
                if (total != null) "= ${formatCalories(total)} Cal" else "",
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
            )
        }
        if (started && total == null) {
            Text(
                if (onlyTotalTooHigh) "The total can't be above 20,000 Cal."
                else "Calories must be 0 to 20,000. Per and You had must be above 0, like 2, 1.5 or 1/3, " +
                    "with up to 2 decimals, or 3 digits on each side of the slash.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AmountField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    // Holds the cursor, which the slash button needs. The text itself belongs to the caller.
    var state by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val field = if (state.text == value) state else TextFieldValue(value, TextRange(value.length))
    fun change(new: TextFieldValue) {
        state = new
        if (new.text != value) onChange(new.text)
    }
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        field, ::change, label = { Text(label) }, placeholder = { Text("1") }, singleLine = true,
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = parseAmount(value) == null,
        // Many number keyboards have no slash.
        trailingIcon = if (!focused) null else {
            {
                IconButton(
                    onClick = {
                        val at = field.selection
                        change(TextFieldValue(value.replaceRange(at.min, at.max, "/"), TextRange(at.min + 1)))
                    },
                    enabled = value.isNotBlank() && '/' !in value,
                    modifier = Modifier.semantics { contentDescription = "Add a slash to $label" },
                ) { Text("/", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge) }
            }
        },
    )
}
