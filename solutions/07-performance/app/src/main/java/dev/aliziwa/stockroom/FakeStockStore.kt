package dev.aliziwa.stockroom

/**
 * Holds the stock list in memory and stands in for a database. Not part of the exercise.
 *
 * [query] sleeps for 40 ms before it answers. That sleep is the cost of a real query over 3,000
 * rows, and it is not something you fix. It blocks whatever thread calls it, exactly like a real
 * database driver does. The function is `suspend` only so it fits [StockStore]; it does not
 * suspend, so the ViewModel calls it inside `withContext(io)`.
 *
 * Like a real database, it returns new objects on every query, never the ones it holds.
 */
class FakeStockStore(private val items: List<StockItem>) : StockStore {

    override suspend fun query(text: String, sort: Sort): List<StockItem> {
        Thread.sleep(QUERY_COST_MS)
        return filterAndSort(items, text, sort).map {
            StockItem(it.id, it.name, it.bin, it.quantity, it.unitPriceCents)
        }
    }

    companion object {
        const val QUERY_COST_MS = 40L
    }
}
