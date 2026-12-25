package dev.aliziwa.dispatchfeed

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/*
 * Pure functions: no coroutines, no sockets, no Android. Each one is tested on its own in
 * FeedRulesTest.
 */

/**
 * Turns one text message into a [DispatchEvent], or null when the text is not an event.
 * The server also sends plain text that is not JSON (the heartbeat `ping`); that is null too.
 */
fun parseEvent(text: String): DispatchEvent? {
    val element = try {
        Json.parseToJsonElement(text)
    } catch (e: SerializationException) {
        return null
    }
    val obj = element as? JsonObject ?: return null
    return try {
        DispatchEvent(
            id = obj["id"]?.jsonPrimitive?.int ?: return null,
            text = obj["text"]?.jsonPrimitive?.content ?: return null,
            at = Instant.parse(obj["at"]?.jsonPrimitive?.content ?: return null),
        )
    } catch (e: IllegalArgumentException) {
        null
    } catch (e: DateTimeParseException) {
        null
    }
}

/** The status line. */
fun statusText(status: ConnectionStatus): String = when (status) {
    ConnectionStatus.Connecting -> "Connecting..."
    ConnectionStatus.Connected -> "Connected"
    is ConnectionStatus.Reconnecting -> "Reconnecting in ${status.inSeconds} s"
    ConnectionStatus.Lost -> "Connection lost"
}

/**
 * How long to wait before reconnecting after [failures] connections in a row that did not open:
 * 1, 2, 4, 8, 16 seconds, then 30 seconds for every attempt after that. The ViewModel resets the
 * count to zero when a connection opens.
 */
fun backoffMs(failures: Int): Long = (1_000L shl failures.coerceIn(0, 5)).coerceAtMost(30_000L)

/** "10:42:13" in the given zone. The zone is a parameter so a test can pass UTC. */
fun timeText(at: Instant, zone: ZoneId): String = TIME.withZone(zone).format(at)

private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
