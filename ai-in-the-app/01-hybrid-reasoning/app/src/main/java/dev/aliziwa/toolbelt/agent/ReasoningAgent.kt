package dev.aliziwa.toolbelt.agent

import dev.aliziwa.toolbelt.model.ChatMessage
import dev.aliziwa.toolbelt.model.LanguageModel
import dev.aliziwa.toolbelt.model.ModelException
import dev.aliziwa.toolbelt.model.ModelRequest
import dev.aliziwa.toolbelt.model.ToolCall
import dev.aliziwa.toolbelt.model.ToolResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonObject

/** What the agent reports while it works. The screen shows these as a list of steps. */
sealed interface AgentEvent {
    /** The model explained what it is about to do. */
    data class Thought(val text: String) : AgentEvent
    data class ToolCalled(val name: String, val input: JsonObject) : AgentEvent
    data class ToolReturned(val name: String, val output: String, val isError: Boolean) : AgentEvent
    data class Answered(val text: String) : AgentEvent
    data class Failed(val reason: String) : AgentEvent
}

/**
 * The reasoning loop. One question in, a stream of steps out, ending in [AgentEvent.Answered] or
 * [AgentEvent.Failed]. Each round: send the conversation to the model; if it asks for tools, run
 * them and append the results; if it answers, stop. The loop is the same for every model.
 *
 * The model's output is untrusted input at two points: a tool name it asks for is matched against
 * the tools we have, and a tool's input is checked by the tool itself.
 *
 * @param maxSteps the most model calls for one question. A model that keeps asking for tools stops here.
 */
class ReasoningAgent(
    private val model: LanguageModel,
    private val tools: List<Tool>,
    private val maxSteps: Int = 8,
    private val system: String = DEFAULT_SYSTEM,
) {
    val modelName: String get() = model.name

    fun run(question: String): Flow<AgentEvent> = flow {
        val messages = mutableListOf<ChatMessage>(ChatMessage.User(question))
        val specs = tools.map { it.spec }

        repeat(maxSteps) {
            val reply = try {
                model.respond(ModelRequest(system, messages.toList(), specs))
            } catch (e: ModelException) {
                emit(AgentEvent.Failed(e.message ?: "The model failed."))
                return@flow
            }
            messages += ChatMessage.Assistant(reply.text, reply.toolCalls)

            if (!reply.wantsTools) {
                val answer = reply.text?.trim().orEmpty()
                emit(AgentEvent.Answered(answer.ifEmpty { "The model gave no answer." }))
                return@flow
            }

            reply.text?.trim()?.takeIf { it.isNotEmpty() }?.let { emit(AgentEvent.Thought(it)) }
            val results = mutableListOf<ToolResult>()
            for (call in reply.toolCalls) {
                emit(AgentEvent.ToolCalled(call.name, call.input))
                val result = execute(call)
                emit(AgentEvent.ToolReturned(call.name, result.output, result.isError))
                results += result
            }
            messages += ChatMessage.ToolResults(results)
        }
        emit(AgentEvent.Failed("Stopped after $maxSteps steps without an answer."))
    }

    private suspend fun execute(call: ToolCall): ToolResult {
        val tool = tools.firstOrNull { it.spec.name == call.name }
            ?: return ToolResult(
                callId = call.id,
                name = call.name,
                output = "Unknown tool '${call.name}'. Available tools: ${tools.joinToString { it.spec.name }}.",
                isError = true,
            )
        return try {
            ToolResult(call.id, call.name, tool.run(call.input))
        } catch (e: ToolException) {
            ToolResult(call.id, call.name, e.message ?: "The tool failed.", isError = true)
        }
    }

    companion object {
        const val DEFAULT_SYSTEM =
            "You help a field service technician. Use the tools to look up jobs and part prices and to " +
                "calculate. Never guess a number you can look up. When you have what you need, answer in " +
                "two or three short sentences and show the total if there is one."
    }
}
