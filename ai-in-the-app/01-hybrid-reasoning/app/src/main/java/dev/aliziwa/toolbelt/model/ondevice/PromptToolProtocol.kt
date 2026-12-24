package dev.aliziwa.toolbelt.model.ondevice

import dev.aliziwa.toolbelt.model.ChatMessage
import dev.aliziwa.toolbelt.model.ModelReply
import dev.aliziwa.toolbelt.model.ToolCall
import dev.aliziwa.toolbelt.model.ToolSpec
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * Tool calling for a model that has none built in. Pure functions, so they are tested with strings.
 *
 * The idea: tell the model about the tools in plain text, ask it to reply with one JSON object,
 * and read that object back. A small on-device model follows this most of the time, not always, so
 * [parse] is forgiving: it finds the first JSON object in the text, and if there is none it treats
 * the whole text as the final answer.
 */
object PromptToolProtocol {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** The standing instructions plus the tool list and the reply format. */
    fun systemPrompt(system: String, tools: List<ToolSpec>): String = buildString {
        appendLine(system)
        appendLine()
        if (tools.isNotEmpty()) {
            appendLine("You can use these tools:")
            for (tool in tools) {
                append("- ").append(tool.name).append(": ").append(tool.description)
                if (tool.parameters.isNotEmpty()) {
                    append(" Input fields: ")
                    append(tool.parameters.joinToString("; ") { p ->
                        "${p.name} (${p.type}${if (p.required) "" else ", optional"}): ${p.description}"
                    })
                }
                appendLine()
            }
            appendLine()
        }
        appendLine("Reply with exactly one JSON object and nothing else, no code fences.")
        appendLine("""To use a tool: {"thought": "<why>", "tool": "<tool name>", "input": {<fields>}}""")
        appendLine("""To give the final answer: {"thought": "<why>", "answer": "<the answer>"}""")
        append("Use one tool at a time. After a tool result, decide the next step.")
    }

    /** The conversation as a transcript the model can read. Tool results are labelled as such. */
    fun transcript(messages: List<ChatMessage>): String = buildString {
        for (message in messages) {
            when (message) {
                is ChatMessage.User -> appendLine("User: ${message.text}")
                is ChatMessage.Assistant -> {
                    if (message.toolCalls.isEmpty()) {
                        appendLine("Assistant: ${message.text.orEmpty()}")
                    } else {
                        for (call in message.toolCalls) {
                            appendLine("Assistant: {\"thought\": ${JsonPrimitive(message.text.orEmpty())}, \"tool\": \"${call.name}\", \"input\": ${call.input}}")
                        }
                    }
                }
                is ChatMessage.ToolResults -> for (result in message.results) {
                    val label = if (result.isError) "Tool ${result.name} failed" else "Tool ${result.name} returned"
                    appendLine("$label: ${result.output}")
                }
            }
        }
        append("Assistant:")
    }

    /**
     * Reads the model's text. A `tool` field gives one [ToolCall] with [callId]. An `answer` field
     * gives the answer. No JSON at all: the text is the answer. JSON with neither field: the thought
     * or the raw text is the answer, so the loop ends instead of spinning.
     */
    fun parse(text: String, callId: String): ModelReply {
        val objectText = firstJsonObject(text) ?: return ModelReply(text = text.trim())
        val obj = try {
            json.parseToJsonElement(objectText).jsonObject
        } catch (e: SerializationException) {
            return ModelReply(text = text.trim())
        } catch (e: IllegalArgumentException) {
            return ModelReply(text = text.trim())
        }
        val thought = obj.text("thought")
        val tool = obj.text("tool")
        if (!tool.isNullOrBlank()) {
            val input = obj["input"] as? JsonObject ?: JsonObject(emptyMap())
            return ModelReply(text = thought, toolCalls = listOf(ToolCall(callId, tool, input)))
        }
        val answer = obj.text("answer")
        return ModelReply(text = (answer ?: thought ?: text).trim())
    }

    /** The substring from the first `{` to its matching `}`, or null. Fences and prose around it are ignored. */
    internal fun firstJsonObject(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            when {
                escaped -> escaped = false
                c == '\\' && inString -> escaped = true
                c == '"' -> inString = !inString
                inString -> Unit
                c == '{' -> depth++
                c == '}' -> {
                    depth--
                    if (depth == 0) return text.substring(start, i + 1)
                }
            }
        }
        return null
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content
}
