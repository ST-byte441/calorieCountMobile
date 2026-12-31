package app.caloriecount.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import app.caloriecount.domain.tagSections

/** A dropdown with "None" first, then [tags] under the headings of their [groups]. [selected] is a tag id, or null for none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagPicker(
    tags: List<FoodTag>,
    groups: List<FoodTagGroup>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val current = tags.firstOrNull { it.id == selected }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        OutlinedTextField(
            value = current?.let { "${it.emoji} ${it.name}" } ?: "None",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Tag") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("None") }, onClick = { onSelect(null); open = false })
            val sections = tagSections(tags, groups).filter { it.tags.isNotEmpty() }
            sections.forEach { s ->
                // "Other" on its own would say nothing.
                if (sections.any { it.group != null }) {
                    Text(
                        s.name, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    )
                }
                s.tags.forEach { t ->
                    DropdownMenuItem(text = { Text("${t.emoji} ${t.name}") }, onClick = { onSelect(t.id); open = false })
                }
            }
        }
    }
}
