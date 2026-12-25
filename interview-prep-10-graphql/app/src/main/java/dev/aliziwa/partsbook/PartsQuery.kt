package dev.aliziwa.partsbook

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * The one query the app sends. GraphQL has one endpoint, `POST /graphql`, and the query text says
 * which fields come back. This query asks for every part in the catalog and every field of each.
 */
const val PARTS_QUERY = """
{
  parts {
    edges {
      node { number name price stock supplier { name leadDays } }
    }
  }
}
"""

/** The body of a GraphQL POST: a JSON object with the query text. */
fun partsRequestBody(): String = buildJsonObject { put("query", PARTS_QUERY) }.toString()

/** Reads the parts out of a response body. */
fun parseParts(body: String): List<Part> {
    val root = Json.parseToJsonElement(body).jsonObject
    val data = root["data"]?.jsonObject ?: return emptyList()
    return data["parts"]!!.jsonObject["edges"]!!.jsonArray.map { edge ->
        val node = edge.jsonObject["node"]!!.jsonObject
        val supplier = node["supplier"] as? JsonObject
        Part(
            number = node.string("number"),
            name = node.string("name"),
            price = node["price"]!!.jsonPrimitive.double,
            stock = node["stock"]!!.jsonPrimitive.int,
            // The catalog schema says every part has a supplier.
            supplier = Supplier(name = supplier!!.string("name"), leadDays = supplier["leadDays"]!!.jsonPrimitive.int),
        )
    }
}

private fun JsonObject.string(key: String): String = this[key]!!.jsonPrimitive.content
