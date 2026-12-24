package dev.aliziwa.parceltrack

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Talks to the carrier: `GET /v1/parcels/{number}`. Blocking; the caller picks the thread.
 * This class is already testable on its own and is not part of the exercise.
 */
class TrackingApi(
    private val baseUrl: HttpUrl,
    private val http: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun fetch(number: String): FetchResult {
        val request = Request.Builder()
            .url(baseUrl.newBuilder().addPathSegments("v1/parcels").addPathSegment(number).build())
            .get()
            .build()
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            return FetchResult.NoConnection
        }
        return response.use { r ->
            when {
                r.code == 404 -> FetchResult.NotFound
                !r.isSuccessful -> FetchResult.ServerError(r.code)
                else -> try {
                    FetchResult.Found(json.decodeFromString(Parcel.serializer(), r.body.string()))
                } catch (e: SerializationException) {
                    FetchResult.ServerError(r.code)
                } catch (e: IllegalArgumentException) {
                    FetchResult.ServerError(r.code)
                }
            }
        }
    }
}
