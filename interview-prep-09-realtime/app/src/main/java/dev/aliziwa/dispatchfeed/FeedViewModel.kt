package dev.aliziwa.dispatchfeed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.time.Instant

/** Everything the one screen shows. */
data class UiState(
    val status: ConnectionStatus = ConnectionStatus.Connecting,
    /** Newest first. */
    val events: List<DispatchEvent> = emptyList(),
    /** The `at` of the newest event. Null until the first event. */
    val lastEventAt: Instant? = null,
)

/**
 * One screen: a live feed of dispatch events over a WebSocket, with a status line and the time of
 * the last event. The ViewModel opens the socket when it is created. The "Reconnect" button opens
 * another one.
 */
class FeedViewModel(
    private val client: OkHttpClient,
    private val url: HttpUrl,
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Newest first. `UiState.events` points at this same list. */
    private val events = mutableListOf<DispatchEvent>()

    private var webSocket: WebSocket? = null

    /** OkHttp calls these on its own threads, never on the main thread. */
    private val listener = object : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            _state.update { it.copy(status = ConnectionStatus.Connected) }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val event = parseEvent(text) ?: return
            events.add(0, event)
            _state.update { it.copy(events = events, lastEventAt = event.at) }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            // The server said it will close. Answer so the close handshake completes.
            webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            _state.update { it.copy(status = ConnectionStatus.Lost) }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            _state.update { it.copy(status = ConnectionStatus.Lost) }
        }
    }

    init {
        connect()
    }

    /** The "Reconnect" button. */
    fun reconnect() {
        connect()
    }

    private fun connect() {
        _state.update { it.copy(status = ConnectionStatus.Connecting) }
        webSocket = client.newWebSocket(Request.Builder().url(url).build(), listener)
    }

    override fun onCleared() {
        webSocket?.cancel()
    }

    companion object {
        fun factory(client: OkHttpClient, url: HttpUrl) = viewModelFactory {
            initializer { FeedViewModel(client, url) }
        }
    }
}
