package app.caloriecount.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.caloriecount.R
import app.caloriecount.data.GroupResult
import app.caloriecount.data.TagResult
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import app.caloriecount.domain.TagDrag
import app.caloriecount.domain.TagRow
import app.caloriecount.domain.missingDefaults
import app.caloriecount.domain.tagRows
import app.caloriecount.ui.common.AccentOutlinedButton
import app.caloriecount.ui.common.DragAutoScroll
import app.caloriecount.ui.common.ReorderHandle
import app.caloriecount.ui.common.dragHandle
import app.caloriecount.ui.common.insideFolder
import app.caloriecount.ui.common.moveActions
import app.caloriecount.ui.theme.Fill
import app.caloriecount.ui.theme.LocalAppStyle
import app.caloriecount.ui.theme.fade
import app.caloriecount.ui.theme.panel
import kotlinx.coroutines.launch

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

/** From this text size, what's beside a name goes under it. */
private const val LARGE_TEXT = 1.3f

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
    groups: List<FoodTagGroup>,
    actions: TagActions,
    /** True for right-handed owners, as on Today. */
    handleOnLeft: Boolean,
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
    if (open) TagsDialog(tags, groups, actions, handleOnLeft, onDismiss = { open = false })
}

/** A row to scroll to once it's in the list; a tag only counts once it's in [groupId]. */
private data class Reveal(val key: String, val groupId: Long?)

