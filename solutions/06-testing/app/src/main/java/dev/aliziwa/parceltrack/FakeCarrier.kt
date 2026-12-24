package dev.aliziwa.parceltrack

import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.ConcurrentHashMap

/**
 * Stands in for the carrier's service. It is an OkHttp interceptor: it answers every request inside
 * the app, so the app never touches the network. Not part of the exercise. Do not change it.
 *
 * Behaviour, by tracking number:
 *
 *  - `PT-0000`: always `503 Service Unavailable`. Use it to see a failed refresh.
 *  - Any other `PT-` followed by four digits: found. The status moves one step forward on every
 *    request for that number: Label created, In transit, Out for delivery, Delivered.
 *  - Anything else: `404 Not Found`.
 *
 * Every answer takes [latencyMs] to arrive, like a real network.
 */
class FakeCarrier(private val latencyMs: Long = 300) : Interceptor {

    private val json = Json { ignoreUnknownKeys = true }
    private val requestsByNumber = ConcurrentHashMap<String, Int>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (latencyMs > 0) Thread.sleep(latencyMs)

        val number = request.url.pathSegments.lastOrNull().orEmpty()
        if (number == "PT-0000") return respond(request, 503, """{"error":"unavailable"}""")
        if (!TRACKING_NUMBER.matches(number)) return respond(request, 404, """{"error":"not_found"}""")

        val count = requestsByNumber.merge(number, 1) { old, new -> old + new } ?: 1
        val step = (count - 1).coerceAtMost(STATUSES.lastIndex)
        val parcel = Parcel(number = number, status = STATUSES[step], location = LOCATIONS[step])
        return respond(request, 200, json.encodeToString(Parcel.serializer(), parcel))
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
        val TRACKING_NUMBER = Regex("""PT-\d{4}""")
        val STATUSES = listOf("Label created", "In transit", "Out for delivery", "Delivered")
        val LOCATIONS = listOf("Sender", "Regional hub", "Local depot", "Recipient")
    }
}
