package dev.aliziwa.expenses

import kotlinx.serialization.Serializable

/** What the money was spent on. Sent to the service by name ("TRAVEL"). */
enum class Category(val label: String) {
    TRAVEL("Travel"),
    MEALS("Meals"),
    EQUIPMENT("Equipment"),
}

/**
 * One expense claim. The same shape goes to `POST /v1/claims` and comes back with [id] and [status]
 * filled in by the service. The reports screen of the main app (not in this folder) uses it too.
 */
@Serializable
data class Claim(
    val id: String = "",
    val amount: Double,
    val category: Category,
    val receiptNote: String,
    val status: String = "Draft",
)