/** Full screen: the tags in groups that fold, with add, edit, reorder and delete. Changes save as they're made. */
@Composable
private fun TagsDialog(tags: List<FoodTag>, groups: List<FoodTagGroup>, actions: TagActions, handleOnLeft: Boolean, onDismiss: () -> Unit) {
    var popup by remember { mutableStateOf<TagPopup?>(null) }
    /** The groups shown open; null is Other. */
    var open by remember { mutableStateOf(emptySet<Long?>()) }
    val rows = remember(tags, groups, open) { tagRows(tags, groups, open) }
    val missing = remember(tags) { missingDefaults(tags) }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val drag = remember(listState) { TagDragState(listState) }
    drag.rows = rows
    DragAutoScroll(drag)
    val onDrop by rememberUpdatedState(actions)

    var reveal by remember { mutableStateOf<Reveal?>(null) }
    var knownTags by remember { mutableStateOf(tags.map { it.id }.toSet()) }
    var knownGroups by remember { mutableStateOf(groups.map { it.id }.toSet()) }
    // Show a tag or group that was just added, even in a closed group.
    LaunchedEffect(tags, groups) {
        val newTags = tags.filter { it.id !in knownTags }
        val newGroup = groups.firstOrNull { it.id !in knownGroups }
        knownTags = tags.map { it.id }.toSet()
        knownGroups = groups.map { it.id }.toSet()
        if (newTags.isNotEmpty()) {
            open = open + newTags.map { it.groupId }
            reveal = newTags.first().let { Reveal("tag-${it.id}", it.groupId) }
        } else if (newGroup != null) {
            reveal = Reveal("group-${newGroup.id}", null)
        }
    }
    LaunchedEffect(rows, reveal) {
        val r = reveal ?: return@LaunchedEffect
        val index = rows.indexOfFirst { it.key == r.key && (it !is TagRow.Tag || it.tag.groupId == r.groupId) }
        if (index < 0) return@LaunchedEffect
        reveal = null
        // Not in this effect, which starts again now that there's nothing left to reveal.
        scope.launch { listState.animateScrollToItem(index) }
    }
    /** The row just dropped, and the order of the rows before, until the new order arrives. */
    var dropped by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    // The list would follow the row at its top, which can leave the dropped one out of sight. Runs before the rows are laid out.
    SideEffect {
        val (key, before) = dropped ?: return@SideEffect
        if (rows.map { it.key } == before) return@SideEffect
        dropped = null
        val index = rows.indexOfFirst { it.key == key }
        val first = listState.firstVisibleItemIndex
        val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: first
        if (index in first + 1..last) listState.requestScrollToItem(first, listState.firstVisibleItemScrollOffset)
        else if (index >= 0) listState.requestScrollToItem(index)
    }

    val saveTag: suspend (Long?, String, String, Long?) -> TagResult = { id, emoji, name, groupId ->
        val before = tags.firstOrNull { it.id == id }
        actions.saveTag(id, emoji, name, groupId).also {
            if (it == TagResult.OK && before != null && before.groupId != groupId) {
                open = open + groupId
                reveal = Reveal("tag-${before.id}", groupId)
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Close") }
                    Text("Tags", style = MaterialTheme.typography.titleLarge)
                }
                HorizontalDivider()
                Box(
                    Modifier.weight(1f).onGloballyPositioned(drag::onContainer).pointerInput(drag) {
                        with(drag) {
                            trackPointer { drop ->
                                val before = drag.rows.map { it.key }
                                when (val item = drop?.item) {
                                    is TagDrag.Tag -> { dropped = "tag-${item.id}" to before; onDrop.moveTag(item.id, drop.delta) }
                                    is TagDrag.Group -> { dropped = "group-${item.id}" to before; onDrop.moveTagGroup(item.id, drop.delta) }
                                    null -> Unit
                                }
                            }
                        }
                    },
                ) {
                    LazyColumn(
                        Modifier.fillMaxSize().onGloballyPositioned(drag::onList), state = listState,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    ) {
                        items(rows, key = { it.key }) { row ->
                            val mark = Modifier.insertLine(drag, row.key)
                            val inGroup = if (groups.isEmpty()) Modifier else Modifier.insideFolder()
                            when (row) {
                                is TagRow.Heading -> {
                                    val id = row.section.group?.id
                                    GroupHeading(
                                        row, actions, onToggle = { open = if (id in open) open - id else open + id }, onPopup = { popup = it },
                                        drag, handleOnLeft, mark.fade(if (id != null && drag.dragged == TagDrag.Group(id)) 0.4f else 1f),
                                    )
                                }
                                is TagRow.Tag -> TagLine(
                                    row.tag, actions, onPopup = { popup = it }, drag, handleOnLeft,
                                    mark.fade(if (drag.dragged == TagDrag.Tag(row.tag.id)) 0.4f else 1f).then(inGroup),
                                )
                                is TagRow.Add -> Box(mark.fillMaxWidth().then(inGroup)) {
                                    TextButton(onClick = { popup = TagPopup.EditTag(null, row.group.id) }) { Text("+ Add to ${row.group.name}") }
                                }
                            }
                        }
                    }
                    DraggedTag(drag)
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
        is TagPopup.EditTag -> TagEditorDialog(p.tag, p.groupId, groups, saveTag, close)
        is TagPopup.DeleteTag -> DeleteDialog(p.tag.name, "Foods with this tag will become untagged", { actions.deleteTag(p.tag.id) }, close)
        is TagPopup.EditGroup -> GroupNameDialog(p.group, actions::saveTagGroup, close)
        is TagPopup.DeleteGroup -> DeleteDialog(p.group.name, "Its tags will move to Other", { actions.deleteTagGroup(p.group.id) }, close)
        TagPopup.Suggested -> SuggestedTagsDialog(missing, actions::addSuggestedTags, close)
        null -> Unit
    }
}

/** A bar like a folder's on Today, so it can't be taken for a tag. Other can only be folded. */
@Composable
private fun GroupHeading(
    row: TagRow.Heading,
    actions: TagActions,
    onToggle: () -> Unit,
    onPopup: (TagPopup) -> Unit,
    drag: TagDragState,
    handleOnLeft: Boolean,
    modifier: Modifier,
) {
    val group = row.section.group
    val style = LocalAppStyle.current
    val handle = @Composable {
        if (group != null) ReorderHandle("Reorder group ${group.name}", Modifier.dragHandle(drag, TagDrag.Group(group.id)))
    }
    Row(
        modifier.fillMaxWidth().padding(top = 8.dp)
            .panel(MaterialTheme.shapes.medium, Fill(style.folderHeader), tint = style.glass?.folderTint ?: Color.Unspecified),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (handleOnLeft) handle()
        Row(
            Modifier.weight(1f).clickable(onClick = onToggle)
                .semantics {
                    heading()
                    stateDescription = if (row.open) "Open" else "Closed"
                    if (group != null) customActions = moveActions { actions.moveTagGroup(group.id, it) }
                }
                .heightIn(min = 54.dp).padding(start = if (handleOnLeft && group != null) 0.dp else 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_arrow_drop_down), contentDescription = null, Modifier.rotate(if (row.open) 0f else -90f))
            val name = @Composable { modifier: Modifier ->
                Text(row.section.name, modifier, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            val count = @Composable { Text(tagCountLabel(row.section.tags.size), style = MaterialTheme.typography.bodyMedium, maxLines = 1) }
            if (LocalDensity.current.fontScale >= LARGE_TEXT) {
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) { name(Modifier); count() }
            } else {
                name(Modifier.weight(1f).padding(horizontal = 4.dp))
                count()
            }
            // Lines the count up with the groups that have a menu.
            if (group == null) Spacer(Modifier.width(if (handleOnLeft) 48.dp else 96.dp))
        }
        if (group != null) GroupMenu(group, onPopup)
        if (!handleOnLeft) handle()
    }
}

@Composable
private fun GroupMenu(group: FoodTagGroup, onPopup: (TagPopup) -> Unit) {
    var menu by remember { mutableStateOf(false) }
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

@Composable
private fun TagLine(
    tag: FoodTag,
    actions: TagActions,
    onPopup: (TagPopup) -> Unit,
    drag: TagDragState,
    handleOnLeft: Boolean,
    modifier: Modifier,
) {
    val handle = @Composable { ReorderHandle("Reorder ${tag.name}", Modifier.dragHandle(drag, TagDrag.Tag(tag.id))) }
    val name = @Composable { m: Modifier -> Text("${tag.emoji} ${tag.name}", m, style = MaterialTheme.typography.bodyLarge) }
    val delete = @Composable {
        TextButton(onClick = { onPopup(TagPopup.DeleteTag(tag)) }, Modifier.semantics { contentDescription = "Delete ${tag.name}" }) { Text("Delete") }
    }
    Row(
        modifier.fillMaxWidth().clickable { onPopup(TagPopup.EditTag(tag, tag.groupId)) }
            .semantics { customActions = moveActions { actions.moveTag(tag.id, it) } }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (handleOnLeft) handle()
        // Next to the button, large text would leave too little room for a name's longer words.
        if (LocalDensity.current.fontScale >= LARGE_TEXT) {
            Column(Modifier.weight(1f)) {
                name(Modifier.padding(start = 12.dp, top = 6.dp))
                delete()
            }
        } else {
            name(Modifier.weight(1f).padding(start = if (handleOnLeft) 0.dp else 12.dp))
            delete()
        }
        if (!handleOnLeft) handle()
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
