package dev.aliziwa.parceltrack

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Duration

/**
 * Tests for [TrackingViewModel]. Four things are under the test's control, and nothing else moves:
 *
 *  - HTTP: MockWebServer, a fake HTTP server inside the test. `server.enqueue` sets the answers.
 *  - Coroutine time: one `StandardTestDispatcher` is both `Dispatchers.Main` and the ViewModel's IO
 *    dispatcher. Nothing runs until the test calls `advanceUntilIdle()`, and then everything runs on
 *    the test thread, in order, with no sleeps.
 *  - Wall-clock time: [TestClock], moved with `clock.advance`.
 *  - The refresh ticker: a `MutableSharedFlow`. `ticks.emit(Unit)` is one refresh.
 *
 * The whole file runs in well under a second.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrackingViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule(StandardTestDispatcher())

    private val server = MockWebServer()
    private val clock = TestClock()
    private val ticks = MutableSharedFlow<Unit>()

    @Before
    fun start() {
        server.start()
    }

    @After
    fun stop() {
        server.shutdown()
    }

    private fun viewModel() = TrackingViewModel(
        // Retries are off so a dropped connection is reported once instead of retried against an empty queue.
        api = TrackingApi(baseUrl = server.url("/"), http = OkHttpClient.Builder().retryOnConnectionFailure(false).build()),
        clock = clock,
        io = mainDispatcher.dispatcher,
        refreshTicks = ticks,
    )

    private fun found(number: String, status: String, location: String = "Regional hub") = MockResponse().setBody(
        Json.encodeToString(Parcel.serializer(), Parcel(number, status, location)),
    )

    private fun code(code: Int) = MockResponse().setResponseCode(code).setBody("""{"error":"$code"}""")

    // Fix 1: the status tests, now against MockWebServer and without sleeps.

    @Test
    fun `tracking a parcel shows its status and says updated just now`() = runTest {
        server.enqueue(found("PT-1001", "In transit"))
        val viewModel = viewModel()
        viewModel.onNumberChanged("pt-1001 ")

        viewModel.track()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertNull(state.error)
        assertEquals(Parcel("PT-1001", "In transit", "Regional hub"), state.parcel)
        assertEquals("just now", state.updatedAgo)
        assertEquals("/v1/parcels/PT-1001", server.takeRequest().path)
    }

    @Test
    fun `loading is true while the request runs and false after`() = runTest {
        server.enqueue(found("PT-1001", "In transit"))
        val viewModel = viewModel()
        val states = mutableListOf<UiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }

        viewModel.track()
        advanceUntilIdle()

        assertEquals(listOf(false, true, false), states.map { it.loading })
    }

    @Test
    fun `an unknown number shows a message and clears the parcel`() = runTest {
        server.enqueue(found("PT-1001", "In transit"))
        server.enqueue(code(404))
        val viewModel = viewModel()
        viewModel.track()
        advanceUntilIdle()
        viewModel.onNumberChanged("NOPE")

        viewModel.track()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("No parcel with that number", state.error)
        assertNull(state.parcel)
        assertNull(state.updatedAgo)
    }

    @Test
    fun `a carrier error before any success has no stale note`() = runTest {
        server.enqueue(code(503))
        val viewModel = viewModel()

        viewModel.track()
        advanceUntilIdle()

        assertEquals("Carrier error 503.", viewModel.state.value.error)
        assertNull(viewModel.state.value.parcel)
    }

    @Test
    fun `no connection is reported as such`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val viewModel = viewModel()

        viewModel.track()
        advanceUntilIdle()

        assertEquals("No connection.", viewModel.state.value.error)
    }

    // Fix 2: the clock.

    @Test
    fun `a failed refresh keeps the parcel and says how old it is`() = runTest {
        server.enqueue(found("PT-1001", "In transit"))
        server.enqueue(code(503))
        val viewModel = viewModel()
        viewModel.track()
        advanceUntilIdle()

        clock.advance(Duration.ofMinutes(3))
        ticks.emit(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("Carrier error 503. Showing status from 3 minutes ago.", state.error)
        assertEquals("In transit", state.parcel?.status)
        assertEquals("just now", state.updatedAgo)
    }

    @Test
    fun `a successful refresh resets the age`() = runTest {
        server.enqueue(found("PT-1001", "In transit"))
        server.enqueue(code(503))
        server.enqueue(found("PT-1001", "Out for delivery", "Local depot"))
        val viewModel = viewModel()
        viewModel.track()
        advanceUntilIdle()

        clock.advance(Duration.ofHours(2))
        ticks.emit(Unit)
        advanceUntilIdle()
        assertEquals("Carrier error 503. Showing status from 2 hours ago.", viewModel.state.value.error)

        ticks.emit(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNull(state.error)
        assertEquals("Out for delivery", state.parcel?.status)
        assertEquals("just now", state.updatedAgo)
    }

    // Fix 3: one refresh loop, for the number tracked last.

    @Test
    fun `a tick refreshes the tracked number`() = runTest {
        server.enqueue(found("PT-1001", "In transit"))
        server.enqueue(found("PT-1001", "Out for delivery", "Local depot"))
        val viewModel = viewModel()
        viewModel.track()
        advanceUntilIdle()

        ticks.emit(Unit)
        advanceUntilIdle()

        assertEquals(2, server.requestCount)
        assertEquals("Out for delivery", viewModel.state.value.parcel?.status)
    }

    @Test
    fun `tracking again replaces the refresh loop, so a tick makes one request for the new number`() = runTest {
        repeat(3) { server.enqueue(found("PT-1001", "In transit")) }
        val viewModel = viewModel()
        viewModel.track()
        advanceUntilIdle()
        viewModel.onNumberChanged("PT-1002")
        viewModel.track()
        advanceUntilIdle()

        ticks.emit(Unit)
        advanceUntilIdle()

        assertEquals(3, server.requestCount)
        val paths = List(3) { server.takeRequest().path }
        assertEquals(listOf("/v1/parcels/PT-1001", "/v1/parcels/PT-1002", "/v1/parcels/PT-1002"), paths)
    }

    @Test
    fun `a tick before any track makes no request`() = runTest {
        viewModel()

        ticks.emit(Unit)
        advanceUntilIdle()

        assertEquals(0, server.requestCount)
    }

    @Test
    fun `editing the number without tapping track does not change what is refreshed`() = runTest {
        server.enqueue(found("PT-1001", "In transit"))
        server.enqueue(found("PT-1001", "Out for delivery", "Local depot"))
        val viewModel = viewModel()
        viewModel.track()
        advanceUntilIdle()
        viewModel.onNumberChanged("PT-9999")

        ticks.emit(Unit)
        advanceUntilIdle()

        val paths = List(2) { server.takeRequest().path }
        assertTrue(paths.all { it == "/v1/parcels/PT-1001" })
        assertEquals("PT-9999", viewModel.state.value.number)
    }
}
