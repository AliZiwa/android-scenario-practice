package dev.aliziwa.dispatchfeed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/**
 * Tests for the pure functions in `FeedRules.kt`. These are the tests the team has today. They
 * pass before and after the exercise. The ViewModel has no tests yet; that is part of the exercise.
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
}
