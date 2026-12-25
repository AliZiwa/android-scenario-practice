package dev.aliziwa.roster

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
    val list: RosterList = RosterList.Loading,
    val simulateOffline: Boolean = false,
)

/**
 * One screen: this week's shifts, with a swap request per swappable shift.
 *
 * The ViewModel owns the coroutines and nothing else: every change to the rows is a function in
 * `RosterRules.kt`, called here before an API call (the optimistic update) or after it (the
 * rollback). [api] is the interface, so a test passes a fake that `delay`s in virtual time; [io] is
 * the dispatcher the blocking `HttpRosterApi` runs on, so a test passes its test dispatcher.
 */
class RosterViewModel(
    private val api: RosterApi,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** The one running load. Cancelled and replaced on every [load], so Retry never races itself. */
    private var loadJob: Job? = null

    init {
        load()
    }

    /** Spec items 1 and 5: load the week. Also the Retry button. */
    fun load() {
        val offline = _state.value.simulateOffline
        loadJob?.cancel()
        _state.update { it.copy(list = RosterList.Loading) }
        loadJob = viewModelScope.launch {
            val result = withContext(io) { api.shifts(THIS_WEEK, offline) }
            _state.update { it.copy(list = result.toRosterList()) }
        }
    }

    /** Spec item 4. Read at the moment of each tap, not when the call runs. */
    fun onSimulateOffline(on: Boolean) {
        _state.update { it.copy(simulateOffline = on) }
    }

    /** Spec item 2: "Request swap" opens the inline field on that row. */
    fun startSwap(id: String) = updateRows { it.startEditing(id) }

    fun onColleagueChanged(id: String, name: String) = updateRows { it.editColleague(id, name) }

    /**
     * Spec item 3: "Send". The row's state is the guard: only a row with the field open and a name
     * in it is sent. A row that is already "Swap requested" returns here at once, so a second tap
     * while the first call is in flight makes no second call. No flag is needed for that.
     */
    fun send(id: String) {
        val row = rowsNow().firstOrNull { it.shift.id == id } ?: return
        val editing = row.swap as? SwapState.Editing ?: return
        val colleague = editing.colleague.trim()
        if (colleague.isEmpty()) return
        val offline = _state.value.simulateOffline

        updateRows { it.markRequested(id) }
        viewModelScope.launch {
            val result = withContext(io) { api.requestSwap(id, SwapRequest(colleague), offline) }
            val message = result.rollbackMessage() ?: return@launch
            updateRows { it.rollback(id, message) }
        }
    }

    private fun rowsNow(): List<ShiftRow> = (_state.value.list as? RosterList.Ready)?.rows.orEmpty()

    /** Applies a rule to the rows when the list is ready; does nothing while it loads or has failed. */
    private fun updateRows(transform: (List<ShiftRow>) -> List<ShiftRow>) {
        _state.update { s ->
            val list = s.list
            if (list is RosterList.Ready) s.copy(list = RosterList.Ready(transform(list.rows))) else s
        }
    }

    companion object {
        fun factory(api: RosterApi) = viewModelFactory {
            initializer { RosterViewModel(api) }
        }
    }
}
