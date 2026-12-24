package dev.aliziwa.parceltrack

import java.time.Duration
import java.time.Instant

/**
 * How long ago [updatedAt] was, as the screen shows it. A pure function: both instants come in as
 * parameters, so the test picks the clock and no test has to wait.
 *
 * Under 60 seconds: "just now". 1 minute: "1 minute ago". 2 to 59 minutes: "N minutes ago".
 * 60 to 119 minutes: "1 hour ago". After that: "N hours ago". A [now] before [updatedAt] counts as zero.
 */
fun ageText(updatedAt: Instant, now: Instant): String {
    val minutes = Duration.between(updatedAt, now).toMinutes().coerceAtLeast(0)
    val hours = minutes / 60
    return when {
        minutes < 1 -> "just now"
        minutes == 1L -> "1 minute ago"
        minutes < 60 -> "$minutes minutes ago"
        hours == 1L -> "1 hour ago"
        else -> "$hours hours ago"
    }
}
