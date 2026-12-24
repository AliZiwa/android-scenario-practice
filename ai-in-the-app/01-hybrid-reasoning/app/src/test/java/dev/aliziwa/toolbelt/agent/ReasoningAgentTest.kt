package dev.aliziwa.toolbelt.agent

import dev.aliziwa.toolbelt.agent.tools.CalculatorTool
import dev.aliziwa.toolbelt.agent.tools.JobsTool
import dev.aliziwa.toolbelt.agent.tools.PartsPriceTool
import dev.aliziwa.toolbelt.agent.tools.TodayTool
import dev.aliziwa.toolbelt.model.ChatMessage
import dev.aliziwa.toolbelt.model.LanguageModel
import dev.aliziwa.toolbelt.model.ModelException
import dev.aliziwa.toolbelt.model.ModelReply
import dev.aliziwa.toolbelt.model.ModelRequest
import dev.aliziwa.toolbelt.model.ScriptedModel
import dev.aliziwa.toolbelt.model.ToolCall
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * The loop is tested with two doubles. [ScriptedModel] plays a model that uses the tools well.
 * [QueueModel] returns exactly the replies a test hands it, for the awkward cases.
 */
class ReasoningAgentTest {

    private val clock = Clock.fixed(Instant.parse("2026-12-24T10:00:00Z"), ZoneOffset.UTC)
    private val tools = listOf(JobsTool(), PartsPriceTool(), CalculatorTool(), TodayTool(clock))

    /** Returns the given replies in order, and records every request it saw. */
    private class QueueModel(vararg replies: ModelReply) : LanguageModel {
        override val name = "queue"
        val requests = mutableListOf<ModelRequest>()
        private val queue = replies.toMutableList()
        override suspend fun respond(request: ModelRequest): ModelReply {
            requests += request
            return queue.removeAt(0)
        }
    }

    private fun call(id: String, tool: String, vararg fields: Pair<String, String>) =
        ToolCall(id, tool, buildJsonObject { fields.forEach { (k, v) -> put(k, v) } })

    @Test
    fun `job question - find the job, price each part, add up, answer`() = runTest {
        val agent = ReasoningAgent(ScriptedModel(), tools)

        val events = agent.run("What parts did job J-44 use and what do they cost in total?").toList()

        val calls = events.filterIsInstance<AgentEvent.ToolCalled>().map { it.name }
        assertEquals(listOf("search_jobs", "part_price", "part_price", "calculator"), calls)
        val answer = events.last() as AgentEvent.Answered
        assertTrue(answer.text, answer.text.contains("J-44"))
        assertTrue(answer.text, answer.text.contains("55.4 USD"))
        assertTrue(events.none { it is AgentEvent.Failed })
    }

    @Test
    fun `the model sees each tool result before its next step`() = runTest {
        val model = QueueModel(
            ModelReply("Looking up the price.", listOf(call("c1", "part_price", "part_number" to "TAP-0210"))),
            ModelReply("A tap cartridge costs 24.50 USD."),
        )
        val agent = ReasoningAgent(model, tools)

        val events = agent.run("How much is a TAP-0210?").toList()

        assertEquals(2, model.requests.size)
        val second = model.requests[1].messages
        assertEquals(3, second.size)
        assertTrue(second[1] is ChatMessage.Assistant)
        val results = (second[2] as ChatMessage.ToolResults).results
        assertEquals("c1", results.single().callId)
        assertEquals("TAP-0210: Kitchen tap cartridge, 24.50 USD each", results.single().output)
        assertEquals(AgentEvent.Answered("A tap cartridge costs 24.50 USD."), events.last())
    }

    @Test
    fun `an unknown tool goes back to the model as an error result, not a crash`() = runTest {
        val model = QueueModel(
            ModelReply(null, listOf(call("c1", "delete_everything"))),
            ModelReply("I cannot do that."),
        )

        val events = ReasoningAgent(model, tools).run("Delete everything.").toList()

        val returned = events.filterIsInstance<AgentEvent.ToolReturned>().single()
        assertTrue(returned.isError)
        assertTrue(returned.output, returned.output.startsWith("Unknown tool 'delete_everything'"))
        val result = (model.requests[1].messages.last() as ChatMessage.ToolResults).results.single()
        assertTrue(result.isError)
        assertEquals(AgentEvent.Answered("I cannot do that."), events.last())
    }

    @Test
    fun `bad tool input is an error result the model can read`() = runTest {
        val model = QueueModel(
            ModelReply(null, listOf(call("c1", "part_price", "part" to "TAP-0210"))),
            ModelReply("Let me try again.", listOf(call("c2", "part_price", "part_number" to "NOPE-1"))),
            ModelReply("I could not find it."),
        )

        val events = ReasoningAgent(model, tools).run("Price?").toList()

        val returned = events.filterIsInstance<AgentEvent.ToolReturned>()
        assertEquals(listOf(true, true), returned.map { it.isError })
        assertEquals("Missing input field 'part_number'.", returned[0].output)
        assertEquals("Unknown part number 'NOPE-1'.", returned[1].output)
    }

    @Test
    fun `a model that never answers is stopped at maxSteps`() = runTest {
        val forever = object : LanguageModel {
            override val name = "loop"
            override suspend fun respond(request: ModelRequest) =
                ModelReply("again", listOf(call("x", "today")))
        }

        val events = ReasoningAgent(forever, tools, maxSteps = 3).run("Loop.").toList()

        assertEquals(3, events.count { it is AgentEvent.ToolCalled })
        assertEquals(AgentEvent.Failed("Stopped after 3 steps without an answer."), events.last())
    }

    @Test
    fun `a model failure ends the run with Failed`() = runTest {
        val broken = object : LanguageModel {
            override val name = "broken"
            override suspend fun respond(request: ModelRequest): ModelReply = throw ModelException("The API key was rejected (401).")
        }

        val events = ReasoningAgent(broken, tools).run("Anything.").toList()

        assertEquals(listOf<AgentEvent>(AgentEvent.Failed("The API key was rejected (401).")), events)
    }

    @Test
    fun `tools with no input still run`() = runTest {
        val events = ReasoningAgent(ScriptedModel(), tools).run("What is today's date?").toList()

        assertEquals(AgentEvent.ToolReturned("today", "2026-12-24", isError = false), events.filterIsInstance<AgentEvent.ToolReturned>().single())
        assertEquals(AgentEvent.Answered("Today is 2026-12-24."), events.last())
    }
}
