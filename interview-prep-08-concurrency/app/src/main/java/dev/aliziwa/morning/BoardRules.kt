package dev.aliziwa.morning

/**
 * The one line above the job list: "3 jobs, first at 08:30". Pure: list in, text out.
 * Times are "HH:mm", so the earliest one is the smallest string.
 */
fun jobsHeadline(jobs: List<Job>): String = when (jobs.size) {
    0 -> "No jobs today"
    1 -> "1 job, at ${jobs.first().time}"
    else -> "${jobs.size} jobs, first at ${jobs.minOf { it.time }}"
}
