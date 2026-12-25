package dev.aliziwa.partsbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the one screen shows. */
data class UiState(
    val search: String = "",
    val loading: Boolean = false,
    /** The rows on screen: every page loaded so far for the last search, in order. */
    val parts: List<Part> = emptyList(),
    /** True when the catalog said there is another page. The "Load more" button shows only then. */
    val hasMore: Boolean = false,
    val error: String? = null,
)

/**
 * One screen: a search field, the parts, and a "Load more" button. "Search" asks the catalog for
 * the first page of parts matching the field. "Load more" asks for the next page, using the cursor
 * the catalog gave with the last one. The search text and the cursor travel as GraphQL variables.
 */
class PartsViewModel(
    private val api: PartsApi,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** The text the rows on screen were searched with. "Load more" keeps using it until the next [search]. */
    private var activeSearch = ""

    /** Where the next page starts. Null before the first page of a search. */
    private var endCursor: String? = null

    /** The one running request. Replaced on every [search] so an old page cannot land on a new list. */
    private var loadJob: Job? = null

    init {
        search()
    }

    fun onSearchChanged(text: String) = _state.update { it.copy(search = text) }

    /** Page 1 for the text in the field. The rows are replaced when the page lands. */
    fun search() {
        activeSearch = _state.value.search.trim()
        endCursor = null
        _state.update { it.copy(hasMore = false) }
        load(after = null)
    }

    /** The next page, only if the catalog said there is one and nothing is loading. */
    fun loadMore() {
        val current = _state.value
        if (!current.hasMore || current.loading) return
        load(after = endCursor)
    }

    private fun load(after: String?) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val result = withContext(io) { api.parts(activeSearch, PAGE_SIZE, after) }) {
                is PartsResult.Loaded -> {
                    endCursor = result.page.endCursor
                    _state.update {
                        it.copy(
                            loading = false,
                            parts = if (after == null) result.page.parts else it.parts + result.page.parts,
                            hasMore = result.page.hasNextPage,
                        )
                    }
                }
                is PartsResult.Failed -> _state.update { it.copy(loading = false, error = result.message) }
            }
        }
    }

    companion object {
        const val PAGE_SIZE = 20

        fun factory(api: PartsApi) = viewModelFactory { initializer { PartsViewModel(api) } }
    }
}
