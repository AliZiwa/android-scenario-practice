package dev.aliziwa.toolbelt.model

import kotlinx.serialization.json.JsonObject

/*
 * The model boundary. Everything above this file (the agent, the tools, the UI) talks to a
 * LanguageModel and knows nothing about HTTP, API keys or model files. Everything below it
 * (AnthropicModel, OnDeviceModel, ScriptedModel) turns these types into one provider's format.
 */

/** One tool the model may ask for. This is what the model sees; the agent owns the code behind it. */
data class ToolSpec(
    val name: String,
    val description: String,
    val parameters: List<ToolParam> = emptyList(),
)

/** One input field of a tool. [type] is a JSON Schema type: "string", "number", "integer" or "boolean". */
data class ToolParam(
    val name: String,
    val type: String,
    val description: String,
    val required: Boolean = true,
)

/** The model asked the app to run a tool. [id] links the result back to this call. */
data class ToolCall(val id: String, val name: String, val input: JsonObject)

/** What a tool gave back. [isError] tells the model the call failed, so it can try something else. */
data class ToolResult(
    val callId: String,
    val name: String,
    val output: String,
    val isError: Boolean = false,
)

/** The conversation so far, in the app's own terms. */
sealed interface ChatMessage {
    data class User(val text: String) : ChatMessage
    data class Assistant(val text: String?, val toolCalls: List<ToolCall>) : ChatMessage
    data class ToolResults(val results: List<ToolResult>) : ChatMessage
}

/** One request to the model: the standing instructions, the conversation, and the tools on offer. */
data class ModelRequest(
    val system: String,
    val messages: List<ChatMessage>,
    val tools: List<ToolSpec>,
)

/** One reply. Either the model wants tools run ([toolCalls] not empty) or it is done ([text]). */
data class ModelReply(val text: String?, val toolCalls: List<ToolCall> = emptyList()) {
    val wantsTools: Boolean get() = toolCalls.isNotEmpty()
}

/** Anything that stops the model from answering: no network, bad key, unreadable reply. */
class ModelException(message: String, cause: Throwable? = null) : Exception(message, cause)

interface LanguageModel {
    /** Shown on screen so the user knows which model answered. */
    val name: String

    /** One round trip. Throws [ModelException]; never returns a half answer. */
    suspend fun respond(request: ModelRequest): ModelReply
}
