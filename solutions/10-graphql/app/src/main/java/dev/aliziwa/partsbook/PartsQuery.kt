package dev.aliziwa.partsbook

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * The one query the app sends. The three arguments are variables (`$search`, `$first`, `$after`),
 * so the query text never changes and the values travel in the `variables` object. The field
 * selection is what the screen shows and nothing more: `leadDays` is gone, and `pageInfo` is in,
 * because "Load more" needs `hasNextPage` and `endCursor`. (In a Kotlin raw string, `${'$'}` is
 * how you write one dollar sign.)
 */
const val PARTS_QUERY = """
query Parts(${'$'}search: String, ${'$'}first: Int!, ${'$'}after: String) {
  parts(search: ${'$'}search, first: ${'$'}first, after: ${'$'}after) {
    edges {
      node { number name price stock supplier { name } }
    }
    pageInfo { hasNextPage endCursor }
  }
}
"""

/** The body of a GraphQL POST for one page. [after] is null for the first page. */
fun partsRequestBody(search: String, first: Int, after: String?): String = graphQlRequestBody(
    query = PARTS_QUERY,
    variables = buildJsonObject {
        put("search", search)
        put("first", first)
        put("after", after)
    },
)

/**
 * Reads one page out of the `parts` connection object. A null `supplier` becomes a null
 * [Part.supplierName]; that is what a partial error looks like once the data is kept.
 */
fun parsePartsPage(connection: JsonObject): PartsPage {
    val parts = connection.field("edges").jsonArray.map { edge ->
        val node = edge.jsonObject.field("node").jsonObject
        Part(
            number = node.field("number").jsonPrimitive.content,
            name = node.field("name").jsonPrimitive.content,
            price = node.field("price").jsonPrimitive.double,
            stock = node.field("stock").jsonPrimitive.int,
            supplierName = (node["supplier"] as? JsonObject)?.field("name")?.jsonPrimitive?.content,
        )
    }
    val pageInfo = connection.field("pageInfo").jsonObject
    return PartsPage(
        parts = parts,
        hasNextPage = pageInfo.field("hasNextPage").jsonPrimitive.boolean,
        endCursor = (pageInfo["endCursor"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
    )
}
