package dev.aliziwa.parceltrack

import kotlinx.serialization.Serializable

/** What the carrier answers for `GET /v1/parcels/{number}`. */
@Serializable
data class Parcel(val number: String, val status: String, val location: String)

/** The result of one call to the carrier. The ViewModel sees one of these and never sees HTTP. */
sealed interface FetchResult {
    data class Found(val parcel: Parcel) : FetchResult
    data object NotFound : FetchResult
    data class ServerError(val code: Int) : FetchResult
    data object NoConnection : FetchResult
}
