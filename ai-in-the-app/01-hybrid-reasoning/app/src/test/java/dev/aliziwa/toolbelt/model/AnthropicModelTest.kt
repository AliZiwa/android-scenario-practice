package dev.aliziwa.toolbelt.model

import dev.aliziwa.toolbelt.model.anthropic.AnthropicModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The frontier backend against MockWebServer: what it sends, and how it reads what comes back. */
@OptIn(ExperimentalCoroutinesApi::class)
class AnthropicModelTest {

    private val server = MockWebServer()

    @Before
    fun start() {
        server.start()
    }

    @After
    fun stop() {
        server.shutdown()
    }

    private fun TestScope.model() = AnthropicModel(
        apiKey = "sk-test",
        http = OkHttpClient(),
        baseUrl = server.url("/"),
        modelId = "claude-test",
        io = StandardTestDispatcher(testScheduler),
    )

    private val tools = listOf(
        ToolSpec("part_price", "Price of a part.", listOf(ToolParam("part_number", "string", "The part number."))),
        ToolSpec("today", "Today's date."),
    )

    /** Runs [block] and returns the [ModelException] it threw. Fails the test if it did not throw. */
    private suspend fun failure(block: suspend () -> Unit): ModelException {
        try {
            block()
        } catch (e: ModelException) {
            return e
        }
        throw AssertionError("Expected a ModelException")
    }

    private fun reply(vararg blocks: String) = MockResponse().setBody(
        """{"id":"msg_1","type":"message","role":"assistant","model":"claude-test",
           "content":[${blocks.joinToString(",")}],"stop_reason":"end_turn","usage":{"input_tokens":1,"output_tokens":1}}""",
    )

    @Test
    fun `the request carries key, version, system, messages and tool schemas`() = runTest {
        server.enqueue(reply("""{"type":"text","text":"Hello."}"""))
        val request = ModelRequest(
            system = "Be brief.",
            messages = listOf(ChatMessage.User("Hi")),
            tools = tools,
        )

        model().respond(request)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/v1/messages", recorded.path)
        assertEquals("sk-test", recorded.getHeader("x-api-key"))
        assertEquals(AnthropicModel.API_VERSION, recorded.getHeader("anthropic-version"))
        val body = Json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals("claude-test", body["model"]!!.jsonPrimitive.content)
        assertEquals("Be brief.", body["system"]!!.jsonPrimitive.content)
        val messages = body["messages"]!!.jsonArray
        assertEquals("user", messages[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("Hi", messages[0].jsonObject["content"]!!.jsonPrimitive.content)
        val schema = body["tools"]!!.jsonArray[0].jsonObject
        assertEquals("part_price", schema["name"]!!.jsonPrimitive.content)
        val inputSchema = schema["input_schema"]!!.jsonObject
        assertEquals("object", inputSchema["type"]!!.jsonPrimitive.content)
        assertEquals("string", inputSchema["properties"]!!.jsonObject["part_number"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("part_number", inputSchema["required"]!!.jsonArray[0].jsonPrimitive.content)
        assertEquals(0, body["tools"]!!.jsonArray[1].jsonObject["input_schema"]!!.jsonObject["required"]!!.jsonArray.size)
    }

    @Test
    fun `a tool_use block becomes a tool call with its id and input`() = runTest {
        server.enqueue(
            reply(
                """{"type":"text","text":"I will look it up."}""",
                """{"type":"tool_use","id":"toolu_1","name":"part_price","input":{"part_number":"TAP-0210"}}""",
            ),
        )

        val reply = model().respond(ModelRequest("s", listOf(ChatMessage.User("Price?")), tools))

        assertEquals("I will look it up.", reply.text)
        assertEquals(1, reply.toolCalls.size)
        assertEquals("toolu_1", reply.toolCalls[0].id)
        assertEquals("part_price", reply.toolCalls[0].name)
        assertEquals("TAP-0210", reply.toolCalls[0].input["part_number"]!!.jsonPrimitive.content)
        assertTrue(reply.wantsTools)
    }

    @Test
    fun `assistant and tool result messages are sent back in the API's shape`() = runTest {
        server.enqueue(reply("""{"type":"text","text":"24.50 USD."}"""))
        val input = buildJsonObject { put("part_number", "TAP-0210") }
        val history = listOf(
            ChatMessage.User("Price?"),
            ChatMessage.Assistant("I will look it up.", listOf(ToolCall("toolu_1", "part_price", input))),
            ChatMessage.ToolResults(listOf(ToolResult("toolu_1", "part_price", "TAP-0210: 24.50 USD each"))),
        )

        val reply = model().respond(ModelRequest("s", history, tools))

        assertEquals("24.50 USD.", reply.text)
        assertTrue(reply.toolCalls.isEmpty())
        val messages = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject["messages"]!!.jsonArray
        val assistant = messages[1].jsonObject
        assertEquals("assistant", assistant["role"]!!.jsonPrimitive.content)
        val blocks = assistant["content"]!!.jsonArray
        assertEquals("text", blocks[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("tool_use", blocks[1].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("toolu_1", blocks[1].jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals(input, blocks[1].jsonObject["input"]!!.jsonObject)
        val result = messages[2].jsonObject
        assertEquals("user", result["role"]!!.jsonPrimitive.content)
        val resultBlock = result["content"]!!.jsonArray[0].jsonObject
        assertEquals("tool_result", resultBlock["type"]!!.jsonPrimitive.content)
        assertEquals("toolu_1", resultBlock["tool_use_id"]!!.jsonPrimitive.content)
        assertEquals("TAP-0210: 24.50 USD each", resultBlock["content"]!!.jsonPrimitive.content)
        assertNull(resultBlock["is_error"])
    }

    @Test
    fun `an error result carries is_error`() = runTest {
        server.enqueue(reply("""{"type":"text","text":"ok"}"""))
        val history = listOf(
            ChatMessage.User("Price?"),
            ChatMessage.Assistant(null, listOf(ToolCall("toolu_1", "part_price", buildJsonObject { }))),
            ChatMessage.ToolResults(listOf(ToolResult("toolu_1", "part_price", "Missing input field 'part_number'.", isError = true))),
        )

        model().respond(ModelRequest("s", history, tools))

        val messages = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject["messages"]!!.jsonArray
        val resultBlock = messages[2].jsonObject["content"]!!.jsonArray[0].jsonObject
        assertEquals("true", resultBlock["is_error"]!!.jsonPrimitive.content)
        // An assistant turn with no text still has a non-empty content list.
        assertEquals("tool_use", messages[1].jsonObject["content"]!!.jsonArray.single().jsonObject["type"]!!.jsonPrimitive.content)
    }

    @Test
    fun `a rejected key is a readable ModelException`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(401)
                .setBody("""{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""),
        )

        val e = failure { model().respond(ModelRequest("s", listOf(ChatMessage.User("Hi")), emptyList())) }

        assertEquals("The API key was rejected (401). invalid x-api-key", e.message)
    }

    @Test
    fun `a reply without content is a ModelException, not a crash`() = runTest {
        server.enqueue(MockResponse().setBody("""{"type":"message"}"""))

        val e = failure { model().respond(ModelRequest("s", listOf(ChatMessage.User("Hi")), emptyList())) }

        assertEquals("The model service's reply has no content.", e.message)
    }
}
