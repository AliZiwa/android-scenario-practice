package dev.aliziwa.stockroom

/**
 * One row of the stock list. Immutable: every field is a `val`, so Compose treats the class as
 * stable and can skip a row whose item did not change, even when the store handed it a new object
 * with the same contents. Editing a count later means making a new item with `copy`.
 *
 * Prices are in cents: 12.50 is 1250. No floating point for money.
 */
data class StockItem(
    val id: String,
    val name: String,
    val bin: String,
    val quantity: Int,
    val unitPriceCents: Long,
)

/** How the list is ordered. */
enum class Sort { NAME, QUANTITY }

/**
 * What the ViewModel needs from storage: one query, answered as a list. It is a `suspend` function
 * so a test fake can use `delay` to model a slow query. The ViewModel calls it on its IO
 * dispatcher, so an implementation that blocks (like [FakeStockStore]) is safe too.
 */
interface StockStore {
    suspend fun query(text: String, sort: Sort): List<StockItem>
}
