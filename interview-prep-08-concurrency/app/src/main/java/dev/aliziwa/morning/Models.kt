package dev.aliziwa.morning

import kotlinx.serialization.Serializable

/** What `GET /v1/profile` answers: who is working today and which van they drive. */
@Serializable
data class Profile(val name: String, val van: String)

/** One row of `GET /v1/jobs/today`. [time] is "HH:mm". */
@Serializable
data class Job(val id: String, val customer: String, val address: String, val time: String)

/** What `GET /v1/weather` answers. */
@Serializable
data class Weather(val temperatureC: Int, val condition: String)

/**
 * The result of one call to the board service. The ViewModel sees one of these and never sees HTTP.
 * `T` is what the endpoint answers on success. A failure is a value, not an exception.
 */
sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data class ServerError(val code: Int) : ApiResult<Nothing>
    data object NoConnection : ApiResult<Nothing>
}
