package app.caloriecount.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.caloriecount.R
import app.caloriecount.data.GroupResult
import app.caloriecount.data.TagResult
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import app.caloriecount.domain.missingDefaults
import app.caloriecount.domain.tagSections
import app.caloriecount.ui.common.AccentOutlinedButton
import app.caloriecount.ui.common.ArrowButton

/** What the Tags screen can do. A null id adds; a null group is Other. */
interface TagActions {
    suspend fun saveTag(id: Long?, emoji: String, name: String, groupId: Long?): TagResult
    fun deleteTag(id: Long)
    fun moveTag(id: Long, delta: Int)
    fun addSuggestedTags(names: Set<String>)
    suspend fun saveTagGroup(id: Long?, name: String): GroupResult
    fun deleteTagGroup(id: Long)
    fun moveTagGroup(id: Long, delta: Int)
}

/** The pop-up open on top of the tag list. */
private sealed interface TagPopup {
    /** A new tag for [groupId] when [tag] is null. */
    data class EditTag(val tag: FoodTag?, val groupId: Long?) : TagPopup
    data class DeleteTag(val tag: FoodTag) : TagPopup
    data class EditGroup(val group: FoodTagGroup?) : TagPopup
    data class DeleteGroup(val group: FoodTagGroup) : TagPopup
    data object Suggested : TagPopup
}

/** One line of the list. [key] stays the same while it moves. */
private sealed interface TagRow {
    val key: String

    data class Heading(val group: FoodTagGroup?, val name: String, val first: Boolean, val last: Boolean) : TagRow {
        override val key = "group-${group?.id}"
    }
    data class Tag(val tag: FoodTag, val first: Boolean, val last: Boolean) : TagRow {
        override val key = "tag-${tag.id}"
    }
    data class Add(val group: FoodTagGroup) : TagRow {
        override val key = "add-${group.id}"
    }
}

private fun tagRows(tags: List<FoodTag>, groups: List<FoodTagGroup>): List<TagRow> = buildList {
    for (s in tagSections(tags, groups)) {
        // With no groups at all, "Other" would head the whole list.
        if (groups.isNotEmpty()) add(TagRow.Heading(s.group, s.name, s.group == groups.first(), s.group == groups.last()))
        s.tags.forEachIndexed { i, t -> add(TagRow.Tag(t, i == 0, i == s.tags.lastIndex)) }
        if (s.group != null) add(TagRow.Add(s.group))
    }
}

/** From this text size, a tag's buttons go under its name. */
private const val LARGE_TEXT = 1.3f

/** "No tags", "1 tag", "5 tags". */
internal fun tagCountLabel(n: Int): String = when (n) {
    0 -> "No tags"
    1 -> "1 tag"
    else -> "$n tags"
}

/** One line in Settings; Manage tags opens the full list in a pop-up, so Settings stays short however many tags there are. */
@Composable
fun TagsSection(tags: List<FoodTag>, groups: List<FoodTagGroup>, actions: TagActions) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tags", style = MaterialTheme.typography.titleMedium)
        Text(
            tagCountLabel(tags.size), Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AccentOutlinedButton("Manage tags", onClick = { open = true })
    }
    if (open) TagsDialog(tags, groups, actions, onDismiss = { open = false })
}

