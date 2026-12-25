package dev.aliziwa.partsbook

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tests the team has today. Both pass. Read them with the README open: neither one sends a
 * request, and neither one has seen a response with an `errors` array.
 */
class PartsQueryTest {

    @Test
    fun `the request body carries the query`() {
        val body = Json.parseToJsonElement(partsRequestBody()).jsonObject

        assertTrue(body["query"]!!.jsonPrimitive.content.contains("parts"))
    }

    @Test
    fun `a page of two parts is parsed`() {
        val body = """
            {"data":{"parts":{"edges":[
              {"node":{"number":"BLT-0003","name":"Hex bolt M3 steel","price":0.10,"stock":0,"supplier":{"name":"Acme Fasteners","leadDays":3}}},
              {"node":{"number":"NUT-0003","name":"Hex nut M3 steel","price":0.35,"stock":11,"supplier":{"name":"Acme Fasteners","leadDays":3}}}
            ]}}}
        """.trimIndent()

        val parts = parseParts(body)

        assertEquals(2, parts.size)
        assertEquals(Part("BLT-0003", "Hex bolt M3 steel", 0.10, 0, Supplier("Acme Fasteners", 3)), parts[0])
        assertEquals("NUT-0003", parts[1].number)
    }
}
