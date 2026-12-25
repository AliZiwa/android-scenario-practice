package dev.aliziwa.morning

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * Tests for [HttpBoardApi] against MockWebServer, a fake HTTP server that runs inside the test.
 * These test the HTTP layer only and pass before and after the exercise. The ViewModel has no tests
 * yet; that is part of the exercise.
 */
class HttpBoardApiTest {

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
    private fun api() = HttpBoardApi(
        baseUrl = server.url("/"),
        http = OkHttpClient.Builder().retryOnConnectionFailure(false).build(),
    )

    @Test
    fun `the profile is parsed from a 200`() = runTest {
        server.enqueue(MockResponse().setBody("""{"name":"Ali","van":"Van 7"}"""))

        val result = api().profile()

        assertEquals(ApiResult.Ok(Profile("Ali", "Van 7")), result)
        assertEquals("/v1/profile", server.takeRequest().path)
    }

    @Test
    fun `the jobs are parsed as a list`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """[{"id":"J-101","customer":"Green Valley Dairy","address":"14 Mill Road","time":"08:30"},
                    {"id":"J-102","customer":"Hilltop Clinic","address":"2 Church Street","time":"10:00"}]""",
            ),
        )

        val result = api().jobsToday()

        assertEquals(
            ApiResult.Ok(
                listOf(
                    Job("J-101", "Green Valley Dairy", "14 Mill Road", "08:30"),
                    Job("J-102", "Hilltop Clinic", "2 Church Street", "10:00"),
                ),
            ),
            result,
        )
        assertEquals("/v1/jobs/today", server.takeRequest().path)
    }

    @Test
    fun `the outage flag is sent as a header, and only then`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":"unavailable"}"""))
        server.enqueue(MockResponse().setBody("""{"temperatureC":19,"condition":"Light rain"}"""))
        val api = api()

        assertEquals(ApiResult.ServerError(503), api.weather(simulateOutage = true))
        assertEquals("weather-down", server.takeRequest().getHeader("X-Simulate"))

        assertEquals(ApiResult.Ok(Weather(19, "Light rain")), api.weather(simulateOutage = false))
        assertNull(server.takeRequest().getHeader("X-Simulate"))
    }

    @Test
    fun `a dropped connection is NoConnection`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertEquals(ApiResult.NoConnection, api().profile())
    }

    @Test
    fun `a body that is not the expected json is a ServerError with the http code`() = runTest {
        server.enqueue(MockResponse().setBody("""{"unexpected":true}"""))

        assertEquals(ApiResult.ServerError(200), api().profile())
    }
}
