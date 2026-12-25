package dev.aliziwa.expenses

import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.util.concurrent.atomic.AtomicInteger

/**
 * Stands in for the claims service. It is an OkHttp interceptor: it answers every request inside
 * the app, so the app never touches the network. Not part of the pull request and not part of the
 * review. Do not change it.
 *
 * Behaviour for `POST /v1/claims`:
 *
 *  - No `Authorization: Bearer ...` header: `401`.
 *  - A body that is not a claim: `400`.
 *  - An amount of 0 or less: `400 {"error":"Amount must be more than 0"}`.
 *  - An amount over 500: `422 {"error":"Claims over 500 EUR need a manager's approval"}`.
 *  - Otherwise `201` with the same claim, `id` set to `C-1001`, `C-1002`, ... and `status` set to
 *    `Pending`.
 *
 * Any other method or path: `404`. Every answer takes [latencyMs] to arrive, like a real network.
 */
class FakeClaimsService(private val latencyMs: Long = 300) : Interceptor {

    private val json = Json { ignoreUnknownKeys = true }
    private val nextId = AtomicInteger(1001)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (latencyMs > 0) Thread.sleep(latencyMs)

        if (request.method != "POST" || request.url.encodedPath != "/v1/claims") {
            return respond(request, 404, """{"error":"not_found"}""")
        }
        val auth = request.header("Authorization").orEmpty()
        if (!auth.startsWith("Bearer ") || auth.length == "Bearer ".length) {
            return respond(request, 401, """{"error":"Missing API key"}""")
        }
        val draft = try {
            json.decodeFromString(Claim.serializer(), bodyOf(request))
        } catch (e: IllegalArgumentException) {
            return respond(request, 400, """{"error":"Bad request"}""")
        }
        if (draft.amount <= 0.0) return respond(request, 400, """{"error":"Amount must be more than 0"}""")
        if (draft.amount > 500.0) {
            return respond(request, 422, """{"error":"Claims over 500 EUR need a manager's approval"}""")
        }

        val saved = draft.copy(id = "C-${nextId.getAndIncrement()}", status = "Pending")
        return respond(request, 201, json.encodeToString(Claim.serializer(), saved))
    }

    private fun bodyOf(request: Request): String {
        val buffer = Buffer()
        request.body?.writeTo(buffer)
        return buffer.readUtf8()
    }

    private fun respond(request: Request, code: Int, body: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
}
