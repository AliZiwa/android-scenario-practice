package dev.aliziwa.dispatchfeed

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Tests for [OkHttpDispatchSocket] against MockWebServer acting as a WebSocket server
 * (`withWebSocketUpgrade`). These are the only tests in the folder that run in real time: a real
 * socket is opened on localhost, so `runBlocking` and a real `withTimeout(5_000)` are used, not
 * `runTest` (inside `runTest`, `withTimeout` counts virtual time and would fire at once). Each test
 * takes a few milliseconds. Everything above the socket is tested in virtual time in
 * `FeedViewModelTest`.
 */
class OkHttpDispatchSocketTest {

    private val server = MockWebServer()
    private val client = OkHttpClient()

    @Before
    fun start() {
        server.start()
    }

    @After
    fun stop() {
        server.shutdown()
    }

    private fun socket() = OkHttpDispatchSocket(client, server.url("/feed"))

    /** The server side of the next connection: what it does on open and on each message. */
    private fun serverThat(whenOpen: (WebSocket) -> Unit = {}, whenMessage: (WebSocket, String) -> Unit = { _, _ -> }) {
        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) = whenOpen(webSocket)
                override fun onMessage(webSocket: WebSocket, text: String) = whenMessage(webSocket, text)
            }),
        )
    }

    @Test
    fun `open and then a message arrive, in that order`() = runBlocking {
        val json = """{"id":1,"text":"Job J-43 assigned to van 7","at":"2026-12-24T10:00:00Z"}"""
        serverThat(whenOpen = { it.send(json) })

        val events = withTimeout(5_000) { socket().connect().take(2).toList() }

        assertEquals(listOf(SocketEvent.Open, SocketEvent.Message(json)), events)
    }

    @Test
    fun `a close from the server ends the flow with its code and reason`() = runBlocking {
        serverThat(whenOpen = { it.close(1012, "service restart") })

        val events = withTimeout(5_000) { socket().connect().toList() }

        assertEquals(listOf(SocketEvent.Open, SocketEvent.Closed(1012, "service restart")), events)
    }

    @Test
    fun `send reaches the server on the open connection`() = runBlocking {
        serverThat(whenMessage = { webSocket, text -> webSocket.send("echo:$text") })
        val socket = socket()

        val echo = withTimeout(5_000) {
            socket.connect()
                .onEach { if (it == SocketEvent.Open) socket.send("pong") }
                .first { it is SocketEvent.Message }
        }

        assertEquals(SocketEvent.Message("echo:pong"), echo)
    }
}
