package app.caloriecount.ui.day

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.caloriecount.R
import app.caloriecount.domain.SortBy

private val sortChoices = listOf(
    "Time added" to SortBy.TIME_ADDED, "Category" to SortBy.CATEGORY, "Calories" to SortBy.CALORIES, "Name" to SortBy.NAME,
)

/** The heading above a day's foods, with the Sort menu. */
@Composable
internal fun FoodLogHeader(onSort: (SortBy) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Food log", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Box {
            TextButton(onClick = { open = true }, contentPadding = PaddingValues(start = 12.dp, top = 8.dp, bottom = 8.dp)) {
                Text("Sort")
                Icon(painterResource(R.drawable.ic_arrow_drop_down), contentDescription = null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                sortChoices.forEach { (label, by) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onSort(by) })
                }
            }
        }
    }
}
