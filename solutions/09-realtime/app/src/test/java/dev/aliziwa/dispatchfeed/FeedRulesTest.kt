package dev.aliziwa.dispatchfeed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/**
 * Tests for the pure functions in `FeedRules.kt`. The first six are the tests the team had; the
 * last three are for `backoffMs` and the new status, added with fix 1.
 */
class FeedRulesTest {

    @Test
    fun `a dispatch event is parsed`() {
        val event = parseEvent("""{"id":7,"text":"Job J-43 assigned to van 7","at":"2026-12-24T10:00:00Z"}""")

        assertEquals(DispatchEvent(7, "Job J-43 assigned to van 7", Instant.parse("2026-12-24T10:00:00Z")), event)
    }

    @Test
    fun `text that is not JSON is not an event`() {
        assertNull(parseEvent("ping"))
        assertNull(parseEvent(""))
    }

    @Test
    fun `a JSON object without the three fields is not an event`() {
        assertNull(parseEvent("""{"type":"hello"}"""))
        assertNull(parseEvent("""{"id":"seven","text":"x","at":"2026-12-24T10:00:00Z"}"""))
        assertNull(parseEvent("""[1,2,3]"""))
    }

    @Test
    fun `a bad timestamp is not an event`() {
        assertNull(parseEvent("""{"id":7,"text":"x","at":"yesterday"}"""))
    }

    @Test
    fun `the status line reads as plain words`() {
        assertEquals("Connecting...", statusText(ConnectionStatus.Connecting))
        assertEquals("Connected", statusText(ConnectionStatus.Connected))
        assertEquals("Connection lost", statusText(ConnectionStatus.Lost))
    }

    @Test
    fun `the event time shows hours, minutes and seconds in the given zone`() {
        assertEquals("10:42:13", timeText(Instant.parse("2026-12-24T10:42:13Z"), ZoneOffset.UTC))
        assertEquals("12:42:13", timeText(Instant.parse("2026-12-24T10:42:13Z"), ZoneOffset.ofHours(2)))
    }

    // Fix 1: the backoff and its status line.

    @Test
    fun `the wait doubles from one second`() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L), (0..4).map(::backoffMs))
    }

    @Test
    fun `the wait is capped at 30 seconds`() {
        assertEquals(30_000L, backoffMs(5))
        assertEquals(30_000L, backoffMs(6))
        assertEquals(30_000L, backoffMs(100))
        assertEquals(1_000L, backoffMs(-1))
    }

    @Test
    fun `the status line shows the wait in seconds`() {
        assertEquals("Reconnecting in 4 s", statusText(ConnectionStatus.Reconnecting(4)))
        assertEquals("Reconnecting in 30 s", statusText(ConnectionStatus.Reconnecting(30)))
    }
}
