package dev.aliziwa.partsbook

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The query text, the request body, and the page parser. The page bodies come from
 * [FakeCatalog.answer], the same code that answers the app, so these tests also pin the fake.
 */
class PartsQueryTest {

    private fun connection(body: String): JsonObject =
        parseGraphQlResponse(body).data!!["parts"]!!.jsonObject

    @Test
    fun `the request body carries the search, the page size and the cursor as variables`() {
        val body = Json.parseToJsonElement(partsRequestBody("steel", 20, "MTk=")).jsonObject
        val variables = body["variables"]!!.jsonObject

        assertEquals("steel", variables["search"]!!.jsonPrimitive.content)
        assertEquals("20", variables["first"]!!.jsonPrimitive.content)
        assertEquals("MTk=", variables["after"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, Json.parseToJsonElement(partsRequestBody("", 20, null)).jsonObject["variables"]!!.jsonObject["after"])
    }

    @Test
    fun `the query asks for what the screen shows and nothing more`() {
        assertTrue(PARTS_QUERY.contains("\$search") && PARTS_QUERY.contains("\$first") && PARTS_QUERY.contains("\$after"))
        assertTrue(PARTS_QUERY.contains("pageInfo { hasNextPage endCursor }"))
        assertTrue(PARTS_QUERY.contains("supplier { name }"))
        assertFalse(PARTS_QUERY.contains("leadDays"))
    }

    @Test
    fun `a page is parsed with its parts and its page info`() {
        val page = parsePartsPage(connection(FakeCatalog.answer(partsRequestBody("", 20, null), supplierDown = false)))

        assertEquals(20, page.parts.size)
        assertEquals(Part("BLT-0003", "Hex bolt M3 steel", 0.10, 0, "Acme Fasteners"), page.parts[0])
        assertTrue(page.hasNextPage)
        assertEquals("MTk=", page.endCursor)
    }

    @Test
    fun `a null supplier becomes a null supplier name and the other parts are untouched`() {
        val page = parsePartsPage(connection(FakeCatalog.answer(partsRequestBody("", 20, null), supplierDown = true)))

        assertEquals(20, page.parts.size)
        assertEquals("BLT-0017", page.parts[2].number)
        assertNull(page.parts[2].supplierName)
        assertEquals("supplier unknown", page.parts[2].supplierLabel)
        assertEquals("Acme Fasteners", page.parts[1].supplierName)
        assertEquals("Acme Fasteners", page.parts[1].supplierLabel)
    }

    @Test
    fun `an empty page has no next page and no cursor`() {
        val page = parsePartsPage(connection(FakeCatalog.answer(partsRequestBody("nothing like this", 20, null), supplierDown = false)))

        assertTrue(page.parts.isEmpty())
        assertFalse(page.hasNextPage)
        assertNull(page.endCursor)
    }
}
