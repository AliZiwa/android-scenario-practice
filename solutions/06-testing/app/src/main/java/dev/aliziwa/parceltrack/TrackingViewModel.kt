package dev.aliziwa.parceltrack

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant

/** Everything the one screen shows. */
data class UiState(
    val number: String = "PT-1001",
    val loading: Boolean = false,
    val parcel: Parcel? = null,
    /** "just now", "3 minutes ago". Null until the first successful fetch. */
    val updatedAgo: String? = null,
    val error: String? = null,
)

/**
 * One screen: type a tracking number, tap Track, see the status. After the first successful fetch
 * the status refreshes on every tick of [refreshTicks] (every 30 seconds in the app).
 *
 * Everything the ViewModel depends on comes in through the constructor, with the real thing as the
 * default. A test passes its own: an [api] pointed at MockWebServer, a test dispatcher as [io], a
 * fixed or mutable [clock], and a `MutableSharedFlow` as [refreshTicks] so the test decides when a
 * refresh happens.
 */
class TrackingViewModel(
    private val api: TrackingApi,
    private val clock: Clock = Clock.systemUTC(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val refreshTicks: Flow<Unit> = everyThirtySeconds(),
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** When the parcel on screen was last fetched. Null until the first success. */
    private var updatedAt: Instant? = null

    /** The one running refresh loop. Cancelled and replaced on every [track]. */
    private var refreshJob: Job? = null

    fun onNumberChanged(text: String) {
        _state.update { it.copy(number = text.trim().uppercase()) }
    }

    fun track() {
        val number = _state.value.number
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            load(number)
            refreshTicks.collect { load(number) }
        }
    }

    private suspend fun load(number: String) {
        _state.update { it.copy(loading = true, error = null) }
        when (val result = withContext(io) { api.fetch(number) }) {
            is FetchResult.Found -> {
                val now = clock.instant()
                updatedAt = now
                _state.update { it.copy(loading = false, parcel = result.parcel, updatedAgo = ageText(now, now)) }
            }
            FetchResult.NotFound -> {
                updatedAt = null
                _state.update {
                    it.copy(loading = false, parcel = null, updatedAgo = null, error = "No parcel with that number")
                }
            }
            is FetchResult.ServerError -> fail("Carrier error ${result.code}.")
            FetchResult.NoConnection -> fail("No connection.")
        }
    }

    /** A failed fetch keeps the parcel on screen and says how old it is. */
    private fun fail(message: String) {
        val since = updatedAt
        val note = if (since == null) "" else " Showing status from ${ageText(since, clock.instant())}."
        _state.update { it.copy(loading = false, error = message + note) }
    }

    companion object {
        const val REFRESH_EVERY_MS = 30_000L

        /** The app's ticker. Tests inject a `MutableSharedFlow<Unit>` instead. */
        fun everyThirtySeconds(): Flow<Unit> = flow {
            while (true) {
                delay(REFRESH_EVERY_MS)
                emit(Unit)
            }
        }

        fun factory(api: TrackingApi) = viewModelFactory {
            initializer { TrackingViewModel(api) }
        }
    }
}
