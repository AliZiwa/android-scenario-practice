package dev.aliziwa.fieldnote

import kotlinx.serialization.json.Json

/**
 * Wraps model text the way the real service does: `{"output": "<text>", "warnings": [...]}`.
 * Use it as the body of a MockResponse. `output` is a string, so cut-off or wrong JSON inside it
 * is a valid service reply with a bad model answer, which is exactly the case to test.
 */
fun serviceReply(output: String, warnings: List<String> = emptyList()): String =
    Json.encodeToString(SummaryResponse.serializer(), SummaryResponse(output, warnings))
