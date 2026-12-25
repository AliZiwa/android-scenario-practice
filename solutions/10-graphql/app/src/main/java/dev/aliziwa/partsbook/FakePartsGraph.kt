package dev.aliziwa.partsbook

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.util.concurrent.atomic.AtomicInteger

/**
 * Stands in for the catalog's GraphQL endpoint. It is an OkHttp interceptor: it answers every
 * request inside the app, so the app never touches the network. `POST /graphql` goes to
 * [FakeCatalog.answer]; anything else is `404`. Every answer takes [latencyMs] to arrive, like a
 * real network. From request number [supplierDownFrom] on, the supplier service is down for part
 * `BLT-0017` (see [FakeCatalog]). Not part of the exercise. Do not change it.
 */
class FakePartsGraph(private val latencyMs: Long = 300, private val supplierDownFrom: Int = 3) : Interceptor {

    private val requests = AtomicInteger()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (latencyMs > 0) Thread.sleep(latencyMs)
        if (request.method != "POST" || request.url.encodedPath != "/graphql") return respond(request, 404, """{"error":"not_found"}""")
        val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
        return respond(request, 200, FakeCatalog.answer(body, supplierDown = requests.incrementAndGet() >= supplierDownFrom))
    }

    private fun respond(request: Request, code: Int, body: String): Response = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message(if (code == 200) "OK" else "Error")
        .body(body.toResponseBody("application/json".toMediaType()))
        .build()
}
