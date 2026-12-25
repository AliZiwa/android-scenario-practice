package dev.aliziwa.roster

import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * The two endpoints of the roster service. Your ViewModel talks to this interface, so a test can
 * pass a fake whose functions `delay` in virtual time instead of going through OkHttp.
 *
 * The functions are `suspend` so a fake can wait without blocking. [HttpRosterApi] blocks inside
 * (OkHttp's `execute`), so call it under `withContext(io)` with an injected dispatcher.
 *
 * [simulateOffline] adds the header `X-Simulate: offline` to the request. The fake service answers
 * that header with a dropped connection, which arrives here as `NoConnection`.
 */
interface RosterApi {
    /** `GET /v1/shifts?week={week}`. */
    suspend fun shifts(week: String, simulateOffline: Boolean): ShiftsResult

    /** `POST /v1/shifts/{shiftId}/swap` with [request] as the JSON body. */
    suspend fun requestSwap(shiftId: String, request: SwapRequest, simulateOffline: Boolean): SwapResult
}

/**
 * The real implementation over OkHttp. Blocking; the caller picks the thread. Complete and not
 * part of the exercise. You do not need to change it.
 */
class HttpRosterApi(
    private val baseUrl: HttpUrl,
    private val http: OkHttpClient,
) : RosterApi {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun shifts(week: String, simulateOffline: Boolean): ShiftsResult {
        val url = baseUrl.newBuilder().addPathSegments("v1/shifts").addQueryParameter("week", week).build()
        val builder = Request.Builder().url(url).get()
        if (simulateOffline) builder.header("X-Simulate", "offline")
        val response = try {
            http.newCall(builder.build()).execute()
        } catch (e: IOException) {
            return ShiftsResult.NoConnection
        }
        return response.use { r ->
            when {
                !r.isSuccessful -> ShiftsResult.ServerError(r.code)
                else -> try {
                    ShiftsResult.Loaded(json.decodeFromString(ListSerializer(Shift.serializer()), r.body.string()))
                } catch (e: SerializationException) {
                    ShiftsResult.ServerError(r.code)
                } catch (e: IllegalArgumentException) {
                    ShiftsResult.ServerError(r.code)
                }
            }
        }
    }

    override suspend fun requestSwap(shiftId: String, request: SwapRequest, simulateOffline: Boolean): SwapResult {
        val url = baseUrl.newBuilder().addPathSegments("v1/shifts").addPathSegment(shiftId).addPathSegment("swap").build()
        val body = json.encodeToString(SwapRequest.serializer(), request).toRequestBody("application/json".toMediaType())
        val builder = Request.Builder().url(url).post(body)
        if (simulateOffline) builder.header("X-Simulate", "offline")
        val response = try {
            http.newCall(builder.build()).execute()
        } catch (e: IOException) {
            return SwapResult.NoConnection
        }
        return response.use { r ->
            when {
                r.code == 409 -> SwapResult.AlreadySwapped
                !r.isSuccessful -> SwapResult.ServerError(r.code)
                else -> SwapResult.Requested
            }
        }
    }
}
