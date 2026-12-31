package app.caloriecount.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.caloriecount.data.GroupResult
import app.caloriecount.data.TagResult
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import app.caloriecount.domain.DefaultGroup
import app.caloriecount.domain.EMOJI_GROUPS
import app.caloriecount.domain.OTHER_GROUP
import kotlinx.coroutines.launch

/** Adds a tag when [tag] is null, starting in the group with [initialGroupId] (null for Other). */
@Composable
internal fun TagEditorDialog(
    tag: FoodTag?,
    initialGroupId: Long?,
    groups: List<FoodTagGroup>,
    onSave: suspend (id: Long?, emoji: String, name: String, groupId: Long?) -> TagResult,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(tag?.name.orEmpty()) }
    var emoji by remember { mutableStateOf(tag?.emoji.orEmpty()) }
    var groupId by remember { mutableStateOf(initialGroupId) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (tag == null) "Add tag" else "Edit tag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it; error = null }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                if (groups.isNotEmpty()) GroupPicker(groups, groupId, onSelect = { groupId = it })
                // Gives up its height first, so the fields stay in view on a short screen.
                LazyVerticalGrid(
                    GridCells.Adaptive(44.dp), Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    EMOJI_GROUPS.forEach { (group, emojis) ->
                        item(span = { GridItemSpan(maxLineSpan) }) { Text(group, style = MaterialTheme.typography.labelMedium) }
                        items(emojis) { e -> EmojiCell(e, selected = e == emoji) { emoji = it; error = null } }
                    }
                }
                OutlinedTextField(
                    emoji, { emoji = it; error = null }, label = { Text("Or use another emoji from your keyboard") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        when (onSave(tag?.id, emoji, name, groupId)) {
                            TagResult.OK -> onDismiss()
                            TagResult.BLANK_NAME -> error = "Enter a name."
                            TagResult.DUPLICATE_NAME -> error = "You already have a tag with that name."
                            TagResult.BAD_EMOJI -> error = "Pick one or two emoji."
                        }
                    }
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Every group, then Other (null). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupPicker(groups: List<FoodTagGroup>, selected: Long?, onSelect: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = groups.firstOrNull { it.id == selected }?.name ?: OTHER_GROUP,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Group") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            groups.forEach { g -> DropdownMenuItem(text = { Text(g.name) }, onClick = { onSelect(g.id); open = false }) }
            DropdownMenuItem(text = { Text(OTHER_GROUP) }, onClick = { onSelect(null); open = false })
        }
    }
}

/** Adds a group when [group] is null, else renames it. */
@Composable
internal fun GroupNameDialog(group: FoodTagGroup?, onSave: suspend (id: Long?, name: String) -> GroupResult, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(group?.name.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (group == null) "Add group" else "Rename group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it; error = null }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        when (onSave(group?.id, name)) {
                            GroupResult.OK -> onDismiss()
                            GroupResult.BLANK_NAME -> error = "Enter a name."
                            GroupResult.DUPLICATE_NAME -> error = "You already have a group with that name."
                        }
                    }
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The default tags the owner doesn't have. Nothing starts ticked. */
@Composable
internal fun SuggestedTagsDialog(missing: List<DefaultGroup>, onAdd: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf(emptySet<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add suggested tags") },
        text = {
            LazyColumn(Modifier.fillMaxWidth()) {
                missing.forEach { g ->
                    item {
                        Text(
                            g.name, Modifier.padding(top = 8.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(g.tags) { (emoji, name) ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(name in picked, role = Role.Checkbox) {
                                picked = if (it) picked + name else picked - name
                            },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Checkbox(checked = name in picked, onCheckedChange = null)
                            Text("$emoji $name", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(picked); onDismiss() }, enabled = picked.isNotEmpty()) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EmojiCell(emoji: String, selected: Boolean, onPick: (String) -> Unit) {
    Surface(
        onClick = { onPick(emoji) },
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.size(44.dp).clearAndSetSemantics {
            contentDescription = "Emoji $emoji"
            role = Role.Button
            this.selected = selected
        },
    ) {
        Box(contentAlignment = Alignment.Center) { Text(emoji, style = MaterialTheme.typography.titleLarge) }
    }
}
