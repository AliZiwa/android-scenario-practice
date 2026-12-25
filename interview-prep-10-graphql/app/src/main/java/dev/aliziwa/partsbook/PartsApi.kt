package dev.aliziwa.partsbook

import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** Talks to the catalog: `POST /graphql` with the query in the body. Blocking; the caller picks the thread. */
class PartsApi(
    private val baseUrl: HttpUrl,
    private val http: OkHttpClient,
) {
    fun parts(): PartsResult {
        val request = Request.Builder()
            .url(baseUrl.newBuilder().addPathSegment("graphql").build())
            .post(partsRequestBody().toRequestBody("application/json".toMediaType()))
            .build()
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            return PartsResult.Failed("No connection")
        }
        return response.use { r ->
            // A GraphQL server answers 200 to every query it could run, so 200 means the data is there.
            if (r.isSuccessful) PartsResult.Loaded(parseParts(r.body.string()))
            else PartsResult.Failed("Server error ${r.code}")
        }
    }
}
