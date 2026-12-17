package dev.aliziwa.fieldnote

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tests for [AssistantClient] against MockWebServer, a fake HTTP server that runs inside the test.
 * You tell it what to answer with `server.enqueue(...)`, one MockResponse per request, in order.
 * `server.takeRequest()` gives you what the client sent. Both tests here pass on `main`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AssistantClientTest {

    private val server = MockWebServer()

    @Before
    fun start() {
        server.start()
    }

    @After
    fun stop() {
        server.shutdown()
    }

    /**
     * The client under test, pointed at the fake server. The dispatcher shares the test's scheduler,
     * so a `delay` in the client runs on virtual time and costs no real time in the test.
     */
    private fun TestScope.client() = AssistantClient(
        baseUrl = server.url("/"),
        http = OkHttpClient(),
        io = StandardTestDispatcher(testScheduler),
    )

    @Test
    fun `good answer gives the summary and the add_part actions`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                serviceReply("""{"summary":"Replaced the tap.","actions":[{"type":"add_part","value":"TAP-0210"}]}"""),
            ),
        )

        val outcome = client().summarize("Replaced the tap TAP-0210.")

        val ok = outcome as Outcome.Ok
        assertEquals("Replaced the tap.", ok.output.summary)
        assertEquals(listOf(ModelAction("add_part", "TAP-0210")), ok.output.actions)
        assertTrue(ok.warnings.isEmpty())
    }

    @Test
    fun `request has a system message and the note as the user message`() = runTest {
        server.enqueue(MockResponse().setBody(serviceReply("""{"summary":"ok"}""")))

        client().summarize("Hello note.")

        val recorded = server.takeRequest()
        val sent = Json.decodeFromString(SummaryRequest.serializer(), recorded.body.readUtf8())
        assertEquals("POST", recorded.method)
        assertEquals("/v1/summaries", recorded.path)
        assertEquals(listOf("system", "user"), sent.messages.map { it.role })
        assertEquals("Hello note.", sent.messages.last().content)
    }
}
