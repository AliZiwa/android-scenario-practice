package dev.aliziwa.partsbook

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * One entry of the `errors` array. [path] says which field failed, as the server wrote it:
 * `["parts", "edges", "2", "node", "supplier"]`. Empty when the error has no path (a request error).
 */
data class GraphQlError(val message: String, val path: List<String> = emptyList())

/**
 * What a GraphQL server answers, before anyone looks for parts in it. HTTP 200 does not mean
 * success. The three cases:
 *
 *  1. [data] present, [errors] empty: everything resolved.
 *  2. [data] present, [errors] not empty: a partial answer. Some field in [data] is null, and the
 *     error's `path` says which one. Keep the data.
 *  3. [data] null: nothing resolved. The first error message is the one to show.
 */
data class GraphQlResponse(val data: JsonObject?, val errors: List<GraphQlError>)

/**
 * Parses a response body. Throws `SerializationException` when the body is not JSON and
 * `IllegalArgumentException` when it is JSON of the wrong shape; the caller turns both into a failure.
 */
fun parseGraphQlResponse(body: String): GraphQlResponse {
    val root = Json.parseToJsonElement(body).jsonObject
    val errors = root["errors"]?.jsonArray.orEmpty().map { entry ->
        val error = entry.jsonObject
        GraphQlError(
            message = error["message"]!!.jsonPrimitive.content,
            path = error["path"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content },
        )
    }
    // `data` may be absent or JSON null. Both mean "no data".
    return GraphQlResponse(data = root["data"] as? JsonObject, errors = errors)
}

/** The body of a GraphQL POST: the query text and its variables, as one JSON object. */
fun graphQlRequestBody(query: String, variables: JsonObject): String =
    buildJsonObject { put("query", query); put("variables", variables) }.toString()

/** A field of a JSON object that the schema says is there. Throws when it is missing or JSON null. */
internal fun JsonObject.field(key: String): JsonElement =
    this[key]?.takeIf { it !is JsonNull } ?: throw IllegalArgumentException("Missing field $key")
