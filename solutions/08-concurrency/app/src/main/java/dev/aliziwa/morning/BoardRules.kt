package dev.aliziwa.morning

/**
 * One section of the board. Each section loads, succeeds or fails on its own; a failed weather
 * call is a [Failed] weather section and nothing else.
 */
sealed interface Section<out T> {
    data object Loading : Section<Nothing>
    data class Ready<T>(val value: T) : Section<T>
    data class Failed(val message: String) : Section<Nothing>
}

/** Turns an endpoint's answer into what its section shows. Pure: a value in, a value out, no throw. */
fun <T> ApiResult<T>.toSection(): Section<T> = when (this) {
    is ApiResult.Ok -> Section.Ready(value)
    is ApiResult.ServerError -> Section.Failed("Service error $code")
    ApiResult.NoConnection -> Section.Failed("No connection")
}

/**
 * The one line above the job list: "3 jobs, first at 08:30". Pure: list in, text out.
 * Times are "HH:mm", so the earliest one is the smallest string.
 */
fun jobsHeadline(jobs: List<Job>): String = when (jobs.size) {
    0 -> "No jobs today"
    1 -> "1 job, at ${jobs.first().time}"
    else -> "${jobs.size} jobs, first at ${jobs.minOf { it.time }}"
}
