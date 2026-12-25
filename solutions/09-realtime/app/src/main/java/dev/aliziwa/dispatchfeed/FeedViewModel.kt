package dev.aliziwa.dispatchfeed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/** Everything the one screen shows. */
data class UiState(
    val status: ConnectionStatus = ConnectionStatus.Connecting,
    /** Newest first. A new list on every event; no list is ever changed after it is in a state. */
    val events: List<DispatchEvent> = emptyList(),
    /** The `at` of the newest event. Null until the first event. */
    val lastEventAt: Instant? = null,
)

/**
 * One screen: a live feed of dispatch events over a WebSocket, with a status line and the time of
 * the last event.
 *
 * The ViewModel runs one loop for as long as it lives: connect, serve the connection until it
 * ends, wait (1, 2, 4, 8, 16, 30 seconds, counting failures in a row), connect again. Every
 * event from the socket is handled here, on the main thread, by the collector of the socket's
 * flow. Nothing else writes `_state`.
 *
 * A connection ends when the server closes it, when it fails, or when nothing at all has arrived
 * for [SILENCE_LIMIT_MS] (the watchdog). The server's `ping` is answered with `pong`.
 */
class FeedViewModel(private val socket: DispatchSocket) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** The one connection loop. Replaced by [reconnectNow]; cancelled with the ViewModel. */
    private var loop: Job? = null

    init {
        start()
    }

    /** The "Reconnect now" button: drop the connection or the wait, connect at once, backoff reset. */
    fun reconnectNow() {
        start()
    }

    private fun start() {
        loop?.cancel()
        loop = viewModelScope.launch { connectForever() }
    }

    private suspend fun connectForever() {
        var failures = 0
        while (true) {
            _state.update { it.copy(status = ConnectionStatus.Connecting) }
            val opened = serveOneConnection()
            if (opened) failures = 0
            waitBeforeReconnect(backoffMs(failures))
            failures++
        }
    }

    /**
     * Collects one connection until it ends. Returns true if the socket opened.
     *
     * Two children of one scope: the collector, and the watchdog loop in the scope body. Every
     * event, of any kind, is one beat on [heartbeat]. The watchdog waits for the next beat for at
     * most [SILENCE_LIMIT_MS]; when none comes it marks the connection lost and cancels the
     * collector, which closes the socket. When the collector ends on its own (the server closed
     * or failed) it closes the channel and the watchdog loop ends too.
     */
    private suspend fun serveOneConnection(): Boolean = coroutineScope {
        var opened = false
        val heartbeat = Channel<Unit>(Channel.CONFLATED)
        val collector = launch {
            try {
                socket.connect().collect { event ->
                    heartbeat.send(Unit)
                    when (event) {
                        SocketEvent.Open -> {
                            opened = true
                            _state.update { it.copy(status = ConnectionStatus.Connected) }
                        }
                        is SocketEvent.Message -> onText(event.text)
                        is SocketEvent.Closed -> Unit
                        is SocketEvent.Failed -> Unit
                    }
                }
            } finally {
                heartbeat.close()
            }
        }
        while (true) {
            val beat = withTimeoutOrNull(SILENCE_LIMIT_MS) { heartbeat.receiveCatching() }
            if (beat == null) {
                _state.update { it.copy(status = ConnectionStatus.Lost) }
                collector.cancel()
                break
            }
            if (beat.isClosed) break
        }
        opened
    }

    private fun onText(text: String) {
        if (text == PING) {
            socket.send(PONG)
            return
        }
        val event = parseEvent(text) ?: return
        _state.update { it.copy(events = (listOf(event) + it.events).take(MAX_EVENTS), lastEventAt = event.at) }
    }

    /** Counts down on the status line, one second at a time, then returns. */
    private suspend fun waitBeforeReconnect(waitMs: Long) {
        var left = waitMs / 1_000
        while (left > 0) {
            _state.update { it.copy(status = ConnectionStatus.Reconnecting(left)) }
            delay(1_000)
            left--
        }
    }

    companion object {
        /** No message of any kind for this long means the connection is dead. */
        const val SILENCE_LIMIT_MS = 10_000L

        /** How many events the screen keeps. */
        const val MAX_EVENTS = 50

        const val PING = "ping"
        const val PONG = "pong"

        fun factory(socket: DispatchSocket) = viewModelFactory {
            initializer { FeedViewModel(socket) }
        }
    }
}
