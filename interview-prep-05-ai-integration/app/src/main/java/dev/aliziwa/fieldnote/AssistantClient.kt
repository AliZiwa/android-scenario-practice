package dev.aliziwa.fieldnote

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
 * Talks to `POST /v1/summaries`. Most of the exercise is in this class.
 *
 * @param io the dispatcher the blocking HTTP call runs on. Tests pass a test dispatcher.
 */
class AssistantClient(
    private val baseUrl: HttpUrl,
    private val http: OkHttpClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun summarize(note: String): Outcome = withContext(io) { attempt(note, 1) }

    private fun attempt(note: String, attemptNumber: Int): Outcome {
        val payload = SummaryRequest(
            messages = listOf(Message("system", INSTRUCTIONS), Message("user", note)),
        )
        val request = Request.Builder()
            .url(baseUrl.resolve("v1/summaries")!!)
            .post(json.encodeToString(SummaryRequest.serializer(), payload).toRequestBody(JSON))
            .build()

        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            return Outcome.Failed("No connection")
        }

        return response.use { r ->
            if (r.code == 429 && attemptNumber == 1) {
                // The service is busy. Wait a moment and try once more.
                Thread.sleep(2_000)
                return attempt(note, 2)
            }
            if (!r.isSuccessful) return Outcome.Failed("Assistant error ${r.code}")

            val reply = json.decodeFromString(SummaryResponse.serializer(), r.body.string())
            val output = json.decodeFromString(ModelOutput.serializer(), reply.output)
            Outcome.Ok(output, reply.warnings)
        }
    }

    private companion object {
        val JSON = "application/json".toMediaType()
        const val INSTRUCTIONS =
            "You summarize a field technician's job note. Reply with one JSON object: " +
                "{\"summary\": string, \"actions\": [{\"type\": \"add_part\", \"value\": part number}]}. " +
                "Reply with the JSON object only."
    }
}
