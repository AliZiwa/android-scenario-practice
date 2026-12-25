package dev.aliziwa.partsbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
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
    /** The rows on screen: everything loaded so far that matches the search. */
    val parts: List<Part> = emptyList(),
    val error: String? = null,
)

/**
 * One screen: a search field, the parts, and a "Load more" button. The catalog is loaded when the
 * ViewModel is created. "Search" filters what is loaded. "Load more" asks the catalog again.
 */
class PartsViewModel(
    private val api: PartsApi,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Every part the catalog has sent so far. The search filters this list on the device. */
    private var loaded: List<Part> = emptyList()

    init {
        loadMore() // The first page is the first "load more".
    }

    fun onSearchChanged(text: String) = _state.update { it.copy(search = text) }

    fun search() = _state.update { it.copy(parts = filter(loaded, it.search)) }

    fun loadMore() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val result = withContext(io) { api.parts() }) {
                is PartsResult.Loaded -> {
                    loaded = loaded + result.parts
                    _state.update { it.copy(loading = false, parts = filter(loaded, it.search)) }
                }
                is PartsResult.Failed -> _state.update { it.copy(loading = false, error = result.message) }
            }
        }
    }

    private fun filter(parts: List<Part>, search: String): List<Part> {
        val needle = search.trim()
        if (needle.isEmpty()) return parts
        return parts.filter { it.number.contains(needle, ignoreCase = true) || it.name.contains(needle, ignoreCase = true) }
    }

    companion object {
        fun factory(api: PartsApi) = viewModelFactory { initializer { PartsViewModel(api) } }
    }
}
