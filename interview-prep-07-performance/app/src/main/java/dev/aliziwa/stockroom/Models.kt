package dev.aliziwa.stockroom

/**
 * One row of the stock list. Mutable, so a later screen can edit the count in place.
 *
 * Prices are in cents: 12.50 is 1250. No floating point for money.
 */
class StockItem(
    var id: String,
    var name: String,
    var bin: String,
    var quantity: Int,
    var unitPriceCents: Long,
)

/** How the list is ordered. */
enum class Sort { NAME, QUANTITY }
