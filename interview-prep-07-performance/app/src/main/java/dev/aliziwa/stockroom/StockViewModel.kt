package dev.aliziwa.stockroom

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the user has chosen on the one screen. */
data class UiState(
    val query: String = "",
    val sort: Sort = Sort.NAME,
    /** The row the user tapped last, highlighted on screen. Null when none. */
    val selectedId: String? = null,
)

/**
 * One screen: a search field, a sort toggle, the stock list and a footer with the count and the
 * total value. The ViewModel keeps what the user chose; the screen asks the store for the list.
 */
class StockViewModel : ViewModel() {

    /** The screen reads this to build the list. */
    val store = FakeStockStore(SampleStock.items())

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun onQueryChanged(text: String) {
        _state.update { it.copy(query = text) }
    }

    fun onSortChanged(sort: Sort) {
        _state.update { it.copy(sort = sort) }
    }

    /** Tapping a row highlights it. Tapping it again clears the highlight. */
    fun onItemSelected(id: String) {
        _state.update { it.copy(selectedId = if (it.selectedId == id) null else id) }
    }
}
