package app.caloriecount.ui.day

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.caloriecount.data.DayRepository
import app.caloriecount.data.DeletedEntry
import app.caloriecount.data.FolderChange
import app.caloriecount.data.FolderRepository
import app.caloriecount.data.OrderRepository
import app.caloriecount.data.ReplacedFolder
import app.caloriecount.data.SuggestionAdd
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.domain.CalendarDay
import app.caloriecount.domain.DEFAULT_GOAL_CALORIES
import app.caloriecount.data.db.FoodTag
import app.caloriecount.data.db.FoodTagGroup
import app.caloriecount.domain.DayItem
import app.caloriecount.domain.DayOrder
import app.caloriecount.domain.SortBy
import app.caloriecount.domain.sortedOrder
import app.caloriecount.domain.DayState
import app.caloriecount.domain.InsertPoint
import app.caloriecount.domain.ItemRef
import app.caloriecount.domain.order
import app.caloriecount.domain.Today
import app.caloriecount.domain.parseServing
import app.caloriecount.ui.format.remainingText
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import app.caloriecount.settings.Handedness
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class DayUiState(
    val date: LocalDate,
    val isToday: Boolean,
    val state: DayState,
    val entries: List<FoodEntry>,
    val items: List<DayItem>,
    val total: Int,
    val goal: Int,
    val isOver: Boolean,
    val remaining: String,
    val confirmAddOnFastDay: Boolean,
    val canGoNext: Boolean,
    val today: LocalDate,
    val tags: List<FoodTag> = emptyList(),
    val tagGroups: List<FoodTagGroup> = emptyList(),
    /** Whether an API key is set, so AI features can be offered. */
    val hasApiKey: Boolean = false,
)

data class CalendarUiState(
    val month: YearMonth,
    val days: List<CalendarDay>,
    val selected: LocalDate,
    val today: LocalDate,
) {
    val canGoNext: Boolean get() = month < YearMonth.from(today)
}

/** A sort to offer Undo for; [before] is the order it replaced. */
data class OrderMessage(val text: String, val before: DayOrder, val date: LocalDate)

/** A folder change to offer Undo for. */
data class FolderMessage(val text: String, val change: FolderChange)

