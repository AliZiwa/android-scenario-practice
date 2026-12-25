package dev.aliziwa.partsbook

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.Base64

/**
 * The catalog behind the fake endpoint: 40 parts and the rules for answering one GraphQL request.
 * A request body goes in, a response body comes out, no HTTP. [FakePartsGraph] wraps it in an
 * OkHttp interceptor for the app; a test can call [answer] directly. Not part of the exercise.
 * Do not change it. It understands one field, `parts(search: String, first: Int, after: String)`,
 * which returns `edges { node { number name price stock supplier { name leadDays } } cursor }` and
 * `pageInfo { hasNextPage endCursor }`. Arguments are read from the `variables` object only. It
 * does not parse GraphQL: a field is in the answer when its name appears anywhere in the query text.
 *  - `first` defaults to 50. Above 100 the answer has `errors` and no `data`.
 *  - A cursor is the base64 of the index of the last item in the page ("19" is `MTk=`).
 *  - `search` matches the number or the name. Case does not matter.
 *  - With `supplierDown`, part `BLT-0017` comes back with `supplier: null` and one entry in `errors`
 *    that has a `path`. The rest of the page is normal. [FakePartsGraph] decides when that happens.
 */
object FakeCatalog {

    data class Row(val number: String, val name: String, val price: Double, val stock: Int, val supplier: String, val leadDays: Int)

    const val BROKEN_PART = "BLT-0017"
    private val SIZES = listOf("M3", "M4", "M5", "M6", "M8", "M10", "M12", "M14", "M16", "M20")

    /** Prefix, name, supplier, lead days. Four families of ten parts, in this order. */
    private val FAMILIES = listOf(
        listOf("BLT", "Hex bolt", "Acme Fasteners", "3"),
        listOf("NUT", "Hex nut", "Acme Fasteners", "3"),
        listOf("WSH", "Flat washer", "Nordic Metal", "7"),
        listOf("BRG", "Ball bearing", "Precision Bearings", "14"),
    )

    /** The first six of each family are steel, the last four brass. Numbers go 0003, 0010, 0017, ... */
    val parts: List<Row> = FAMILIES.flatMapIndexed { f, (prefix, base, supplier, leadDays) ->
        List(10) { k ->
            val name = "$base ${SIZES[k]} ${if (k < 6) "steel" else "brass"}"
            Row("%s-%04d".format(prefix, 3 + k * 7), name, (10 + f * 25 + k * 7) / 100.0, (k * 37 + f * 11) % 200, supplier, leadDays.toInt())
        }
    }

    fun answer(requestBody: String, supplierDown: Boolean): String {
        val root = runCatching { Json.parseToJsonElement(requestBody).jsonObject }.getOrNull()
            ?: return errors("Request body is not JSON")
        val query = root["query"]?.jsonPrimitive?.content ?: return errors("Missing query")
        if (!query.contains("parts")) return errors("Cannot query field. This catalog only has parts")
        val variables = root["variables"] as? JsonObject ?: JsonObject(emptyMap())
        val search = variables.string("search").orEmpty().trim().lowercase()
        val first = variables.string("first")?.toIntOrNull() ?: 50
        val after = variables.string("after")
        if (first > 100) return errors("Variable \"\$first\" must be at most 100")
        val start = if (after == null) 0 else (decodeCursor(after) ?: return errors("Invalid cursor")) + 1
        fun has(field: String) = Regex("\\b$field\\b").containsMatchIn(query)

        val matching = parts.filter { search.isEmpty() || it.number.lowercase().contains(search) || it.name.lowercase().contains(search) }
        val page = matching.drop(start).take(first)
        val errorList = mutableListOf<JsonObject>()
        val edges = buildJsonArray {
            page.forEachIndexed { i, row ->
                add(buildJsonObject {
                    put("node", buildJsonObject {
                        if (has("number")) put("number", row.number)
                        if (has("name")) put("name", row.name)
                        if (has("price")) put("price", row.price)
                        if (has("stock")) put("stock", row.stock)
                        if (has("supplier") && supplierDown && row.number == BROKEN_PART) {
                            put("supplier", JsonNull)
                            errorList += error("supplier service unavailable", listOf("parts", "edges", i, "node", "supplier"))
                        } else if (has("supplier")) {
                            put("supplier", buildJsonObject {
                                if (has("name")) put("name", row.supplier)
                                if (has("leadDays")) put("leadDays", row.leadDays)
                            })
                        }
                    })
                    if (has("cursor")) put("cursor", cursor(start + i))
                })
            }
        }
        val connection = buildJsonObject {
            put("edges", edges)
            if (has("pageInfo")) put("pageInfo", buildJsonObject {
                put("hasNextPage", start + page.size < matching.size)
                put("endCursor", if (page.isEmpty()) JsonNull else JsonPrimitive(cursor(start + page.size - 1)))
            })
        }
        return buildJsonObject {
            put("data", buildJsonObject { put("parts", connection) })
            if (errorList.isNotEmpty()) put("errors", JsonArray(errorList))
        }.toString()
    }

    /** A variable as text, or null when it is missing or JSON null. */
    private fun JsonObject.string(name: String): String? = this[name]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content

    private fun cursor(index: Int): String = Base64.getEncoder().encodeToString(index.toString().toByteArray())

    private fun decodeCursor(cursor: String): Int? = runCatching { String(Base64.getDecoder().decode(cursor)).toInt() }.getOrNull()

    private fun error(message: String, path: List<Any>? = null): JsonObject = buildJsonObject {
        put("message", message)
        if (path != null) put("path", JsonArray(path.map { if (it is Int) JsonPrimitive(it) else JsonPrimitive(it.toString()) }))
    }

    private fun errors(message: String): String = buildJsonObject { put("errors", JsonArray(listOf(error(message)))) }.toString()
}
