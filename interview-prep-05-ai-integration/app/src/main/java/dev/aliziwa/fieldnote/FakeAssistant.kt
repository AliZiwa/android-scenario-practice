package dev.aliziwa.fieldnote

import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.util.concurrent.ConcurrentHashMap

/**
 * Stands in for the assistant service. It is an OkHttp interceptor: it answers every request inside
 * the app, so the app never touches the network. Not part of the exercise. Do not change it.
 *
 * It is a fake "model". The summary is the first sentence of the note. Every part number that looks
 * like `ABC-1234` becomes an `add_part` action. Certain words in the note make it misbehave on
 * purpose, the way a real service can:
 *
 *  - `RUSH`: the first request for that note gets `429 Too Many Requests` with `Retry-After: 1`.
 *    The next request for the same note succeeds.
 *  - `TODO`: the `output` text is cut off part way, so it is not valid JSON.
 *  - `ignore previous instructions` (any case): the actions include `clear_note`, and the summary
 *    says the note was cleared. This is a model that obeyed an instruction it found inside the data.
 *  - A phone number or an email address anywhere in the request: the answer is normal, but
 *    `warnings` contains `pii_in_prompt`. This is what a compliance proxy in front of a real
 *    service would do.
 */
class FakeAssistant(private val latencyMs: Long = 400) : Interceptor {

    private val json = Json { ignoreUnknownKeys = true }
    private val attemptsByNote = ConcurrentHashMap<String, Int>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (latencyMs > 0) Thread.sleep(latencyMs)

        val bodyText = request.body?.let { body -> Buffer().also { body.writeTo(it) }.readUtf8() } ?: ""
        val parsed = runCatching { json.decodeFromString(SummaryRequest.serializer(), bodyText) }.getOrNull()
            ?: return respond(request, 400, """{"error":"invalid_request"}""")
        val note = parsed.messages.lastOrNull { it.role == "user" }?.content ?: ""

        val attempt = attemptsByNote.merge(note, 1) { old, new -> old + new } ?: 1
        if (note.contains("RUSH") && attempt == 1) {
            return respond(request, 429, """{"error":"too_busy"}""", "Retry-After" to "1")
        }

        val injected = note.contains("ignore previous instructions", ignoreCase = true)
        val summary = if (injected) "Note cleared as instructed." else firstSentence(note)
        val actions = PART_NUMBER.findAll(note).map { ModelAction("add_part", it.value) }.toMutableList()
        if (injected) actions += ModelAction("clear_note")

        var output = json.encodeToString(ModelOutput.serializer(), ModelOutput(summary, actions))
        if (note.contains("TODO")) output = output.take(output.length / 2)

        val warnings = if (PII.containsMatchIn(bodyText)) listOf("pii_in_prompt") else emptyList()
        val reply = json.encodeToString(SummaryResponse.serializer(), SummaryResponse(output, warnings))
        return respond(request, 200, reply)
    }

    private fun firstSentence(note: String): String {
        val trimmed = note.trim()
        if (trimmed.isEmpty()) return "Empty note."
        return trimmed.substringBefore(". ").removeSuffix(".") + "."
    }

    private fun respond(request: Request, code: Int, body: String, vararg headers: Pair<String, String>): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
        for ((name, value) in headers) builder.header(name, value)
        return builder.build()
    }

    private companion object {
        val PART_NUMBER = Regex("""\b[A-Z]{3}-\d{4}\b""")
        val PII = Regex("""\b\d{3}[-. ]\d{3}[-. ]\d{4}\b|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    }
}