@OptIn(ExperimentalCoroutinesApi::class)
class DayViewModel(
    private val days: DayRepository,
    private val folders: FolderRepository,
    private val order: OrderRepository,
    private val today: Today,
    initialDate: LocalDate,
    /** Shared by all days and kept only while the app runs, so folders start closed after that. */
    private val _openFolders: MutableStateFlow<Set<Long>> = MutableStateFlow(emptySet()),
    private val tags: Flow<List<FoodTag>> = flowOf(emptyList()),
    /** Read at start and on each resume, as the key is changed in Settings. */
    private val hasApiKey: () -> Boolean = { false },
    /** Which side the drag handles go on; see [Handedness]. Shared app-wide, so a new day starts with the real value. */
    val handedness: StateFlow<Handedness> = MutableStateFlow(Handedness.RIGHT),
    private val tagGroups: Flow<List<FoodTagGroup>> = flowOf(emptyList()),
) : ViewModel() {
    val openFolders: StateFlow<Set<Long>> = _openFolders.asStateFlow()
    private val _folderMessages = Channel<FolderMessage>(Channel.BUFFERED)
    /** Each is delivered once. */
    val folderMessages: Flow<FolderMessage> = _folderMessages.receiveAsFlow()

    private val _orderMessages = Channel<OrderMessage>(Channel.BUFFERED)
    /** Each is delivered once. */
    val orderMessages: Flow<OrderMessage> = _orderMessages.receiveAsFlow()
    private val tagList = tags.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val currentDate = MutableStateFlow(initialDate)
    private val currentToday = MutableStateFlow(today.date())
    private val confirmFlag = MutableStateFlow(false)
    private val keyFlag = MutableStateFlow(hasApiKey())
    /** The month the open calendar shows; null while it is closed. */
    private val calendarMonth = MutableStateFlow<YearMonth?>(null)
    private var lastDelete: Deferred<DeletedEntry?>? = null

    val state: StateFlow<DayUiState> =
        combine(currentDate, currentToday) { d, t -> d to t }
            .flatMapLatest { (d, t) ->
                combine(days.observeDay(d), confirmFlag, tagList, keyFlag, tagGroups) { view, confirm, tagRows, key, groups ->
                    DayUiState(
                        date = d,
                        isToday = d == t,
                        state = view.state,
                        entries = view.entries,
                        items = view.items,
                        total = view.total,
                        goal = view.goal,
                        isOver = view.isOver,
                        remaining = remainingText(view.total, view.goal),
                        confirmAddOnFastDay = confirm,
                        canGoNext = d.isBefore(t),
                        today = t,
                        tags = tagRows,
                        tagGroups = groups,
                        hasApiKey = key,
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, placeholder(initialDate, currentToday.value))

    val calendar: StateFlow<CalendarUiState?> =
        combine(calendarMonth, currentDate, currentToday, ::Triple)
            .flatMapLatest { (month, selected, t) ->
                if (month == null) flowOf(null)
                else days.observeCalendar(month).map { CalendarUiState(month, it, selected, t) }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private fun placeholder(d: LocalDate, t: LocalDate) = DayUiState(
        date = d, isToday = d == t, state = DayState.EMPTY_TODAY, entries = emptyList(), items = emptyList(), total = 0,
        goal = DEFAULT_GOAL_CALORIES, isOver = false, remaining = remainingText(0, DEFAULT_GOAL_CALORIES),
        confirmAddOnFastDay = false, canGoNext = d.isBefore(t), today = t,
    )

    fun previousDay() = moveTo(currentDate.value.minusDays(1))

    fun nextDay() {
        if (currentDate.value.isBefore(currentToday.value)) moveTo(currentDate.value.plusDays(1))
    }

    fun openCalendar() { calendarMonth.value = YearMonth.from(currentDate.value) }

    fun closeCalendar() { calendarMonth.value = null }

    fun previousMonth() { calendarMonth.update { it?.minusMonths(1) } }

    fun nextMonth() {
        calendarMonth.update { if (it != null && it < YearMonth.from(currentToday.value)) it.plusMonths(1) else it }
    }

    fun pickDate(d: LocalDate) {
        if (d.isAfter(currentToday.value)) return
        closeCalendar()
        moveTo(d)
    }

    private fun moveTo(d: LocalDate) {
        confirmFlag.value = false
        currentDate.value = d
    }

    /** For when the tab is opened from another one. */
    fun showToday() {
        val now = today.date()
        closeCalendar()
        currentToday.value = now
        moveTo(now)
    }

    fun onResume() {
        keyFlag.value = hasApiKey()
        val old = currentToday.value
        val now = today.date()
        if (now == old) return
        if (currentDate.value == old) currentDate.value = now
        currentToday.value = now
    }

    fun markFast() {
        val d = currentDate.value
        viewModelScope.launch { days.markFast(d) }
    }

    fun unmarkFast() {
        val d = currentDate.value
        viewModelScope.launch { days.unmarkFast(d) }
    }

    fun requestAddFood(): Boolean {
        if (state.value.state == DayState.FAST) {
            confirmFlag.value = true
            return false
        }
        return true
    }

    fun confirmAddOnFastDay() { confirmFlag.value = false }

    fun dismissFastDayConfirm() { confirmFlag.value = false }

    fun updateEntry(
        entry: FoodEntry, name: String, caloriesText: String, perText: String, amountText: String, tagId: Long? = entry.tagId,
    ): Boolean {
        val trimmed = name.trim()
        val serving = parseServing(caloriesText, perText, amountText)
        if (trimmed.isEmpty() || serving == null) return false
        viewModelScope.launch { days.editEntry(entry.id, trimmed, serving, tagId) }
        return true
    }

    fun changeAmount(entry: FoodEntry, delta: Int) {
        viewModelScope.launch { days.changeAmount(entry.id, delta) }
    }

    fun delete(entry: FoodEntry) {
        lastDelete = viewModelScope.async { days.deleteEntry(entry) }
    }

    fun undoDelete() {
        val delete = lastDelete ?: return
        lastDelete = null
        viewModelScope.launch { delete.await()?.let { days.restoreEntry(it.entry, it.folder) } }
    }

    fun toggleFolder(id: Long) = _openFolders.update { if (id in it) it - id else it + id }

    /** The new folder starts open. */
    fun createFolder(name: String, entries: List<FoodEntry>) {
        viewModelScope.launch {
            val (folder, change) = folders.create(name, entries.map { it.id }) ?: return@launch
            _openFolders.update { it + folder.id }
            _folderMessages.send(FolderMessage("Folder created", change))
        }
    }

    /** A null [folderId] takes the food out of its folder. */
    fun moveToFolder(entry: FoodEntry, folderId: Long?) {
        val text = if (folderId != null) "Moved to ${folderName(folderId)}" else "Removed from ${folderName(entry.folderId)}"
        viewModelScope.launch { folders.move(entry.id, folderId)?.let { _folderMessages.send(FolderMessage(text, it)) } }
    }

    /** Puts [ref] at [dest]. Only a food that changes folder shows a message, with Undo. */
    fun move(ref: ItemRef, dest: InsertPoint) {
        val date = state.value.date
        val from = (ref as? ItemRef.Food)?.let { food -> state.value.entries.firstOrNull { it.id == food.id }?.folderId }
        val text = if (dest.folderId != null) "Moved to ${folderName(dest.folderId)}" else "Removed from ${folderName(from)}"
        viewModelScope.launch { order.move(date, ref, dest)?.let { _folderMessages.send(FolderMessage(text, it)) } }
    }

    /** Moves [ref] [delta] places up (negative) or down within its own list, stopping at either end. */
    fun moveBy(ref: ItemRef, delta: Int) {
        val current = state.value.items.order()
        val folderId = (ref as? ItemRef.Food)?.let { food -> current.inFolders.entries.firstOrNull { food.id in it.value }?.key }
        val scope = if (folderId == null) current.top else current.inFolders.getValue(folderId).map { ItemRef.Food(it) }
        val at = scope.indexOf(ref)
        if (at < 0) return
        val to = (at + delta).coerceIn(0, scope.size - 1)
        if (to != at) move(ref, InsertPoint(folderId, to))
    }

    private fun folderName(id: Long?): String =
        state.value.items.filterIsInstance<DayItem.Folder>().firstOrNull { it.folder.id == id }?.folder?.name ?: "folder"

    fun renameFolder(id: Long, name: String) {
        viewModelScope.launch { folders.rename(id, name) }
    }

    fun ungroup(id: Long) {
        viewModelScope.launch { folders.ungroup(id)?.let { _folderMessages.send(FolderMessage("Folder ungrouped", it)) } }
    }

    /** Rearranges the day once, by [by]; nothing remembers it afterwards. */
    fun sort(by: SortBy) {
        val date = state.value.date
        val items = state.value.items
        val tagRows = tagList.value
        val text = "Sorted by " + when (by) {
            SortBy.TIME_ADDED -> "time added"
            SortBy.CATEGORY -> "category"
            SortBy.CALORIES -> "calories"
            SortBy.NAME -> "name"
        }
        viewModelScope.launch {
            val before = order.current(date)
            order.apply(date, sortedOrder(items, by, tagRows))
            _orderMessages.send(OrderMessage(text, before, date))
        }
    }

    fun undoSort(before: DayOrder, date: LocalDate) {
        viewModelScope.launch { order.apply(date, before) }
    }

    fun undoFolderChange(change: FolderChange) {
        viewModelScope.launch { folders.undo(change) }
    }

    /** Puts back the foods a re-estimate replaced. */
    fun undoReplace(r: ReplacedFolder) {
        viewModelScope.launch { days.undoReplace(r) }
    }

    fun undoAdded(add: SuggestionAdd) {
        viewModelScope.launch { days.undo(add) }
    }
}
