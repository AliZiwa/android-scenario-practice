package dev.aliziwa.parceltrack

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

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
 * the status refreshes every 30 seconds.
 */
class TrackingViewModel : ViewModel() {

    // The carrier is faked inside the app, so this URL is never reached.
    private val api = TrackingApi(
        baseUrl = "https://carrier.example/".toHttpUrl(),
        http = OkHttpClient.Builder().addInterceptor(FakeCarrier()).build(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var lastUpdatedMillis = 0L

    fun onNumberChanged(text: String) {
        _state.update { it.copy(number = text.trim().uppercase()) }
    }

    fun track() {
        val number = _state.value.number
        viewModelScope.launch {
            load(number)
            while (true) {
                delay(REFRESH_EVERY_MS)
                load(number)
            }
        }
    }

    private suspend fun load(number: String) {
        _state.update { it.copy(loading = true, error = null) }
        val result = withContext(Dispatchers.IO) { api.fetch(number) }
        when (result) {
            is FetchResult.Found -> {
                lastUpdatedMillis = System.currentTimeMillis()
                _state.update { it.copy(loading = false, parcel = result.parcel, updatedAgo = ageText()) }
            }
            FetchResult.NotFound -> _state.update {
                it.copy(loading = false, parcel = null, updatedAgo = null, error = "No parcel with that number")
            }
            is FetchResult.ServerError -> _state.update {
                it.copy(loading = false, error = "Carrier error ${result.code}. " + staleNote())
            }
            FetchResult.NoConnection -> _state.update {
                it.copy(loading = false, error = "No connection. " + staleNote())
            }
        }
    }

    private fun staleNote(): String =
        if (_state.value.parcel == null) "" else "Showing status from ${ageText()}."

    private fun ageText(): String {
        val minutes = (System.currentTimeMillis() - lastUpdatedMillis) / 60_000
        return if (minutes == 0L) "just now" else "$minutes minutes ago"
    }

    private companion object {
        const val REFRESH_EVERY_MS = 30_000L
    }
}
