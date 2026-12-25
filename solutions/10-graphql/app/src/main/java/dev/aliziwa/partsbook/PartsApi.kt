package dev.aliziwa.partsbook

import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Talks to the catalog: `POST /graphql` with the query and its variables in the body. Blocking;
 * the caller picks the thread. Every answer goes through [GraphQlResponse], so a 200 with an
 * `errors` array is read as what it is.
 */
class PartsApi(
    private val baseUrl: HttpUrl,
    private val http: OkHttpClient,
) {
    /** One page: [first] parts matching [search], starting after the cursor [after] (null for page 1). */
    fun parts(search: String, first: Int, after: String?): PartsResult {
        val request = Request.Builder()
            .url(baseUrl.newBuilder().addPathSegment("graphql").build())
            .post(partsRequestBody(search, first, after).toRequestBody("application/json".toMediaType()))
            .build()
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            return PartsResult.Failed("No connection")
        }
        return response.use { r ->
            if (!r.isSuccessful) return PartsResult.Failed("Server error ${r.code}")
            try {
                val graphQl = parseGraphQlResponse(r.body.string())
                // Cases 1 and 2 have a `parts` object; case 3 (and a `parts` that is null) has none.
                val connection = graphQl.data?.get("parts") as? JsonObject
                if (connection == null) PartsResult.Failed(graphQl.errors.firstOrNull()?.message ?: BAD_RESPONSE)
                else PartsResult.Loaded(parsePartsPage(connection))
            } catch (e: IllegalArgumentException) {
                // Not JSON (`SerializationException` is a subclass) or JSON of the wrong shape.
                PartsResult.Failed(BAD_RESPONSE)
            }
        }
    }

    private companion object {
        const val BAD_RESPONSE = "Bad response from the catalog"
    }
}
