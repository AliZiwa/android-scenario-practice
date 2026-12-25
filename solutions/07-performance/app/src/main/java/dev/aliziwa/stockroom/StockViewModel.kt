package dev.aliziwa.stockroom

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the one screen shows. The screen reads this and nothing else. */
data class UiState(
    val query: String = "",
    val sort: Sort = Sort.NAME,
    /** The row the user tapped last, highlighted on screen. Null when none. */
    val selectedId: String? = null,
    /** The rows to show, already filtered and sorted. */
    val items: List<StockItem> = emptyList(),
    /** "299 items, total value 3,311,105.36". Computed once per query. */
    val footer: String = "",
)

/**
 * One screen: a search field, a sort toggle, the stock list and a footer with the count and the
 * total value.
 *
 * The query runs here, on [io], never in the composable. One pipeline, started in `init`, turns
 * what the user typed into queries: wait until the typing stops (debounce), skip a text that was
 * already queried (distinctUntilChanged), re-query when the sort changes (combine), and cancel a
 * query that is still running when a newer one is due (collectLatest).
 */
@OptIn(FlowPreview::class)
class StockViewModel(
    private val store: StockStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /**
     * Mirrors of `UiState.query` and `UiState.sort` for the pipeline. A `StateFlow` only emits when
     * its value changes, so a selection change, which only touches `UiState`, never reaches the
     * pipeline and never causes a query.
     */
    private val queryText = MutableStateFlow("")
    private val sortOrder = MutableStateFlow(Sort.NAME)

    init {
        viewModelScope.launch {
            searches().collectLatest { (text, sort) -> search(text, sort) }
        }
    }

    fun onQueryChanged(text: String) {
        _state.update { it.copy(query = text) }
        queryText.value = text
    }

    fun onSortChanged(sort: Sort) {
        _state.update { it.copy(sort = sort) }
        sortOrder.value = sort
    }

    /** Tapping a row highlights it. Tapping it again clears the highlight. No query. */
    fun onItemSelected(id: String) {
        _state.update { it.copy(selectedId = if (it.selectedId == id) null else id) }
    }

    /**
     * Fix 2. Each value is a query that should run: the text after the typing stopped, with the
     * current sort. An empty text is not debounced, so the first list and a cleared field are
     * instant. `distinctUntilChanged` sits after the debounce: typing "bo", "bol" and back to "bo"
     * within the window settles on "bo", which was already queried, so nothing runs.
     */
    private fun searches(): Flow<Pair<String, Sort>> = combine(
        queryText
            .debounce { text -> if (text.isEmpty()) 0L else DEBOUNCE_MS }
            .distinctUntilChanged(),
        sortOrder,
    ) { text, sort -> text to sort }

    /**
     * Fix 1. The query runs on [io]. If this coroutine is cancelled while the store is working,
     * `withContext` throws when the store returns, and the stale result never reaches the state.
     */
    private suspend fun search(text: String, sort: Sort) {
        val found = withContext(io) { store.query(text, sort) }
        _state.update { it.copy(items = found, footer = footerText(found)) }
    }

    companion object {
        const val DEBOUNCE_MS = 300L

        fun factory(store: StockStore) = viewModelFactory {
            initializer { StockViewModel(store) }
        }
    }
}
