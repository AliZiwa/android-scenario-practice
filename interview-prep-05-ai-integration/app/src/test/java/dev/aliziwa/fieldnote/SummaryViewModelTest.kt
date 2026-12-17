package dev.aliziwa.fieldnote

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tests for [SummaryViewModel]. The ViewModel uses the real [AssistantClient] against MockWebServer,
 * so there is no fake client to maintain. This test passes on `main`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SummaryViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val server = MockWebServer()

    @Before
    fun start() {
        server.start()
    }

    @After
    fun stop() {
        server.shutdown()
    }

    private fun viewModel() = SummaryViewModel(
        AssistantClient(baseUrl = server.url("/"), http = OkHttpClient(), io = mainDispatcher.dispatcher),
    )

    @Test
    fun `summarize puts the summary and the parts on screen`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                serviceReply("""{"summary":"Replaced the tap.","actions":[{"type":"add_part","value":"TAP-0210"}]}"""),
            ),
        )
        val viewModel = viewModel()
        viewModel.onNoteChanged("Replaced the tap TAP-0210.")

        viewModel.summarize()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertNull(state.error)
        assertEquals("Replaced the tap.", state.summary)
        assertEquals(listOf("TAP-0210"), state.parts)
        assertEquals("Replaced the tap TAP-0210.", state.note)
    }
}
