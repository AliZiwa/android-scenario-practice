package dev.aliziwa.morning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the one screen shows. Each section stands on its own. */
data class UiState(
    val profile: Section<Profile> = Section.Loading,
    val jobs: Section<List<Job>> = Section.Loading,
    val weather: Section<Weather> = Section.Loading,
    /** The "Simulate weather outage" switch. Sent to the service as a header on the next load. */
    val simulateWeatherDown: Boolean = false,
)

/**
 * One screen: a technician's morning board. Three sections (who is working, today's jobs, the
 * weather) come from three endpoints of the board service. The board loads once when the
 * ViewModel is created and again on every tap of Refresh.
 *
 * One load is one coroutine `Job` in [viewModelScope] with three children, one per section. The
 * children start together, each writes its own section when its answer arrives, and a failed
 * answer is a value ([ApiResult]) that becomes a [Section.Failed], so no child ever throws and no
 * child ever cancels another. A new load cancels the old one first, and clearing the ViewModel
 * cancels whatever is running.
 */
class BoardViewModel(
    private val api: BoardApi,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /**
     * The one running load. Cancelled and replaced on every [refresh]. Written out in full because
     * this package already has a [Job] (a technician's job), and an import would shadow it.
     */
    private var loadJob: kotlinx.coroutines.Job? = null

    init {
        refresh()
    }

    fun onSimulateWeatherDown(on: Boolean) {
        _state.update { it.copy(simulateWeatherDown = on) }
    }

    /**
     * Fix 3. A tap always means "load again". Whatever was in flight is cancelled first, so its
     * answers never reach the screen, and there is never more than one load running.
     */
    fun refresh() {
        val simulate = _state.value.simulateWeatherDown
        loadJob?.cancel()
        loadJob = viewModelScope.launch { load(simulate) }
    }

    /**
     * Fix 1 and fix 2. `coroutineScope` makes the three `launch` blocks children of this call: they
     * start together, the call returns when the last one is done, and cancelling the call cancels
     * all three. Each child runs its blocking HTTP call on [io] and then writes its own section.
     * Nothing here throws on a bad answer, so the three children never cancel each other.
     */
    private suspend fun load(simulate: Boolean) {
        _state.update { it.copy(profile = Section.Loading, jobs = Section.Loading, weather = Section.Loading) }
        coroutineScope {
            launch {
                val result = withContext(io) { api.profile() }
                _state.update { it.copy(profile = result.toSection()) }
            }
            launch {
                val result = withContext(io) { api.jobsToday() }
                _state.update { it.copy(jobs = result.toSection()) }
            }
            launch {
                val result = withContext(io) { api.weather(simulate) }
                _state.update { it.copy(weather = result.toSection()) }
            }
        }
    }

    companion object {
        fun factory(api: BoardApi) = viewModelFactory { initializer { BoardViewModel(api) } }
    }
}
