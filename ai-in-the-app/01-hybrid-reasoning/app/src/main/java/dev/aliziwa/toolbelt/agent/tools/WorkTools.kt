package dev.aliziwa.toolbelt.agent.tools

import dev.aliziwa.toolbelt.agent.Tool
import dev.aliziwa.toolbelt.agent.ToolException
import dev.aliziwa.toolbelt.agent.requireString
import dev.aliziwa.toolbelt.model.ToolParam
import dev.aliziwa.toolbelt.model.ToolSpec
import kotlinx.serialization.json.JsonObject
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** A job note. In a real app this is a Room table; here it is a list. */
data class Job(val id: String, val customer: String, val note: String, val parts: List<String>)

/** The data the tools read. Small on purpose so a demo question has one right answer. */
object SampleData {
    val jobs = listOf(
        Job("J-42", "Clinic on Oak Street", "Boiler lockout. Reset the control board and replaced the ignition electrode.", listOf("IGN-0042")),
        Job("J-43", "Brown residence", "Kitchen tap dripping. Replaced the cartridge and the supply hose.", listOf("TAP-0210", "HSE-0300")),
        Job("J-44", "Rooftop unit, Mall East", "Serviced the rooftop unit. Replaced two filters and the belt.", listOf("FLT-2001", "FLT-2001", "BLT-0017")),
        Job("J-45", "Dentist, 2nd floor", "Door closer sticking. Replaced the closer.", listOf("DCL-0007")),
    )

    val prices: Map<String, Pair<String, BigDecimal>> = mapOf(
        "IGN-0042" to ("Ignition electrode" to BigDecimal("38.00")),
        "TAP-0210" to ("Kitchen tap cartridge" to BigDecimal("24.50")),
        "HSE-0300" to ("Braided supply hose" to BigDecimal("9.75")),
        "FLT-2001" to ("Pleated air filter" to BigDecimal("12.20")),
        "BLT-0017" to ("Drive belt" to BigDecimal("31.00")),
        "DCL-0007" to ("Door closer" to BigDecimal("89.90")),
        "VLV-0310" to ("Shut-off valve" to BigDecimal("17.40")),
    )
}

/** Finds jobs by id or by a word in the customer name or the note. */
class JobsTool(private val jobs: List<Job> = SampleData.jobs) : Tool {
    override val spec = ToolSpec(
        name = "search_jobs",
        description = "Finds job notes. Returns the job id, customer, note and the part numbers used.",
        parameters = listOf(ToolParam("query", "string", "A job id like J-42, or a word from the customer or the note.")),
    )

    override suspend fun run(input: JsonObject): String {
        val query = input.requireString("query").lowercase()
        val found = jobs.filter { job ->
            job.id.lowercase() == query || job.customer.lowercase().contains(query) || job.note.lowercase().contains(query)
        }
        if (found.isEmpty()) return "No job matches '$query'. Known job ids: ${jobs.joinToString { it.id }}."
        return found.joinToString("\n") { job ->
            "${job.id} | ${job.customer} | ${job.note} | parts: ${job.parts.joinToString(", ")}"
        }
    }
}

/** Looks up one part's name and unit price. */
class PartsPriceTool(private val prices: Map<String, Pair<String, BigDecimal>> = SampleData.prices) : Tool {
    override val spec = ToolSpec(
        name = "part_price",
        description = "Gives the name and unit price in USD of one part number, for example TAP-0210.",
        parameters = listOf(ToolParam("part_number", "string", "The part number, three letters, a dash, four digits.")),
    )

    override suspend fun run(input: JsonObject): String {
        val number = input.requireString("part_number").uppercase()
        val (name, price) = prices[number] ?: throw ToolException("Unknown part number '$number'.")
        return "$number: $name, ${price.toPlainString()} USD each"
    }
}

/** Today's date. The clock is injected so a test can fix the day. */
class TodayTool(private val clock: Clock = Clock.systemDefaultZone()) : Tool {
    override val spec = ToolSpec(
        name = "today",
        description = "Gives today's date. Takes no input.",
    )

    override suspend fun run(input: JsonObject): String =
        LocalDate.now(clock).format(DateTimeFormatter.ISO_LOCAL_DATE)
}
