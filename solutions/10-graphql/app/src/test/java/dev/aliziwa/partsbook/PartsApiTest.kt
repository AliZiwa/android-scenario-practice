package dev.aliziwa.partsbook

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
import org.junit.Test

/**
 * [PartsApi] against MockWebServer, a fake HTTP server inside the test. Every answer here is an
 * HTTP 200 unless the test says otherwise, because that is how a GraphQL server reports most
 * problems. The page bodies come from [FakeCatalog.answer]; the broken ones are typed by hand.
 */
class PartsApiTest {

    private val server = MockWebServer()

    @Before
    fun start() {
        server.start()
    }

    @After
    fun stop() {
        server.shutdown()
    }

    // Retries are off so a dropped connection is reported once instead of retried against an empty queue.
    private fun api() = PartsApi(baseUrl = server.url("/"), http = OkHttpClient.Builder().retryOnConnectionFailure(false).build())

    private fun page(search: String, first: Int, after: String?, supplierDown: Boolean) =
        MockResponse().setBody(FakeCatalog.answer(partsRequestBody(search, first, after), supplierDown))

    // Fix 1: the errors array.

    @Test
    fun `a partial error keeps the page and the broken part has no supplier`() {
        server.enqueue(page("", 20, null, supplierDown = true))

        val result = api().parts("", 20, null) as PartsResult.Loaded

        assertEquals(20, result.page.parts.size)
        assertEquals("BLT-0017", result.page.parts[2].number)
        assertNull(result.page.parts[2].supplierName)
        assertEquals("Acme Fasteners", result.page.parts[3].supplierName)
        assertTrue(result.page.hasNextPage)
    }

    @Test
    fun `an answer with errors and no data fails with the first error message`() {
        server.enqueue(MockResponse().setBody("""{"errors":[{"message":"Variable \"${'$'}first\" must be at most 100"},{"message":"second"}]}"""))

        val result = api().parts("", 101, null)

        assertEquals(PartsResult.Failed("Variable \"\$first\" must be at most 100"), result)
    }

    @Test
    fun `a body that is not JSON fails without crashing`() {
        server.enqueue(MockResponse().setBody("<html>502 Bad Gateway</html>"))

        assertEquals(PartsResult.Failed("Bad response from the catalog"), api().parts("", 20, null))
    }

    @Test
    fun `a JSON body with neither data nor errors fails too`() {
        server.enqueue(MockResponse().setBody("""{"hello":"world"}"""))

        assertEquals(PartsResult.Failed("Bad response from the catalog"), api().parts("", 20, null))
    }

    // Not fix tests: the transport failures the exercise already handled.

    @Test
    fun `a 503 fails with the status code`() {
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":"unavailable"}"""))

        assertEquals(PartsResult.Failed("Server error 503"), api().parts("", 20, null))
    }

    @Test
    fun `no connection is reported as such`() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertEquals(PartsResult.Failed("No connection"), api().parts("", 20, null))
    }

    // Fix 2: what goes over the wire.

    @Test
    fun `the request sends the search and the page size as variables and does not ask for leadDays`() {
        server.enqueue(page("steel", 20, null, supplierDown = false))

        api().parts("steel", 20, null)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/graphql", request.path)
        val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        val variables = body["variables"]!!.jsonObject
        assertEquals("steel", variables["search"]!!.jsonPrimitive.content)
        assertEquals("20", variables["first"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, variables["after"])
        val query = body["query"]!!.jsonPrimitive.content
        assertTrue(query.contains("\$search") && query.contains("\$first") && query.contains("\$after"))
        assertFalse(query.contains("leadDays"))
    }

    @Test
    fun `load more sends the cursor as after`() {
        server.enqueue(page("", 20, "MTk=", supplierDown = false))

        val result = api().parts("", 20, "MTk=") as PartsResult.Loaded

        val variables = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject["variables"]!!.jsonObject
        assertEquals("MTk=", variables["after"]!!.jsonPrimitive.content)
        assertEquals("WSH-0003", result.page.parts[0].number)
        assertFalse(result.page.hasNextPage)
    }
}
