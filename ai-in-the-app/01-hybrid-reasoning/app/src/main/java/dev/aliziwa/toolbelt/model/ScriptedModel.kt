package dev.aliziwa.toolbelt.model

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * A model with no intelligence at all. It follows a fixed script: find the job, price each part,
 * add them up, answer. It exists so the app runs with no API key and no model file, and so the
 * agent loop can be tested without a network. It is honest about what it is: its name says Demo.
 *
 * It reads the conversation the same way a real model would, through [ModelRequest.messages],
 * so the agent cannot tell it apart from a real backend.
 */
class ScriptedModel : LanguageModel {

    override val name: String = "Demo (scripted, not a real model)"

    private var nextId = 0

    override suspend fun respond(request: ModelRequest): ModelReply {
        val last = request.messages.last()
        return when (last) {
            is ChatMessage.User -> firstStep(last.text)
            is ChatMessage.ToolResults -> nextStep(request.messages, last)
            is ChatMessage.Assistant -> ModelReply("The script has no next step.")
        }
    }

    private fun firstStep(question: String): ModelReply {
        JOB_ID.find(question)?.let { return call("I will look up the job first.", "search_jobs", "query" to it.value.uppercase()) }
        PART_NUMBER.find(question)?.let { return call("I will look up the part.", "part_price", "part_number" to it.value.uppercase()) }
        ARITHMETIC.find(question)?.let { return call("I will calculate that.", "calculator", "expression" to it.value.trim()) }
        if (question.contains("today", ignoreCase = true) || question.contains("date", ignoreCase = true)) {
            return call("I will check the date.", "today")
        }
        return ModelReply(
            "I am the demo model and follow a script. Ask about a job (for example J-43), a part number " +
                "(for example TAP-0210), a sum (for example 24.50 * 2 + 9.75), or today's date.",
        )
    }

    private fun nextStep(messages: List<ChatMessage>, last: ChatMessage.ToolResults): ModelReply {
        val failed = last.results.firstOrNull { it.isError }
        if (failed != null) return ModelReply("I could not finish: ${failed.output}")

        return when (last.results.first().name) {
            "search_jobs" -> {
                val output = last.results.first().output
                val parts = PART_NUMBER.findAll(output).map { it.value }.toList()
                if (parts.isEmpty()) return ModelReply(output)
                ModelReply(
                    text = "The job uses ${parts.distinct().size} different parts. I will price each one.",
                    toolCalls = parts.distinct().map { ToolCall(id(), "part_price", input("part_number" to it)) },
                )
            }
            "part_price" -> {
                val quantities = partQuantities(messages)
                // A direct price question: no job was looked up, so the price line is the answer.
                if (quantities.isEmpty()) return ModelReply(last.results.joinToString("\n") { it.output })
                val prices = last.results.associate { result ->
                    val number = PART_NUMBER.find(result.output)?.value ?: result.output
                    number to (PRICE.find(result.output)?.groupValues?.get(1) ?: "0")
                }
                val expression = prices.entries.joinToString(" + ") { (number, price) ->
                    "$price * ${quantities[number] ?: 1}"
                }
                call("I will add up the parts.", "calculator", "expression" to expression)
            }
            "calculator" -> {
                val total = last.results.first().output
                val job = jobLine(messages)
                ModelReply(if (job == null) "The result is $total." else "$job The parts total is $total USD.")
            }
            "today" -> ModelReply("Today is ${last.results.first().output}.")
            else -> ModelReply(last.results.first().output)
        }
    }

    /** How many times each part appears in the job that was found. */
    private fun partQuantities(messages: List<ChatMessage>): Map<String, Int> {
        val jobOutput = messages.filterIsInstance<ChatMessage.ToolResults>()
            .flatMap { it.results }
            .firstOrNull { it.name == "search_jobs" }
            ?.output ?: return emptyMap()
        val partsSection = jobOutput.substringAfter("parts:", "")
        return PART_NUMBER.findAll(partsSection).groupingBy { it.value }.eachCount()
    }

    private fun jobLine(messages: List<ChatMessage>): String? {
        val jobOutput = messages.filterIsInstance<ChatMessage.ToolResults>()
            .flatMap { it.results }
            .firstOrNull { it.name == "search_jobs" }
            ?.output ?: return null
        val id = JOB_ID.find(jobOutput)?.value ?: return null
        val parts = jobOutput.substringAfter("parts:", "").trim()
        return "$id uses $parts."
    }

    private fun call(thought: String, tool: String, vararg fields: Pair<String, String>) =
        ModelReply(text = thought, toolCalls = listOf(ToolCall(id(), tool, input(*fields))))

    private fun input(vararg fields: Pair<String, String>) = buildJsonObject { fields.forEach { (k, v) -> put(k, v) } }

    private fun id() = "demo-${nextId++}"

    private companion object {
        val JOB_ID = Regex("""\b[Jj]-\d+\b""")
        val PART_NUMBER = Regex("""\b[A-Z]{3}-\d{4}\b""")
        val PRICE = Regex("""(\d+(?:\.\d+)?) USD""")
        val ARITHMETIC = Regex("""-?\d+(?:\.\d+)?(?:\s*[-+*/]\s*\(?-?\d+(?:\.\d+)?\)?)+""")
    }
}
