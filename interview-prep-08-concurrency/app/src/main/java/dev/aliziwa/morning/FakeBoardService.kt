package dev.aliziwa.morning

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.atomic.AtomicInteger

/**
 * Stands in for the board service. It is an OkHttp interceptor: it answers every request inside
 * the app, so the app never touches the network. Not part of the exercise. Do not change it.
 *
 * Behaviour, by path:
 *
 *  - `GET /v1/profile`: `200` with the technician's name and van.
 *  - `GET /v1/jobs/today`: `200` with three jobs.
 *  - `GET /v1/weather`: `200` with a temperature that changes on every request, so you can see a
 *    refresh land. With the header `X-Simulate: weather-down` it answers `503` instead.
 *  - Anything else: `404`.
 *
 * Every answer takes [latencyMs] to arrive, like a real network. The sleep happens on the thread
 * that made the call, so three calls on three threads take [latencyMs] in total, and three calls
 * on one thread take three times that.
 */
class FakeBoardService(private val latencyMs: Long = 600) : Interceptor {

    private val json = Json
    private val weatherRequests = AtomicInteger()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (latencyMs > 0) Thread.sleep(latencyMs)

        return when (request.url.encodedPath) {
            "/v1/profile" -> respond(request, 200, json.encodeToString(Profile.serializer(), PROFILE))
            "/v1/jobs/today" -> respond(request, 200, json.encodeToString(ListSerializer(Job.serializer()), JOBS))
            "/v1/weather" -> {
                val down = request.header("X-Simulate") == "weather-down"
                if (down) return respond(request, 503, """{"error":"unavailable"}""")
                val n = weatherRequests.incrementAndGet()
                val weather = Weather(temperatureC = 17 + n % 5, condition = CONDITIONS[n % CONDITIONS.size])
                respond(request, 200, json.encodeToString(Weather.serializer(), weather))
            }
            else -> respond(request, 404, """{"error":"not_found"}""")
        }
    }

    private fun respond(request: Request, code: Int, body: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    private companion object {
        val PROFILE = Profile(name = "Ali", van = "Van 7")
        val JOBS = listOf(
            Job(id = "J-101", customer = "Green Valley Dairy", address = "14 Mill Road", time = "08:30"),
            Job(id = "J-102", customer = "Hilltop Clinic", address = "2 Church Street", time = "10:00"),
            Job(id = "J-103", customer = "Riverside School", address = "80 Bridge Lane", time = "13:30"),
        )
        val CONDITIONS = listOf("Light rain", "Cloudy", "Sunny", "Windy", "Fog")
    }
}
