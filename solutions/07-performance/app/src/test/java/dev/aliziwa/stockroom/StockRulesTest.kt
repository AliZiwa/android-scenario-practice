package dev.aliziwa.stockroom

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure functions, small hand-written lists, expected values typed by hand. No coroutines, no Android. */
class StockRulesTest {

    private val bolt = StockItem("SKU-0001", "Hex bolt M6 zinc", "A-01", quantity = 12, unitPriceCents = 250)
    private val nut = StockItem("SKU-0002", "Nut M6 zinc", "B-07", quantity = 3, unitPriceCents = 100)
    private val washer = StockItem("SKU-0003", "washer M6 steel", "A-12", quantity = 3, unitPriceCents = 5)
    private val anchor = StockItem("SKU-0004", "Anchor M8 nylon", "C-03", quantity = 40, unitPriceCents = 1999)
    private val all = listOf(bolt, nut, washer, anchor)

    private fun names(items: List<StockItem>) = items.map { it.name }

    // Fix 3: filterAndSort.

    @Test
    fun `an empty or blank text keeps every item`() {
        assertEquals(4, filterAndSort(all, "", Sort.NAME).size)
        assertEquals(4, filterAndSort(all, "   ", Sort.NAME).size)
    }

    @Test
    fun `the match ignores case and looks at name and bin`() {
        assertEquals(listOf("Hex bolt M6 zinc"), names(filterAndSort(all, "BOLT", Sort.NAME)))
        assertEquals(listOf("Hex bolt M6 zinc", "washer M6 steel"), names(filterAndSort(all, "a-", Sort.NAME)))
        assertEquals(emptyList<String>(), names(filterAndSort(all, "zzz", Sort.NAME)))
    }

    @Test
    fun `sort by name is alphabetical and ignores case`() {
        val expected = listOf("Anchor M8 nylon", "Hex bolt M6 zinc", "Nut M6 zinc", "washer M6 steel")
        assertEquals(expected, names(filterAndSort(all, "", Sort.NAME)))
    }

    @Test
    fun `sort by quantity puts the lowest stock first and breaks ties by name`() {
        val expected = listOf("Nut M6 zinc", "washer M6 steel", "Hex bolt M6 zinc", "Anchor M8 nylon")
        assertEquals(expected, names(filterAndSort(all, "", Sort.QUANTITY)))
    }

    // Fix 3: the footer.

    @Test
    fun `the total value is quantity times unit price summed in cents`() {
        // 12 * 250 + 3 * 100 + 3 * 5 + 40 * 1999 = 3000 + 300 + 15 + 79960
        assertEquals(83_275L, totalValueCents(all))
        assertEquals(0L, totalValueCents(emptyList()))
    }

    @Test
    fun `the footer groups thousands and always shows two decimals`() {
        assertEquals("4 items, total value 832.75", footerText(all))
        assertEquals("1 items, total value 799.60", footerText(listOf(anchor)))
        assertEquals("0 items, total value 0.00", footerText(emptyList()))
        assertEquals("1,234,567.05", formatMoney(123_456_705L))
    }
}
