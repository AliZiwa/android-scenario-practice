package dev.aliziwa.dispatchfeed

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.time.Instant

/**
 * Tests for [FeedViewModel]. Two things are under the test's control, and nothing else moves:
 *
 *  - The socket: [FakeSocket], written here. Every `connect()` is a new connection with its own
 *    channel; the test pushes `Open`, messages, a close or a failure into the newest one, and
 *    reads what the ViewModel sent back. No OkHttp, no network.
 *  - Coroutine time: one `StandardTestDispatcher` as `Dispatchers.Main`, so `viewModelScope` runs
 *    on the test thread. `runCurrent()` runs what is due now; `advanceTimeBy(n)` moves the clock.
 *
 * Two rules that are special to this ViewModel:
 *
 *  1. Never call `advanceUntilIdle()`. The watchdog always has a timer armed, and after it fires
 *     the reconnect loop arms the next one, so "idle" never comes. Use `advanceTimeBy` and
 *     `runCurrent`, and say what time it is with `currentTime`.
 *  2. Every test ends by clearing the ViewModel (see [feedTest]). That cancels the loop, as the
 *     framework does when the screen goes away, and leaves no timer behind for `runTest` to wait on.
 *
 * The whole file runs in well under a second. No test waits for real time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule(StandardTestDispatcher())

    /** One connection per `connect()`. The test drives the newest one. */
    private class FakeSocket : DispatchSocket {
        private class Connection(val channel: Channel<SocketEvent>) {
            /** Set when the collector stops: the ViewModel cancelled it, or the channel was closed. */
            var ended = false
        }

        private val connections = mutableListOf<Connection>()
        val sent = mutableListOf<String>()

        val connectCount: Int get() = connections.size

        /** True once the ViewModel stopped collecting the newest connection. */
        val currentEnded: Boolean get() = connections.last().ended

        private val current: Channel<SocketEvent> get() = connections.last().channel

        override fun connect(): Flow<SocketEvent> {
            val connection = Connection(Channel(Channel.UNLIMITED))
            connections += connection
            return connection.channel.consumeAsFlow().onCompletion { connection.ended = true }
        }

        override fun send(text: String): Boolean {
            sent += text
            return true
        }

        fun open() {
            current.trySend(SocketEvent.Open)
        }

        fun message(text: String) {
            current.trySend(SocketEvent.Message(text))
        }

        fun close(code: Int, reason: String) {
            current.trySend(SocketEvent.Closed(code, reason))
            current.close()
        }

        fun fail() {
            current.trySend(SocketEvent.Failed(IOException("connection refused")))
            current.close()
        }
    }

    /**
     * Builds the ViewModel through a [ViewModelStore], runs the first `connect()`, runs the test
     * body, then clears the store so the loop is cancelled the way the framework cancels it.
     */
    private fun feedTest(body: suspend TestScope.(FeedViewModel, FakeSocket) -> Unit) = runTest {
        val socket = FakeSocket()
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { FeedViewModel(socket) } }
        val viewModel = ViewModelProvider(store, factory)[FeedViewModel::class.java]
        runCurrent()
        try {
            body(viewModel, socket)
        } finally {
            store.clear()
        }
    }

    /** Moves the clock by [ms] and runs everything that is due at the new time. */
    private fun TestScope.advance(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private fun event(id: Int, text: String, at: String = "2026-12-24T10:00:0${id}Z") =
        """{"id":$id,"text":"$text","at":"$at"}"""

    private val FeedViewModel.status get() = state.value.status
    private val FeedViewModel.eventIds get() = state.value.events.map { it.id }

    // Fix 1: reconnect with exponential backoff.

    @Test
    fun `after a failure the app reconnects, and the waits grow 1, 2, 4 seconds`() = feedTest { viewModel, socket ->
        assertEquals(1, socket.connectCount)

        socket.fail()
        runCurrent()
        assertEquals(ConnectionStatus.Reconnecting(1), viewModel.status)
        advance(1_000)
        assertEquals(2, socket.connectCount)
        assertEquals(1_000L, currentTime)

        socket.fail()
        runCurrent()
        assertEquals(ConnectionStatus.Reconnecting(2), viewModel.status)
        advance(1_000)
        assertEquals(ConnectionStatus.Reconnecting(1), viewModel.status)
        assertEquals(2, socket.connectCount)
        advance(1_000)
        assertEquals(3, socket.connectCount)
        assertEquals(3_000L, currentTime)

        socket.fail()
        runCurrent()
        assertEquals(ConnectionStatus.Reconnecting(4), viewModel.status)
        advance(3_000)
        assertEquals(3, socket.connectCount)
        assertEquals(ConnectionStatus.Reconnecting(1), viewModel.status)
        advance(1_000)
        assertEquals(4, socket.connectCount)
        assertEquals(ConnectionStatus.Connecting, viewModel.status)
        assertEquals(7_000L, currentTime)
    }

    @Test
    fun `a connection that opened resets the backoff`() = feedTest { viewModel, socket ->
        socket.fail()
        advance(1_000)
        socket.fail()
        advance(2_000)
        assertEquals(3, socket.connectCount)

        socket.open()
        runCurrent()
        assertEquals(ConnectionStatus.Connected, viewModel.status)
        socket.close(1012, "service restart")
        runCurrent()

        // Without the reset this would be Reconnecting(4).
        assertEquals(ConnectionStatus.Reconnecting(1), viewModel.status)
        advance(1_000)
        assertEquals(4, socket.connectCount)
        assertEquals(4_000L, currentTime)
    }

    @Test
    fun `reconnect now drops the wait and connects at once`() = feedTest { viewModel, socket ->
        socket.fail()
        advance(1_000)
        socket.fail()
        runCurrent()
        assertEquals(ConnectionStatus.Reconnecting(2), viewModel.status)

        viewModel.reconnectNow()
        runCurrent()

        assertEquals(3, socket.connectCount)
        assertEquals(ConnectionStatus.Connecting, viewModel.status)
        assertEquals(1_000L, currentTime)
        // The cancelled wait does not connect again later.
        advance(5_000)
        assertEquals(3, socket.connectCount)
    }

    @Test
    fun `clearing the ViewModel closes the socket and stops the loop`() = runTest {
        val socket = FakeSocket()
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { FeedViewModel(socket) } }
        ViewModelProvider(store, factory)[FeedViewModel::class.java]
        runCurrent()
        socket.open()
        runCurrent()
        assertFalse(socket.currentEnded)

        store.clear()
        runCurrent()

        assertTrue(socket.currentEnded)
        advance(60_000)
        assertEquals(1, socket.connectCount)
    }

    // Fix 2: events cross the thread boundary through the flow and land in order.

    @Test
    fun `events appear newest first, in the order they arrived`() = feedTest { viewModel, socket ->
        socket.open()
        socket.message(event(1, "Job J-43 assigned to van 7"))
        socket.message(event(2, "Job J-44 completed"))
        socket.message(event(3, "Van 3 left the depot"))
        runCurrent()

        assertEquals(listOf(3, 2, 1), viewModel.eventIds)
        assertEquals(Instant.parse("2026-12-24T10:00:03Z"), viewModel.state.value.lastEventAt)
        assertEquals(ConnectionStatus.Connected, viewModel.status)
    }

    @Test
    fun `events after a reconnect continue the same list`() = feedTest { viewModel, socket ->
        socket.open()
        socket.message(event(1, "Job J-43 assigned to van 7"))
        socket.message(event(2, "Job J-44 completed"))
        socket.close(1012, "service restart")
        advance(1_000)
        assertEquals(2, socket.connectCount)

        socket.open()
        socket.message(event(3, "Van 3 left the depot"))
        runCurrent()

        assertEquals(listOf(3, 2, 1), viewModel.eventIds)
        assertEquals(ConnectionStatus.Connected, viewModel.status)
    }

    @Test
    fun `an earlier state is not changed by a later event`() = feedTest { viewModel, socket ->
        socket.open()
        socket.message(event(1, "Job J-43 assigned to van 7"))
        runCurrent()
        val afterFirst = viewModel.state.value

        socket.message(event(2, "Job J-44 completed"))
        runCurrent()

        // The exercise shared one MutableList between every state, so afterFirst would now hold two.
        assertEquals(listOf(1), afterFirst.events.map { it.id })
        assertEquals(listOf(2, 1), viewModel.eventIds)
    }

    @Test
    fun `the screen keeps the newest 50 events`() = feedTest { viewModel, socket ->
        socket.open()
        repeat(60) { socket.message(event(it, "Job J-$it completed", at = "2026-12-24T10:00:00Z")) }
        runCurrent()

        assertEquals(50, viewModel.eventIds.size)
        assertEquals(59, viewModel.eventIds.first())
        assertEquals(10, viewModel.eventIds.last())
    }

    // Fix 3: heartbeat and the silence watchdog.

    @Test
    fun `a ping is answered with pong and is not shown as an event`() = feedTest { viewModel, socket ->
        socket.open()
        socket.message("ping")
        runCurrent()

        assertEquals(listOf("pong"), socket.sent)
        assertEquals(emptyList<Int>(), viewModel.eventIds)
        assertEquals(ConnectionStatus.Connected, viewModel.status)
    }

    @Test
    fun `ten seconds without any message shows connection lost, drops the socket and reconnects`() = feedTest { viewModel, socket ->
        val states = mutableListOf<UiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }
        socket.open()
        socket.message(event(1, "Job J-43 assigned to van 7"))
        runCurrent()

        advanceTimeBy(10_000)
        assertEquals(ConnectionStatus.Connected, viewModel.status)
        assertFalse(socket.currentEnded)

        runCurrent()
        assertTrue(states.any { it.status == ConnectionStatus.Lost })
        assertTrue(socket.currentEnded)
        assertEquals(ConnectionStatus.Reconnecting(1), viewModel.status)
        assertEquals(listOf(1), viewModel.eventIds)

        advance(1_000)
        assertEquals(2, socket.connectCount)
        assertEquals(11_000L, currentTime)
    }

    @Test
    fun `any message within ten seconds restarts the watchdog`() = feedTest { viewModel, socket ->
        socket.open()
        runCurrent()

        advance(9_000)
        socket.message("ping")
        runCurrent()
        advance(9_000)

        // 18 s since Open, 9 s since the ping: still connected.
        assertEquals(ConnectionStatus.Connected, viewModel.status)
        assertEquals(1, socket.connectCount)
        assertFalse(socket.currentEnded)

        // 10 s since the ping: dropped.
        advance(1_000)
        assertTrue(socket.currentEnded)
        assertEquals(ConnectionStatus.Reconnecting(1), viewModel.status)
        assertEquals(19_000L, currentTime)
    }
}
