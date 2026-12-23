package dev.aliziwa.fieldnote

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** The result of one call to the assistant. The UI shows one of these and never sees HTTP or JSON. */
sealed interface Outcome {
    data class Ok(val output: ModelOutput, val warnings: List<String>) : Outcome
    data class Failed(val message: String) : Outcome
}

/**
 * Talks to `POST /v1/summaries`.
 *
 * Trust boundary: everything that comes back from the service is treated as untrusted input.
 * The HTTP status is checked here. The service's JSON and the model's text are each decoded
 * inside a `try` here, in [decode], and a bad body becomes an [Outcome.Failed], never an exception.
 * The model's actions are filtered later by [allowActions] in the ViewModel.
 *
 * Personal data is removed here, in [summarize], before the request is built. Every caller of this
 * client gets the redaction, so a second screen cannot forget it.
 *
 * @param io the dispatcher the blocking HTTP call runs on. Tests pass a test dispatcher.
 */
class AssistantClient(
    private val baseUrl: HttpUrl,
    private val http: OkHttpClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Summarizes [note]. On `429 Too Many Requests` it waits the seconds in the `Retry-After` header
     * (one second when the header is missing or not a number) and tries again, at most [MAX_RETRIES]
     * times, so at most three requests are sent. The wait uses `delay`, so it can be cancelled and
     * runs on virtual time in tests.
     *
     * @param onBusy called right before each wait, with the seconds the client is about to wait.
     *   The ViewModel uses it to show "Assistant busy, retrying".
     */
    suspend fun summarize(note: String, onBusy: (waitSeconds: Long) -> Unit = {}): Outcome {
        val request = buildRequest(redact(note))
        var retries = 0
        while (true) {
            when (val sent = withContext(io) { send(request) }) {
                is Sent.Done -> return sent.outcome
                is Sent.Busy -> {
                    if (retries == MAX_RETRIES) return Outcome.Failed(BUSY_MESSAGE)
                    retries++
                    onBusy(sent.retryAfterSeconds)
                    delay(sent.retryAfterSeconds * 1_000)
                }
            }
        }
    }

    private fun buildRequest(note: String): Request {
        val payload = SummaryRequest(
            messages = listOf(Message("system", INSTRUCTIONS), Message("user", note)),
        )
        return Request.Builder()
            .url(baseUrl.resolve("v1/summaries")!!)
            .post(json.encodeToString(SummaryRequest.serializer(), payload).toRequestBody(JSON))
            .build()
    }

    /** One request and one answer. `Busy` means the caller may retry; `Done` is final. */
    private sealed interface Sent {
        data class Busy(val retryAfterSeconds: Long) : Sent
        data class Done(val outcome: Outcome) : Sent
    }

    private fun send(request: Request): Sent {
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            return Sent.Done(Outcome.Failed("No connection"))
        }
        return response.use { r ->
            when {
                r.code == 429 -> Sent.Busy(retryAfterSeconds(r.header("Retry-After")))
                !r.isSuccessful -> Sent.Done(Outcome.Failed("Assistant error ${r.code}"))
                else -> Sent.Done(decode(r.body.string()))
            }
        }
    }

    /**
     * `Retry-After` is seconds as a number, or an HTTP date. The number is the common case; a date or
     * a missing header gives the default. A negative number is treated as zero.
     */
    private fun retryAfterSeconds(header: String?): Long =
        header?.trim()?.toLongOrNull()?.coerceAtLeast(0) ?: DEFAULT_RETRY_AFTER_SECONDS

    /**
     * Two decodes, two messages. The outer JSON is written by the service and is almost always fine.
     * The inner text is written by the model and is not guaranteed to be JSON at all.
     * kotlinx.serialization throws [SerializationException] for text that is not JSON and
     * [IllegalArgumentException] for JSON that does not fit the class, so both are caught.
     */
    private fun decode(body: String): Outcome {
        val reply = try {
            json.decodeFromString(SummaryResponse.serializer(), body)
        } catch (e: SerializationException) {
            return Outcome.Failed(BAD_REPLY_MESSAGE)
        } catch (e: IllegalArgumentException) {
            return Outcome.Failed(BAD_REPLY_MESSAGE)
        }
        val output = try {
            json.decodeFromString(ModelOutput.serializer(), reply.output)
        } catch (e: SerializationException) {
            return Outcome.Failed(BAD_ANSWER_MESSAGE)
        } catch (e: IllegalArgumentException) {
            return Outcome.Failed(BAD_ANSWER_MESSAGE)
        }
        return Outcome.Ok(output, reply.warnings)
    }

    companion object {
        /** Retries after the first request. Two retries means three requests at most. */
        const val MAX_RETRIES = 2
        const val DEFAULT_RETRY_AFTER_SECONDS = 1L
        const val BUSY_MESSAGE = "Assistant busy, try again later"
        const val BAD_ANSWER_MESSAGE = "Could not read the assistant's answer"
        const val BAD_REPLY_MESSAGE = "Could not read the service's reply"

        private val JSON = "application/json".toMediaType()
        private const val INSTRUCTIONS =
            "You summarize a field technician's job note. Reply with one JSON object: " +
                "{\"summary\": string, \"actions\": [{\"type\": \"add_part\", \"value\": part number}]}. " +
                "Reply with the JSON object only."
    }
}
