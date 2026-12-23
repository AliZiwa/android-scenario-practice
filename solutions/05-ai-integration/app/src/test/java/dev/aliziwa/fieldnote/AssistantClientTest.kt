package dev.aliziwa.fieldnote

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tests for [AssistantClient] against MockWebServer, a fake HTTP server that runs inside the test.
 * You tell it what to answer with `server.enqueue(...)`, one MockResponse per request, in order.
 * `server.takeRequest()` gives you what the client sent.
 *
 * The first two tests pass on the exercise code. Each of the others fails on the exercise code and
 * passes with one of the three fixes; the test name says which.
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

    private fun busy(retryAfter: String? = "1"): MockResponse {
        val response = MockResponse().setResponseCode(429).setBody("""{"error":"too_busy"}""")
        if (retryAfter != null) response.addHeader("Retry-After", retryAfter)
        return response
    }

    private fun good(output: String = """{"summary":"ok"}""") = MockResponse().setBody(serviceReply(output))

    @Test
    fun `good answer gives the summary and the add_part actions`() = runTest {
        server.enqueue(
            good("""{"summary":"Replaced the tap.","actions":[{"type":"add_part","value":"TAP-0210"}]}"""),
        )

        val outcome = client().summarize("Replaced the tap TAP-0210.")

        val ok = outcome as Outcome.Ok
        assertEquals("Replaced the tap.", ok.output.summary)
        assertEquals(listOf(ModelAction("add_part", "TAP-0210")), ok.output.actions)
        assertTrue(ok.warnings.isEmpty())
    }

    @Test
    fun `request has a system message and the note as the user message`() = runTest {
        server.enqueue(good())

        client().summarize("Hello note.")

        val recorded = server.takeRequest()
        val sent = Json.decodeFromString(SummaryRequest.serializer(), recorded.body.readUtf8())
        assertEquals("POST", recorded.method)
        assertEquals("/v1/summaries", recorded.path)
        assertEquals(listOf("system", "user"), sent.messages.map { it.role })
        assertEquals("Hello note.", sent.messages.last().content)
    }

    // Fix 1: bad model output. On the exercise code both tests below throw SerializationException.

    @Test
    fun `fix 1 - cut-off model text gives a failure, not a crash`() = runTest {
        server.enqueue(good("""{"summary":"Serviced the roo"""))

        val outcome = client().summarize("Serviced the rooftop unit. TODO check the belt.")

        assertEquals(Outcome.Failed(AssistantClient.BAD_ANSWER_MESSAGE), outcome)
    }

    @Test
    fun `fix 1 - model text that is JSON of the wrong shape gives the same failure`() = runTest {
        server.enqueue(good("""{"summary":5}"""))

        val outcome = client().summarize("Any note.")

        assertEquals(Outcome.Failed(AssistantClient.BAD_ANSWER_MESSAGE), outcome)
    }

    @Test
    fun `fix 1 - a service reply that is not JSON gives a failure, not a crash`() = runTest {
        server.enqueue(MockResponse().setBody("<html>gateway error</html>"))

        val outcome = client().summarize("Any note.")

        assertEquals(Outcome.Failed(AssistantClient.BAD_REPLY_MESSAGE), outcome)
    }

    // Fix 2: retry. On the exercise code the first test sleeps 2 real seconds, sends 2 requests and
    // returns "Assistant error 429". The second test fails because the exercise code gives up after one retry.

    @Test
    fun `fix 2 - three 429s give the busy failure after exactly three requests, on virtual time`() = runTest {
        server.enqueue(busy("1"))
        server.enqueue(busy("1"))
        server.enqueue(busy("1"))
        val waits = mutableListOf<Long>()

        val outcome = client().summarize("RUSH job.") { waits += it }

        assertEquals(Outcome.Failed(AssistantClient.BUSY_MESSAGE), outcome)
        assertEquals(3, server.requestCount)
        assertEquals(listOf(1L, 1L), waits)
        // Two waits of one second each, and the test did not take two real seconds.
        assertEquals(2_000L, currentTime)
    }

    @Test
    fun `fix 2 - a 429 then a good answer succeeds on the second request`() = runTest {
        server.enqueue(busy("1"))
        server.enqueue(good("""{"summary":"Boiler reset."}"""))

        val outcome = client().summarize("RUSH job.")

        assertTrue(outcome is Outcome.Ok)
        assertEquals("Boiler reset.", (outcome as Outcome.Ok).output.summary)
        assertEquals(2, server.requestCount)
        assertEquals(1_000L, currentTime)
    }

    @Test
    fun `fix 2 - the wait follows the Retry-After header`() = runTest {
        server.enqueue(busy("3"))
        server.enqueue(good())

        client().summarize("RUSH job.")

        assertEquals(3_000L, currentTime)
    }

    @Test
    fun `fix 2 - a missing or unreadable Retry-After header means one second`() = runTest {
        server.enqueue(busy(retryAfter = null))
        server.enqueue(busy(retryAfter = "Wed, 21 Oct 2026 07:28:00 GMT"))
        server.enqueue(good())

        client().summarize("RUSH job.")

        assertEquals(3, server.requestCount)
        assertEquals(2_000L, currentTime)
    }

    // Fix 3: redaction. On the exercise code the request body contains the phone number and the email.

    @Test
    fun `fix 3 - phone numbers and emails never leave the device`() = runTest {
        server.enqueue(good())

        client().summarize("Call the customer at 555-010-4477 or j.brown@example.com. Replaced the valve VLV-0310.")

        val recorded = server.takeRequest()
        val body = recorded.body.readUtf8()
        val sent = Json.decodeFromString(SummaryRequest.serializer(), body)
        assertEquals(
            "Call the customer at [phone] or [email]. Replaced the valve VLV-0310.",
            sent.messages.last().content,
        )
        assertFalse(body.contains("555-010-4477"))
        assertFalse(body.contains("j.brown@example.com"))
    }
}
