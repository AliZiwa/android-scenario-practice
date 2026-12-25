package dev.aliziwa.partsbook

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tests for [PartsViewModel]. Two things are under the test's control:
 *
 *  - HTTP: MockWebServer with a [CatalogDispatcher], so every request is answered by the same
 *    [FakeCatalog] the app uses, and the test can still read what was sent with `takeRequest()`.
 *    One canned body can be queued to stand in for the next answer.
 *  - Coroutine time: one `StandardTestDispatcher` is both `Dispatchers.Main` and the ViewModel's
 *    IO dispatcher. Nothing runs until `advanceUntilIdle()`, and then it runs on the test thread,
 *    in order.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PartsViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule(StandardTestDispatcher())

    private val server = MockWebServer()
    private val catalog = CatalogDispatcher()

    @Before
    fun start() {
        server.dispatcher = catalog
        server.start()
    }

    @After
    fun stop() {
        server.shutdown()
    }

    private fun viewModel() = PartsViewModel(
        api = PartsApi(baseUrl = server.url("/"), http = OkHttpClient.Builder().retryOnConnectionFailure(false).build()),
        io = mainDispatcher.dispatcher,
    )

    private fun variables(request: RecordedRequest): JsonObject =
        Json.parseToJsonElement(request.body.readUtf8()).jsonObject["variables"]!!.jsonObject

    // Fix 3: pages and the cursor.

    @Test
    fun `the first page shows 20 parts and offers load more`() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(20, state.parts.size)
        assertEquals("BLT-0003", state.parts.first().number)
        assertTrue(state.hasMore)
        assertFalse(state.loading)
        assertNull(state.error)
        val variables = variables(server.takeRequest())
        assertEquals("20", variables["first"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, variables["after"])
    }

    @Test
    fun `load more appends the second page, sends the cursor, and then offers no more`() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(40, state.parts.size)
        assertEquals(40, state.parts.distinctBy { it.number }.size)
        assertFalse(state.hasMore)
        server.takeRequest()
        assertEquals("MTk=", variables(server.takeRequest())["after"]!!.jsonPrimitive.content)
    }

    @Test
    fun `load more after the last page sends no request and adds nothing`() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(2, server.requestCount)
        assertEquals(40, viewModel.state.value.parts.size)
    }

    // Fix 2: the search is a variable, and the list starts over.

    @Test
    fun `a search sends the text as a variable and replaces the rows`() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        server.takeRequest()

        viewModel.onSearchChanged(" steel ")
        viewModel.search()
        advanceUntilIdle()

        var state = viewModel.state.value
        assertEquals(20, state.parts.size)
        assertTrue(state.parts.all { it.name.contains("steel") })
        assertTrue(state.hasMore)
        val variables = variables(server.takeRequest())
        assertEquals("steel", variables["search"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, variables["after"])

        viewModel.onSearchChanged("bearing")
        viewModel.search()
        advanceUntilIdle()

        state = viewModel.state.value
        assertEquals(10, state.parts.size)
        assertTrue(state.parts.all { it.name.contains("bearing") })
        assertFalse(state.hasMore)
    }

    @Test
    fun `load more keeps the search the rows were loaded with`() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onSearchChanged("steel")
        viewModel.search()
        advanceUntilIdle()
        repeat(2) { server.takeRequest() }

        viewModel.onSearchChanged("brass") // typed, not searched
        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(24, state.parts.size)
        assertTrue(state.parts.all { it.name.contains("steel") })
        assertFalse(state.hasMore)
        assertEquals("brass", state.search)
        assertEquals("steel", variables(server.takeRequest())["search"]!!.jsonPrimitive.content)
    }

    // Fix 1: what the screen does with the two kinds of error.

    @Test
    fun `an answer with errors and no data shows the first message and keeps the rows`() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        catalog.nextBody = """{"errors":[{"message":"catalog is being rebuilt"}]}"""

        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("catalog is being rebuilt", state.error)
        assertEquals(20, state.parts.size)
        assertTrue(state.hasMore)
        assertFalse(state.loading)
    }

    @Test
    fun `a part without a supplier is shown with the rest of its page`() = runTest {
        catalog.supplierDown = true

        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNull(state.error)
        assertEquals(20, state.parts.size)
        assertEquals("supplier unknown", state.parts[2].supplierLabel)
        assertEquals("Acme Fasteners", state.parts[3].supplierLabel)
    }

    /** Answers like the app's fake, or with one canned body for the next request. */
    private class CatalogDispatcher : Dispatcher() {
        // MockWebServer calls dispatch on its own thread.
        @Volatile var supplierDown = false
        @Volatile var nextBody: String? = null

        override fun dispatch(request: RecordedRequest): MockResponse {
            val canned = nextBody
            nextBody = null
            // `clone()` leaves the request body in place for `takeRequest()`.
            val body = canned ?: FakeCatalog.answer(request.body.clone().readUtf8(), supplierDown)
            return MockResponse().setBody(body)
        }
    }
}
