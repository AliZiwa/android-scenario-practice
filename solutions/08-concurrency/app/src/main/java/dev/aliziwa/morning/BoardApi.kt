package dev.aliziwa.morning

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * The three endpoints of the board service. The ViewModel talks to this interface, so a test can
 * pass a fake whose functions `delay` in virtual time.
 *
 * The functions are `suspend` so a fake can wait without blocking. [HttpBoardApi] blocks inside
 * (OkHttp's `execute`), so the ViewModel calls it under `withContext(io)`.
 */
interface BoardApi {
    /** `GET /v1/profile`. */
    suspend fun profile(): ApiResult<Profile>

    /** `GET /v1/jobs/today`. */
    suspend fun jobsToday(): ApiResult<List<Job>>

    /** `GET /v1/weather`. With [simulateOutage] the request carries `X-Simulate: weather-down`. */
    suspend fun weather(simulateOutage: Boolean): ApiResult<Weather>
}

/**
 * The real implementation over OkHttp. Blocking; the caller picks the thread. Already testable on
 * its own (see `HttpBoardApiTest`) and not part of the exercise.
 */
class HttpBoardApi(
    private val baseUrl: HttpUrl,
    private val http: OkHttpClient,
) : BoardApi {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun profile(): ApiResult<Profile> = get("v1/profile", Profile.serializer())

    override suspend fun jobsToday(): ApiResult<List<Job>> = get("v1/jobs/today", ListSerializer(Job.serializer()))

    override suspend fun weather(simulateOutage: Boolean): ApiResult<Weather> =
        get("v1/weather", Weather.serializer(), simulate = if (simulateOutage) "weather-down" else null)

    private fun <T> get(path: String, serializer: KSerializer<T>, simulate: String? = null): ApiResult<T> {
        val builder = Request.Builder()
            .url(baseUrl.newBuilder().addPathSegments(path).build())
            .get()
        if (simulate != null) builder.header("X-Simulate", simulate)
        val response = try {
            http.newCall(builder.build()).execute()
        } catch (e: IOException) {
            return ApiResult.NoConnection
        }
        return response.use { r ->
            when {
                !r.isSuccessful -> ApiResult.ServerError(r.code)
                else -> try {
                    ApiResult.Ok(json.decodeFromString(serializer, r.body.string()))
                } catch (e: SerializationException) {
                    ApiResult.ServerError(r.code)
                } catch (e: IllegalArgumentException) {
                    ApiResult.ServerError(r.code)
                }
            }
        }
    }
}
