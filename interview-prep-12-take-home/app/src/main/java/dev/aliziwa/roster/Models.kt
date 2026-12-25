package dev.aliziwa.roster

import kotlinx.serialization.Serializable

/** The only week the fake service knows. The ViewModel asks for this one. */
const val THIS_WEEK = "2026-W52"

/**
 * One shift, as the service answers it in `GET /v1/shifts?week=...`.
 * [date] is an ISO date ("2026-12-21"), [start] and [end] are "HH:mm".
 * [swappable] is true when the technician may ask a colleague to take the shift.
 */
@Serializable
data class Shift(
    val id: String,
    val date: String,
    val start: String,
    val end: String,
    val technician: String,
    val swappable: Boolean,
)

/** The body of `POST /v1/shifts/{id}/swap`: the colleague who should take the shift. */
@Serializable
data class SwapRequest(val with: String)

/** The result of loading the week. The ViewModel sees one of these and never sees HTTP. */
sealed interface ShiftsResult {
    data class Loaded(val shifts: List<Shift>) : ShiftsResult
    data class ServerError(val code: Int) : ShiftsResult
    data object NoConnection : ShiftsResult
}

/** The result of one swap request. */
sealed interface SwapResult {
    /** `200`, the service recorded the request. */
    data object Requested : SwapResult

    /** `409`, another technician took the shift first. */
    data object AlreadySwapped : SwapResult

    data class ServerError(val code: Int) : SwapResult
    data object NoConnection : SwapResult
}
