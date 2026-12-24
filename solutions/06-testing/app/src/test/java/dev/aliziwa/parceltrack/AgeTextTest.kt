package dev.aliziwa.parceltrack

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** One base instant, one assert per boundary. No clock, no coroutines, no Android. */
class AgeTextTest {

    private val updatedAt = Instant.parse("2026-12-24T10:00:00Z")

    private fun after(d: Duration) = ageText(updatedAt, updatedAt.plus(d))

    @Test
    fun `under a minute is just now`() {
        assertEquals("just now", after(Duration.ZERO))
        assertEquals("just now", after(Duration.ofSeconds(59)))
    }

    @Test
    fun `one minute is singular`() {
        assertEquals("1 minute ago", after(Duration.ofSeconds(60)))
        assertEquals("1 minute ago", after(Duration.ofSeconds(119)))
    }

    @Test
    fun `two to fifty-nine minutes are plural`() {
        assertEquals("2 minutes ago", after(Duration.ofSeconds(120)))
        assertEquals("59 minutes ago", after(Duration.ofMinutes(59)))
    }

    @Test
    fun `one hour is singular`() {
        assertEquals("1 hour ago", after(Duration.ofMinutes(60)))
        assertEquals("1 hour ago", after(Duration.ofMinutes(119)))
    }

    @Test
    fun `two hours and more are plural`() {
        assertEquals("2 hours ago", after(Duration.ofMinutes(120)))
        assertEquals("27 hours ago", after(Duration.ofHours(27)))
    }

    @Test
    fun `a clock that went backwards still says just now`() {
        assertEquals("just now", ageText(updatedAt, updatedAt.minus(Duration.ofMinutes(5))))
    }
}
