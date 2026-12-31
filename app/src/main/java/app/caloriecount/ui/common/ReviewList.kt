package app.caloriecount.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import app.caloriecount.ui.addfood.ReviewItem

/** The AI's items, each editable, retaggable and removable. Goes in a Column with its own spacing. */
@Composable
fun ReviewList(
    items: List<ReviewItem>,
    tags: List<FoodTag>,
    groups: List<FoodTagGroup>,
    onEdit: (Int, ReviewItem) -> Unit,
    onRemove: (Int) -> Unit,
) {
    items.forEachIndexed { i, item ->
        if (i > 0) HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                item.name, { onEdit(i, item.copy(name = it)) }, label = { Text("Name") },
                singleLine = true, modifier = Modifier.weight(1f), isError = item.name.isBlank(),
            )
            TextButton(onClick = { onRemove(i) }) { Text("Remove") }
        }
        ServingFields(
            item.caloriesText, item.perText, item.amountText,
            { onEdit(i, item.copy(caloriesText = it)) },
            { onEdit(i, item.copy(perText = it)) },
            { onEdit(i, item.copy(amountText = it)) },
        )
        TagPicker(tags, groups, item.tagId, { onEdit(i, item.copy(tagId = it)) }, Modifier.fillMaxWidth())
    }
}
