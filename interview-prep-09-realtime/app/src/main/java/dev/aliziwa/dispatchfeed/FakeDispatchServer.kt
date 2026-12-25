package dev.aliziwa.dispatchfeed

import okhttp3.HttpUrl
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Stands in for the dispatch service. It is a MockWebServer (a small HTTP server from the OkHttp
 * project) that runs inside the app process and speaks WebSocket on `/feed`. An OkHttp
 * interceptor cannot fake a WebSocket, which is why this fake is a real server on `localhost`.
 * Not part of the exercise. Do not change it.
 *
 * Behaviour, for each connection in the order the app opens them:
 *
 *  - Every connection: one event every 2 seconds, as a JSON text message. Every 15 seconds the
 *    server sends the plain text `ping` and expects the plain text `pong` back within 3 seconds.
 *    If no `pong` arrives it closes the socket with code 1011 "no pong".
 *  - Connection 1: after 5 events it closes the socket with code 1012 "service restart".
 *  - Connection 3: after 3 events it goes silent for 20 seconds (no events, no pings, no close),
 *    then carries on. This is what a dead network path looks like from the client.
 *
 * Event ids count up across connections, so you can see where a connection ended.
 */
object FakeDispatchServer {

    private const val EVENT_EVERY_S = 2
    private const val PING_EVERY_S = 15
    private const val PONG_WITHIN_MS = 3_000L
    private const val RESTART_AFTER_EVENTS = 5
    private const val STALL_CONNECTION = 3
    private const val STALL_AFTER_EVENTS = 3
    private const val STALL_SECONDS = 20

    private val TEXTS = listOf(
        "Job J-{n} assigned to van 7",
        "Job J-{n} completed",
        "Van 3 left the depot",
        "Job J-{n} rescheduled to 14:00",
        "Van 7 arrived at Green Valley Dairy",
    )

    private val connections = AtomicInteger()
    private val nextId = AtomicInteger()

    /** The WebSocket URL. The server starts on the first read, on a background thread. */
    val url: HttpUrl by lazy { start() }

    private fun start(): HttpUrl {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.path == "/feed") {
                    MockResponse().withWebSocketUpgrade(FeedConnection(connections.incrementAndGet()))
                } else {
                    MockResponse().setResponseCode(404)
                }
        }
        // Binding a socket is network work; Android does not allow it on the main thread.
        thread(name = "fake-dispatch-server") { server.start() }.join()
        return server.url("/feed")
    }

    /** The server side of one WebSocket. Runs its own loop on its own thread. */
    private class FeedConnection(private val number: Int) : WebSocketListener() {

        private val open = AtomicBoolean(true)
        private val pongs = AtomicInteger()

        override fun onOpen(webSocket: WebSocket, response: Response) {
            thread(name = "fake-dispatch-feed-$number") { serve(webSocket) }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (text == "pong") pongs.incrementAndGet()
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            open.set(false)
            webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            open.set(false)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            open.set(false)
        }

        private fun serve(webSocket: WebSocket) {
            var seconds = 0
            var events = 0
            var stalled = 0
            while (open.get()) {
                Thread.sleep(1_000)
                seconds++
                if (number == STALL_CONNECTION && events == STALL_AFTER_EVENTS && stalled < STALL_SECONDS) {
                    stalled++
                    continue
                }
                if (seconds % PING_EVERY_S == 0) {
                    val before = pongs.get()
                    webSocket.send("ping")
                    Thread.sleep(PONG_WITHIN_MS)
                    if (pongs.get() == before) {
                        webSocket.close(1011, "no pong")
                        return
                    }
                }
                if (seconds % EVENT_EVERY_S == 0) {
                    events++
                    webSocket.send(eventJson(nextId.incrementAndGet()))
                    if (number == 1 && events == RESTART_AFTER_EVENTS) {
                        webSocket.close(1012, "service restart")
                        return
                    }
                }
            }
        }

        private fun eventJson(id: Int): String {
            val text = TEXTS[id % TEXTS.size].replace("{n}", (40 + id).toString())
            return """{"id":$id,"text":"$text","at":"${Instant.now()}"}"""
        }
    }
}
