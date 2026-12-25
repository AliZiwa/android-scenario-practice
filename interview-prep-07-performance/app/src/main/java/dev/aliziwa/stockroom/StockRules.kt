package dev.aliziwa.stockroom

import java.util.Locale

/**
 * The rules of the list, as pure functions: a list goes in, a list comes out. Nothing here knows
 * about threads, Compose or the store.
 */

/**
 * Keeps the items whose name or bin contains [text] (case does not matter, spaces around the text
 * are ignored) and orders them by [sort]. An empty [text] keeps every item.
 *
 * [Sort.NAME] is alphabetical and ignores case. [Sort.QUANTITY] puts the lowest stock first, so the
 * items that need a reorder are at the top; equal quantities are ordered by name.
 */
fun filterAndSort(items: List<StockItem>, text: String, sort: Sort): List<StockItem> {
    val needle = text.trim()
    val matching = if (needle.isEmpty()) items else items.filter {
        it.name.contains(needle, ignoreCase = true) || it.bin.contains(needle, ignoreCase = true)
    }
    return when (sort) {
        Sort.NAME -> matching.sortedBy { it.name.lowercase(Locale.ROOT) }
        Sort.QUANTITY -> matching.sortedWith(compareBy<StockItem> { it.quantity }.thenBy { it.name.lowercase(Locale.ROOT) })
    }
}

/** 123456 cents as "1,234.56". Always two decimals, thousands grouped with a comma. */
fun formatMoney(cents: Long): String = String.format(Locale.US, "%,d.%02d", cents / 100, cents % 100)
