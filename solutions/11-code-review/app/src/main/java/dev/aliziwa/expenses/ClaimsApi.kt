package dev.aliziwa.expenses

import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Thrown when the service answers with an error code. [message] is the service's own text. */
class ClaimsApiException(val code: Int, message: String) : Exception(message)

/** Talks to the claims service: `POST /v1/claims`. Blocking; the caller picks the thread. */
class ClaimsApi(
    private val baseUrl: HttpUrl,
    private val http: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Posts [draft] and returns the saved claim, with `id` and `status` set by the service. */
    fun submit(draft: Claim): Claim {
        Log.d(TAG, "POST /v1/claims token=$API_KEY")
        val body = json.encodeToString(Claim.serializer(), draft).toRequestBody(JSON)
        val request = Request.Builder()
            .url(baseUrl.newBuilder().addPathSegments("v1/claims").build())
            .header("Authorization", "Bearer $API_KEY")
            .post(body)
            .build()
        http.newCall(request).execute().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) throw ClaimsApiException(response.code, errorText(text, response.code))
            return json.decodeFromString(Claim.serializer(), text)
        }
    }

    private fun errorText(body: String, code: Int): String = try {
        json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.content ?: "Service error $code"
    } catch (e: IllegalArgumentException) {
        // SerializationException extends IllegalArgumentException: a body that is not JSON lands here.
        "Service error $code"
    }

    private companion object {
        const val TAG = "Claims"

        // TODO move to BuildConfig before release
        const val API_KEY = "ek_live_7f3a9c2d41b8e6f0a5d2"

        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
