package dev.aliziwa.fieldnote

import kotlinx.serialization.Serializable

/** What the app sends to `POST /v1/summaries`. */
@Serializable
data class SummaryRequest(val messages: List<Message>)

/** One chat message. `role` is "system" (our instructions) or "user" (the note). */
@Serializable
data class Message(val role: String, val content: String)

/**
 * What the service answers. `output` is text written by the model. We ask the model to write JSON
 * in the shape of [ModelOutput], but nothing guarantees that it does.
 */
@Serializable
data class SummaryResponse(val output: String, val warnings: List<String> = emptyList())

/** The JSON we ask the model to write inside `output`. */
@Serializable
data class ModelOutput(val summary: String, val actions: List<ModelAction> = emptyList())

/** One action the model wants the app to take, for example `{"type": "add_part", "value": "TAP-0210"}`. */
@Serializable
data class ModelAction(val type: String, val value: String = "")
