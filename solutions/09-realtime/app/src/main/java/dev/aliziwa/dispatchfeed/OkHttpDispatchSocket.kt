package dev.aliziwa.dispatchfeed

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * [DispatchSocket] on OkHttp's WebSocket client.
 *
 * OkHttp calls the [WebSocketListener] on its own threads. The listener does one thing with every
 * callback: it puts a [SocketEvent] into the flow's channel with `trySend`. It never touches state.
 * The collector (the ViewModel, on the main thread) is the only place the events are acted on.
 * That is the thread boundary of this app, and it is one line wide.
 */
class OkHttpDispatchSocket(
    private val client: OkHttpClient,
    private val url: HttpUrl,
) : DispatchSocket {

    /** The socket of the connection that is open now, for [send]. Written from OkHttp threads. */
    @Volatile
    private var current: WebSocket? = null

    override fun connect(): Flow<SocketEvent> = callbackFlow {
        val listener = object : WebSocketListener() {

            override fun onOpen(webSocket: WebSocket, response: Response) {
                current = webSocket
                trySend(SocketEvent.Open)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                trySend(SocketEvent.Message(text))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                // The server sent a close frame. Answer it so the handshake completes and
                // onClosed is called with the server's code and reason.
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                forget(webSocket)
                trySend(SocketEvent.Closed(code, reason))
                close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                forget(webSocket)
                trySend(SocketEvent.Failed(t))
                close()
            }
        }

        val webSocket = client.newWebSocket(Request.Builder().url(url).build(), listener)

        // Runs when the collector stops: the ViewModel dropped the connection or was cleared.
        // cancel() releases the socket now. close(1000) would start a handshake and wait up to
        // 60 seconds for a peer that may be dead.
        awaitClose {
            forget(webSocket)
            webSocket.cancel()
        }
    }.buffer(Channel.UNLIMITED) // never drop a message because the collector is busy

    override fun send(text: String): Boolean = current?.send(text) ?: false

    /** Clears [current] only if it is still this socket. A newer connection may have replaced it. */
    private fun forget(webSocket: WebSocket) {
        if (current === webSocket) current = null
    }
}
