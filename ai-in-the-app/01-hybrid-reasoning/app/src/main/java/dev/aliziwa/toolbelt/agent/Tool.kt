package dev.aliziwa.toolbelt.agent

import dev.aliziwa.toolbelt.model.ToolSpec
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

/** A tool the agent can run for the model. The model sees [spec]; the agent calls [run]. */
interface Tool {
    val spec: ToolSpec

    /**
     * Runs the tool. [input] is whatever the model sent and is not trusted: read each field with
     * [requireString] or [optionalString], which throw [ToolException] on a missing or wrong field.
     * The returned text goes back to the model as the tool result.
     */
    suspend fun run(input: JsonObject): String
}

/** A tool could not do what was asked. The message goes back to the model as an error result. */
class ToolException(message: String) : Exception(message)

/** Reads a required text field from the model's input, or throws a [ToolException] the model can read. */
fun JsonObject.requireString(field: String): String {
    val value = this[field] ?: throw ToolException("Missing input field '$field'.")
    val primitive = value as? JsonPrimitive ?: throw ToolException("Input field '$field' must be a string.")
    return primitive.jsonPrimitive.content.trim().ifEmpty { throw ToolException("Input field '$field' is empty.") }
}

fun JsonObject.optionalString(field: String): String? =
    (this[field] as? JsonPrimitive)?.jsonPrimitive?.content?.trim()?.ifEmpty { null }
