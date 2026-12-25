package dev.aliziwa.dispatchfeed

import java.time.Instant

/**
 * One event on the feed. The server sends it as one WebSocket text message:
 * `{"id":7,"text":"Job J-43 assigned to van 7","at":"2026-12-24T10:00:00Z"}`.
 */
data class DispatchEvent(val id: Int, val text: String, val at: Instant)

/** What the status line says about the connection. */
sealed interface ConnectionStatus {
    /** The socket is being opened. */
    data object Connecting : ConnectionStatus

    /** The socket is open and messages can arrive. */
    data object Connected : ConnectionStatus

    /** The socket closed or failed and nothing is being done about it. */
    data object Lost : ConnectionStatus
}
