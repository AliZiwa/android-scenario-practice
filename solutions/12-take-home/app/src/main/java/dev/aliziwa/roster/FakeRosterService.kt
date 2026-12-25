package dev.aliziwa.roster

import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.io.IOException

/**
 * Stands in for the roster service. It is an OkHttp interceptor: it answers every request inside
 * the app, so the app never touches the network. Not part of the exercise. Do not change it.
 * Read it once before you start: a take-home reviewer expects you to know what the service does.
 *
 * Behaviour:
 *
 *  - Any request with the header `X-Simulate: offline` fails with an [IOException], the same way a
 *    dropped connection fails. The app sets that header when the "Simulate offline" switch is on.
 *  - `GET /v1/shifts?week=2026-W52`: `200` with the seven shifts of that week for the technician
 *    "Ali". Two of them, `S-3` and `S-5`, are swappable. Any other week: `404`.
 *  - `POST /v1/shifts/{id}/swap` with the body `{"with":"<name>"}`: `200` with
 *    `{"status":"requested"}`. Shift `S-5` is the exception: `409` with `{"error":"already_swapped"}`,
 *    as if a colleague took it first. An unknown shift id: `404`. A missing or blank name: `400`.
 *  - Anything else: `404`.
 *
 * The fake does not remember a swap. If you load the week again, `S-3` is swappable again. That is
 * a limit of the fake, not something to fix.
 *
 * Every answer takes [latencyMs] to arrive, like a real network. The offline failure is immediate.
 */
class FakeRosterService(private val latencyMs: Long = 800) : Interceptor {

    private val json = Json { ignoreUnknownKeys = true }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.header("X-Simulate") == "offline") throw IOException("Simulated: no connection")
        if (latencyMs > 0) Thread.sleep(latencyMs)

        val segments = request.url.pathSegments
        return when {
            request.method == "GET" && segments == listOf("v1", "shifts") -> {
                if (request.url.queryParameter("week") != THIS_WEEK) return respond(request, 404, """{"error":"unknown_week"}""")
                respond(request, 200, json.encodeToString(ListSerializer(Shift.serializer()), SHIFTS))
            }
            request.method == "POST" && segments.size == 4 && segments[1] == "shifts" && segments[3] == "swap" -> {
                val id = segments[2]
                val with = colleagueIn(request)
                when {
                    SHIFTS.none { it.id == id } -> respond(request, 404, """{"error":"unknown_shift"}""")
                    with.isNullOrBlank() -> respond(request, 400, """{"error":"missing_with"}""")
                    id == "S-5" -> respond(request, 409, """{"error":"already_swapped"}""")
                    else -> respond(request, 200, """{"status":"requested"}""")
                }
            }
            else -> respond(request, 404, """{"error":"not_found"}""")
        }
    }

    private fun colleagueIn(request: Request): String? {
        val body = request.body ?: return null
        val text = Buffer().also { body.writeTo(it) }.readUtf8()
        return try {
            json.decodeFromString(SwapRequest.serializer(), text).with
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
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
        val SHIFTS = listOf(
            Shift(id = "S-1", date = "2026-12-21", start = "08:00", end = "16:00", technician = "Ali", swappable = false),
            Shift(id = "S-2", date = "2026-12-22", start = "08:00", end = "16:00", technician = "Ali", swappable = false),
            Shift(id = "S-3", date = "2026-12-23", start = "14:00", end = "22:00", technician = "Ali", swappable = true),
            Shift(id = "S-4", date = "2026-12-24", start = "08:00", end = "16:00", technician = "Ali", swappable = false),
            Shift(id = "S-5", date = "2026-12-25", start = "20:00", end = "08:00", technician = "Ali", swappable = true),
            Shift(id = "S-6", date = "2026-12-26", start = "08:00", end = "14:00", technician = "Ali", swappable = false),
            Shift(id = "S-7", date = "2026-12-27", start = "08:00", end = "14:00", technician = "Ali", swappable = false),
        )
    }
}
