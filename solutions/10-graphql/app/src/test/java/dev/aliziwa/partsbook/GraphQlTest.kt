package dev.aliziwa.partsbook

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The three shapes a GraphQL answer can have, plus the two ways a body can be no answer at all. */
class GraphQlTest {

    @Test
    fun `data only - data is present and errors is empty`() {
        val response = parseGraphQlResponse("""{"data":{"parts":{"edges":[]}}}""")

        assertNotNull(response.data)
        assertTrue(response.errors.isEmpty())
    }

    @Test
    fun `data with errors - both are kept and the path is read`() {
        val response = parseGraphQlResponse(
            """{"data":{"parts":{"edges":[]}},"errors":[{"message":"supplier service unavailable","path":["parts","edges",2,"node","supplier"]}]}""",
        )

        assertNotNull(response.data)
        assertEquals(listOf(GraphQlError("supplier service unavailable", listOf("parts", "edges", "2", "node", "supplier"))), response.errors)
    }

    @Test
    fun `errors only - data is null and the message is there`() {
        val response = parseGraphQlResponse("""{"errors":[{"message":"Variable \"${'$'}first\" must be at most 100"}]}""")

        assertNull(response.data)
        assertEquals("Variable \"\$first\" must be at most 100", response.errors.single().message)
        assertTrue(response.errors.single().path.isEmpty())
    }

    @Test
    fun `data that is JSON null counts as no data`() {
        val response = parseGraphQlResponse("""{"data":null,"errors":[{"message":"boom"}]}""")

        assertNull(response.data)
        assertEquals("boom", response.errors.single().message)
    }

    @Test
    fun `a body that is not JSON throws, a JSON array throws too`() {
        assertThrows(SerializationException::class.java) { parseGraphQlResponse("<html>502 Bad Gateway</html>") }
        assertThrows(IllegalArgumentException::class.java) { parseGraphQlResponse("[1, 2, 3]") }
    }

    @Test
    fun `the request body is one JSON object with the query and the variables`() {
        val body = Json.parseToJsonElement(graphQlRequestBody("{ parts { edges { node { number } } } }", Json.parseToJsonElement("""{"first":5}""").jsonObject)).jsonObject

        assertEquals("{ parts { edges { node { number } } } }", body["query"]!!.jsonPrimitive.content)
        assertEquals("5", body["variables"]!!.jsonObject["first"]!!.jsonPrimitive.content)
    }
}
