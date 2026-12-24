package dev.aliziwa.toolbelt.model

import dev.aliziwa.toolbelt.model.ondevice.OnDeviceModel
import dev.aliziwa.toolbelt.model.ondevice.PromptToolProtocol
import dev.aliziwa.toolbelt.model.ondevice.TextCompleter
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The text protocol that gives a small local model tool calling, tested with strings. */
class OnDeviceModelTest {

    private val tools = listOf(
        ToolSpec("part_price", "Price of a part.", listOf(ToolParam("part_number", "string", "The part number."))),
        ToolSpec("today", "Today's date."),
    )

    // PromptToolProtocol.parse

    @Test
    fun `a tool object becomes a tool call`() {
        val reply = PromptToolProtocol.parse(
            """{"thought": "Need the price.", "tool": "part_price", "input": {"part_number": "TAP-0210"}}""",
            callId = "local-1",
        )

        assertEquals("Need the price.", reply.text)
        val call = reply.toolCalls.single()
        assertEquals("local-1", call.id)
        assertEquals("part_price", call.name)
        assertEquals("TAP-0210", call.input["part_number"]!!.jsonPrimitive.content)
    }

    @Test
    fun `an answer object becomes the answer`() {
        val reply = PromptToolProtocol.parse("""{"thought": "Done.", "answer": "It costs 24.50 USD."}""", "x")

        assertEquals("It costs 24.50 USD.", reply.text)
        assertTrue(reply.toolCalls.isEmpty())
    }

    @Test
    fun `code fences and chatter around the JSON are ignored`() {
        val text = "Sure! Here is my reply:\n```json\n{\"tool\": \"today\", \"input\": {}}\n```\nLet me know."

        val reply = PromptToolProtocol.parse(text, "x")

        assertEquals("today", reply.toolCalls.single().name)
        assertNull(reply.text)
    }

    @Test
    fun `braces inside strings do not confuse the extractor`() {
        val text = """{"thought": "the note says {urgent}", "answer": "Fine } ok"} trailing"""

        assertEquals("Fine } ok", PromptToolProtocol.parse(text, "x").text)
    }

    @Test
    fun `plain text with no JSON is the answer, so the loop ends`() {
        val reply = PromptToolProtocol.parse("The tap cartridge costs 24.50 USD.", "x")

        assertEquals("The tap cartridge costs 24.50 USD.", reply.text)
        assertTrue(reply.toolCalls.isEmpty())
    }

    @Test
    fun `broken JSON is the answer, not a crash`() {
        val reply = PromptToolProtocol.parse("""{"tool": "today", "input": {""", "x")

        assertTrue(reply.toolCalls.isEmpty())
        assertEquals("""{"tool": "today", "input": {""", reply.text)
    }

    @Test
    fun `a tool without input gets an empty input object`() {
        val reply = PromptToolProtocol.parse("""{"tool": "today"}""", "x")

        assertEquals(0, reply.toolCalls.single().input.size)
    }

    // PromptToolProtocol.systemPrompt and transcript

    @Test
    fun `the system prompt lists every tool with its fields`() {
        val prompt = PromptToolProtocol.systemPrompt("Be brief.", tools)

        assertTrue(prompt.startsWith("Be brief."))
        assertTrue(prompt.contains("- part_price: Price of a part. Input fields: part_number (string): The part number."))
        assertTrue(prompt.contains("- today: Today's date."))
        assertTrue(prompt.contains("\"tool\""))
        assertTrue(prompt.contains("\"answer\""))
    }

    @Test
    fun `the transcript shows tool results and ends waiting for the assistant`() {
        val input = buildJsonObject { put("part_number", "TAP-0210") }
        val transcript = PromptToolProtocol.transcript(
            listOf(
                ChatMessage.User("How much is a TAP-0210?"),
                ChatMessage.Assistant("Need the price.", listOf(ToolCall("local-1", "part_price", input))),
                ChatMessage.ToolResults(listOf(ToolResult("local-1", "part_price", "TAP-0210: 24.50 USD each"))),
                ChatMessage.ToolResults(listOf(ToolResult("local-2", "part_price", "Unknown part number 'X'.", isError = true))),
            ),
        )

        val lines = transcript.lines()
        assertEquals("User: How much is a TAP-0210?", lines[0])
        assertEquals("""Assistant: {"thought": "Need the price.", "tool": "part_price", "input": {"part_number":"TAP-0210"}}""", lines[1])
        assertEquals("Tool part_price returned: TAP-0210: 24.50 USD each", lines[2])
        assertEquals("Tool part_price failed: Unknown part number 'X'.", lines[3])
        assertEquals("Assistant:", lines[4])
    }

    // OnDeviceModel

    @Test
    fun `the model sends the system prompt and transcript to the completer and parses the reply`() = runTest {
        val completer = object : TextCompleter {
            override val name = "fake local"
            var systemPrompt = ""
            var prompt = ""
            override suspend fun complete(systemPrompt: String, prompt: String): String {
                this.systemPrompt = systemPrompt
                this.prompt = prompt
                return """{"tool": "today", "input": {}}"""
            }
        }
        val model = OnDeviceModel(completer)

        val reply = model.respond(ModelRequest("Be brief.", listOf(ChatMessage.User("Date?")), tools))

        assertEquals("fake local", model.name)
        assertTrue(completer.systemPrompt.contains("- today: Today's date."))
        assertEquals("User: Date?\nAssistant:", completer.prompt)
        assertEquals("today", reply.toolCalls.single().name)
        assertEquals("local-1", reply.toolCalls.single().id)
    }
}
