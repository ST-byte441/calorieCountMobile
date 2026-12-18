package app.caloriecount.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import app.caloriecount.ui.common.AccentOutlinedButton
import app.caloriecount.R
import app.caloriecount.data.TagResult
import app.caloriecount.data.db.FoodTag
import app.caloriecount.domain.EMOJI_GROUPS
import app.caloriecount.ui.common.ArrowButton
import kotlinx.coroutines.launch

/** What the tag dialog is open on: a new tag (null) or the one with this id. */
private data class TagEdit(val tag: FoodTag?)

/** "No tags", "1 tag", "5 tags". */
internal fun tagCountLabel(n: Int): String = when (n) {
    0 -> "No tags"
    1 -> "1 tag"
    else -> "$n tags"
}

/** One line in Settings; Manage tags opens the full list in a pop-up, so Settings stays short however many tags there are. */
@Composable
fun TagsSection(
    tags: List<FoodTag>,
    onSave: suspend (id: Long?, emoji: String, name: String) -> TagResult,
    onDelete: (Long) -> Unit,
    onMove: (id: Long, delta: Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tags", style = MaterialTheme.typography.titleMedium)
        Text(
            tagCountLabel(tags.size), Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AccentOutlinedButton("Manage tags", onClick = { open = true })
    }
    if (open) TagsDialog(tags, onSave, onDelete, onMove, onDismiss = { open = false })
}

/** Full screen: the tag list with Add, edit, reorder and delete. Changes save as they're made. */
@Composable
private fun TagsDialog(
    tags: List<FoodTag>,
    onSave: suspend (id: Long?, emoji: String, name: String) -> TagResult,
    onDelete: (Long) -> Unit,
    onMove: (id: Long, delta: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf<TagEdit?>(null) }
    var deleting by remember { mutableStateOf<FoodTag?>(null) }

    val listState = rememberLazyListState()
    // A new tag goes at the end; scroll there so it can be seen.
    var lastCount by remember { mutableStateOf(tags.size) }
    LaunchedEffect(tags.size) {
        if (tags.size > lastCount) listState.animateScrollToItem(tags.lastIndex)
        lastCount = tags.size
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Close") }
                    Text("Tags", style = MaterialTheme.typography.titleLarge)
                }
                HorizontalDivider()
                LazyColumn(Modifier.weight(1f), state = listState) {
                    itemsIndexed(tags, key = { _, t -> t.id }) { i, t ->
                        ListItem(
                            modifier = Modifier.clickable { editing = TagEdit(t) },
                            headlineContent = { Text("${t.emoji} ${t.name}") },
                            // A second line of its own, so the buttons fit next to long names on narrow screens.
                            supportingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ArrowButton(R.drawable.ic_arrow_drop_up, "Move ${t.name} up", { onMove(t.id, -1) }, enabled = i > 0)
                                    ArrowButton(R.drawable.ic_arrow_drop_down, "Move ${t.name} down", { onMove(t.id, 1) }, enabled = i < tags.lastIndex)
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = { deleting = t }) { Text("Delete") }
                                }
                            },
                        )
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
                    AccentOutlinedButton("Add tag", onClick = { editing = TagEdit(null) })
                }
            }
        }
    }

    editing?.let { e ->
        TagEditorDialog(e.tag, onSave = onSave, onDismiss = { editing = null })
    }
    deleting?.let { t ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${t.name}?") },
            text = { Text("Foods with this tag will become untagged") },
            confirmButton = { TextButton(onClick = { onDelete(t.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TagEditorDialog(tag: FoodTag?, onSave: suspend (Long?, String, String) -> TagResult, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(tag?.name.orEmpty()) }
    var emoji by remember { mutableStateOf(tag?.emoji.orEmpty()) }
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
                LazyVerticalGrid(
                    GridCells.Adaptive(44.dp), Modifier.fillMaxWidth().heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    EMOJI_GROUPS.forEach { (group, emojis) ->
                        item(span = { GridItemSpan(maxLineSpan) }) { Text(group, style = MaterialTheme.typography.labelMedium) }
                        items(emojis) { e -> EmojiCell(e, selected = e == emoji) { emoji = it; error = null } }
                    }
                }
                OutlinedTextField(
                    emoji, { emoji = it; error = null }, label = { Text("Or type your own") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        when (onSave(tag?.id, emoji, name)) {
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