/** Full screen: the tags in their groups, with add, edit, reorder and delete. Changes save as they're made. */
@Composable
private fun TagsDialog(tags: List<FoodTag>, groups: List<FoodTagGroup>, actions: TagActions, onDismiss: () -> Unit) {
    var popup by remember { mutableStateOf<TagPopup?>(null) }
    val rows = remember(tags, groups) { tagRows(tags, groups) }
    val missing = remember(tags) { missingDefaults(tags) }

    val listState = rememberLazyListState()
    // Scroll to a tag or group that was just added, so it can be seen.
    var known by remember { mutableStateOf((tags.map { "tag-${it.id}" } + groups.map { "group-${it.id}" }).toSet()) }
    LaunchedEffect(rows) {
        val added = rows.indexOfFirst { (it is TagRow.Tag || (it as? TagRow.Heading)?.group != null) && it.key !in known }
        known = (tags.map { "tag-${it.id}" } + groups.map { "group-${it.id}" }).toSet()
        if (added >= 0) listState.animateScrollToItem(added)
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
                    items(rows, key = { it.key }) { row ->
                        when (row) {
                            is TagRow.Heading -> GroupHeading(row, actions, onPopup = { popup = it })
                            is TagRow.Tag -> TagLine(row, actions, onPopup = { popup = it })
                            is TagRow.Add -> TextButton(
                                onClick = { popup = TagPopup.EditTag(null, row.group.id) }, modifier = Modifier.padding(horizontal = 4.dp),
                            ) { Text("+ Add to ${row.group.name}") }
                        }
                    }
                }
                HorizontalDivider()
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    if (missing.isNotEmpty()) AccentOutlinedButton("Add suggested tags", onClick = { popup = TagPopup.Suggested })
                    if (groups.isEmpty()) AccentOutlinedButton("Add tag", onClick = { popup = TagPopup.EditTag(null, null) })
                    AccentOutlinedButton("Add group", onClick = { popup = TagPopup.EditGroup(null) })
                }
            }
        }
    }

    val close = { popup = null }
    when (val p = popup) {
        is TagPopup.EditTag -> TagEditorDialog(p.tag, p.groupId, groups, actions::saveTag, close)
        is TagPopup.DeleteTag -> DeleteDialog(p.tag.name, "Foods with this tag will become untagged", { actions.deleteTag(p.tag.id) }, close)
        is TagPopup.EditGroup -> GroupNameDialog(p.group, actions::saveTagGroup, close)
        is TagPopup.DeleteGroup -> DeleteDialog(p.group.name, "Its tags will move to Other", { actions.deleteTagGroup(p.group.id) }, close)
        TagPopup.Suggested -> SuggestedTagsDialog(missing, actions::addSuggestedTags, close)
        null -> Unit
    }
}

@Composable
private fun GroupHeading(row: TagRow.Heading, actions: TagActions, onPopup: (TagPopup) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            row.name, Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        )
        val group = row.group ?: return@Row
        ArrowButton(R.drawable.ic_arrow_drop_up, "Move group ${group.name} up", { actions.moveTagGroup(group.id, -1) }, enabled = !row.first)
        ArrowButton(R.drawable.ic_arrow_drop_down, "Move group ${group.name} down", { actions.moveTagGroup(group.id, 1) }, enabled = !row.last)
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "Options for ${group.name}")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onPopup(TagPopup.EditGroup(group)) })
                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onPopup(TagPopup.DeleteGroup(group)) })
            }
        }
    }
}

@Composable
private fun TagLine(row: TagRow.Tag, actions: TagActions, onPopup: (TagPopup) -> Unit) {
    val t = row.tag
    val name = @Composable { modifier: Modifier -> Text("${t.emoji} ${t.name}", modifier, style = MaterialTheme.typography.bodyLarge) }
    val buttons = @Composable {
        ArrowButton(R.drawable.ic_arrow_drop_up, "Move ${t.name} up", { actions.moveTag(t.id, -1) }, enabled = !row.first)
        ArrowButton(R.drawable.ic_arrow_drop_down, "Move ${t.name} down", { actions.moveTag(t.id, 1) }, enabled = !row.last)
        TextButton(onClick = { onPopup(TagPopup.DeleteTag(t)) }, Modifier.semantics { contentDescription = "Delete ${t.name}" }) { Text("Delete") }
    }
    val line = Modifier.fillMaxWidth().clickable { onPopup(TagPopup.EditTag(t, t.groupId)) }.padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
    val spacing = Arrangement.spacedBy(4.dp)
    // Next to the buttons, large text would leave too little room for a name's longer words.
    if (LocalDensity.current.fontScale >= LARGE_TEXT) {
        Column(line) {
            name(Modifier.padding(top = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacing) { buttons() }
        }
    } else {
        Row(line, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacing) {
            name(Modifier.weight(1f))
            buttons()
        }
    }
}

@Composable
private fun DeleteDialog(name: String, text: String, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete $name?") },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDelete(); onDismiss() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
