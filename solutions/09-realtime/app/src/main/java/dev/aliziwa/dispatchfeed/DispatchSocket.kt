package dev.aliziwa.dispatchfeed

import kotlinx.coroutines.flow.Flow

/**
 * What the socket tells the ViewModel. One connection is one `Flow<SocketEvent>`: [Open] first,
 * then any number of [Message], then exactly one [Closed] or [Failed], and then the flow completes.
 */
sealed interface SocketEvent {
    data object Open : SocketEvent
    data class Message(val text: String) : SocketEvent
    data class Closed(val code: Int, val reason: String) : SocketEvent
    data class Failed(val error: Throwable) : SocketEvent
}

/**
 * The boundary between the ViewModel and the network. The ViewModel never sees OkHttp. The real
 * implementation is [OkHttpDispatchSocket]; the tests use a fake that emits whatever they want.
 */
interface DispatchSocket {

    /**
     * Opens a connection and returns its events. Nothing happens until the flow is collected.
     * Cancelling the collection closes the socket. Each call opens a new connection.
     */
    fun connect(): Flow<SocketEvent>

    /** Sends a text message on the connection that is open now. Returns false if there is none. */
    fun send(text: String): Boolean
}
