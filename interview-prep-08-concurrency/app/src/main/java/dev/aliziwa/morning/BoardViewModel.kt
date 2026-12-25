package dev.aliziwa.morning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the one screen shows. */
data class UiState(
    /** True from the start of a load until all three answers are in. */
    val loading: Boolean = false,
    val profile: Profile? = null,
    val jobs: List<Job> = emptyList(),
    val weather: Weather? = null,
    /** Set when one of the three calls failed. The three sections are cleared at the same time. */
    val error: String? = null,
    /** The "Simulate weather outage" switch. Sent to the service as a header on the next load. */
    val simulateWeatherDown: Boolean = false,
)

/**
 * One screen: a technician's morning board. Three sections (who is working, today's jobs, the
 * weather) come from three endpoints of the board service. The board loads once when the
 * ViewModel is created and again on every tap of Refresh.
 *
 * The service comes in through the constructor as a [BoardApi], and the dispatcher for blocking
 * calls as [io], so a test can pass a fake and a test dispatcher.
 */
class BoardViewModel(
    private val api: BoardApi,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** True while a load runs, so a second tap on Refresh does not start a second load. */
    private var inFlight = false

    init {
        refresh()
    }

    fun onSimulateWeatherDown(on: Boolean) {
        _state.update { it.copy(simulateWeatherDown = on) }
    }

    /**
     * Runs on a global scope so a load that is already running is not thrown away when the screen
     * goes away, and on [io] from the start so nothing heavy touches the main thread.
     */
    @OptIn(DelicateCoroutinesApi::class)
    fun refresh() {
        GlobalScope.launch(io) {
            if (inFlight) return@launch
            inFlight = true
            load()
            inFlight = false
        }
    }

    /** Fetches the three sections and puts them on screen together. */
    private suspend fun load() {
        val simulate = _state.value.simulateWeatherDown
        _state.update { it.copy(loading = true, error = null) }
        try {
            val (profile, jobs, weather) = withContext(io) {
                val profile = api.profile().orThrow()
                val jobs = api.jobsToday().orThrow()
                val weather = api.weather(simulate).orThrow()
                Triple(profile, jobs, weather)
            }
            _state.update { it.copy(loading = false, profile = profile, jobs = jobs, weather = weather) }
        } catch (e: BoardException) {
            _state.update {
                it.copy(loading = false, profile = null, jobs = emptyList(), weather = null, error = e.message)
            }
        }
    }

    companion object {
        fun factory(api: BoardApi) = viewModelFactory { initializer { BoardViewModel(api) } }
    }
}

/** Thrown when an endpoint does not answer `200`. Caught in `BoardViewModel.load`. */
class BoardException(message: String) : RuntimeException(message)

/** Unwraps a result or throws, so the three calls can be written one under the other. */
fun <T> ApiResult<T>.orThrow(): T = when (this) {
    is ApiResult.Ok -> value
    is ApiResult.ServerError -> throw BoardException("Service error $code")
    ApiResult.NoConnection -> throw BoardException("No connection")
}
