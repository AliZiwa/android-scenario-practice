package dev.aliziwa.stockroom

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/**
 * Tests for [StockViewModel]. Two things are under the test's control, and nothing else moves:
 *
 *  - The store: a fake written here. [CountingStore] records every query and answers from a small
 *    list. [SlowStore] does the same but `delay`s for as long as the test says, so a query can be
 *    held open and cancelled in virtual time.
 *  - Coroutine time: one `StandardTestDispatcher` is both `Dispatchers.Main` and the ViewModel's
 *    IO dispatcher. Nothing runs until the test advances time, and then everything runs on the
 *    test thread, in order. `delay` and `debounce` wait on virtual time, so no test waits for real.
 *
 * The whole file runs in well under a second.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StockViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule(StandardTestDispatcher())

    private val bolt = StockItem("SKU-0001", "Hex bolt M6 zinc", "A-01", quantity = 12, unitPriceCents = 250)
    private val nut = StockItem("SKU-0002", "Nut M6 zinc", "B-07", quantity = 3, unitPriceCents = 100)
    private val washer = StockItem("SKU-0003", "Washer M6 steel", "A-12", quantity = 3, unitPriceCents = 5)
    /** Matches "bo" but not "bolt", so a query for "bo" and a query for "bolt" give different lists. */
    private val elbow = StockItem("SKU-0004", "Elbow M8 steel", "C-03", quantity = 7, unitPriceCents = 400)
    private val all = listOf(bolt, nut, washer, elbow)

    /** Records what it was asked and answers with [filterAndSort] over the four items. */
    private open inner class CountingStore : StockStore {
        val queries = mutableListOf<Pair<String, Sort>>()
        val texts get() = queries.map { it.first }

        override suspend fun query(text: String, sort: Sort): List<StockItem> {
            queries += text to sort
            return filterAndSort(all, text, sort)
        }
    }

    /** Like [CountingStore], but each query takes as long as [millisFor] says. Records which ones finished. */
    private inner class SlowStore(private val millisFor: Map<String, Long>) : CountingStore() {
        val finished = mutableListOf<String>()

        override suspend fun query(text: String, sort: Sort): List<StockItem> {
            val result = super.query(text, sort)
            delay(millisFor[text] ?: 0L)
            finished += text
            return result
        }
    }

    private fun viewModel(store: StockStore) = StockViewModel(store = store, io = mainDispatcher.dispatcher)

    // Fix 1: the query runs in the ViewModel, and the screen state carries the result.

    @Test
    fun `the first load queries once and puts the list and the footer into the state`() = runTest {
        val store = CountingStore()
        val viewModel = viewModel(store)

        advanceUntilIdle()

        assertEquals(listOf("" to Sort.NAME), store.queries)
        val state = viewModel.state.value
        assertEquals(listOf(elbow, bolt, nut, washer), state.items)
        // 12 * 250 + 3 * 100 + 3 * 5 + 7 * 400 = 6115 cents
        assertEquals("4 items, total value 61.15", state.footer)
        assertEquals(0L, currentTime)
    }

    @Test
    fun `selecting a row changes the selection and nothing else, and does not query`() = runTest {
        val store = CountingStore()
        val viewModel = viewModel(store)
        advanceUntilIdle()

        viewModel.onItemSelected("SKU-0002")
        advanceUntilIdle()
        assertEquals("SKU-0002", viewModel.state.value.selectedId)
        assertEquals(listOf(elbow, bolt, nut, washer), viewModel.state.value.items)

        viewModel.onItemSelected("SKU-0002")
        advanceUntilIdle()
        assertNull(viewModel.state.value.selectedId)

        assertEquals(1, store.queries.size)
    }

    @Test
    fun `changing the sort queries once, right away, with the new order`() = runTest {
        val store = CountingStore()
        val viewModel = viewModel(store)
        advanceUntilIdle()

        viewModel.onSortChanged(Sort.QUANTITY)
        advanceUntilIdle()

        assertEquals(listOf("" to Sort.NAME, "" to Sort.QUANTITY), store.queries)
        assertEquals(listOf(nut, washer, elbow, bolt), viewModel.state.value.items)
        assertEquals(0L, currentTime)

        viewModel.onSortChanged(Sort.QUANTITY)
        advanceUntilIdle()
        assertEquals(2, store.queries.size)
    }

    // Fix 2: debounce, distinctUntilChanged and cancellation.

    @Test
    fun `typing three characters within 300 ms makes one query, for the last text`() = runTest {
        val store = CountingStore()
        val viewModel = viewModel(store)
        advanceUntilIdle()

        viewModel.onQueryChanged("b")
        advanceTimeBy(100)
        viewModel.onQueryChanged("bo")
        advanceTimeBy(100)
        viewModel.onQueryChanged("bol")
        advanceUntilIdle()

        assertEquals(listOf("", "bol"), store.texts)
        assertEquals(listOf(bolt), viewModel.state.value.items)
        assertEquals("1 items, total value 30.00", viewModel.state.value.footer)
        assertEquals(500L, currentTime)
    }

    @Test
    fun `the query waits 300 ms after the last keystroke, and the field does not`() = runTest {
        val store = CountingStore()
        val viewModel = viewModel(store)
        advanceUntilIdle()

        viewModel.onQueryChanged("nut")
        runCurrent()
        assertEquals("nut", viewModel.state.value.query)
        assertEquals(1, store.queries.size)

        advanceTimeBy(300)
        assertEquals(1, store.queries.size)

        advanceUntilIdle()
        assertEquals(listOf("", "nut"), store.texts)
        assertEquals(listOf(nut), viewModel.state.value.items)
        assertEquals(300L, currentTime)
    }

    @Test
    fun `clearing the field queries without waiting`() = runTest {
        val store = CountingStore()
        val viewModel = viewModel(store)
        advanceUntilIdle()
        viewModel.onQueryChanged("nut")
        advanceUntilIdle()
        assertEquals(listOf(nut), viewModel.state.value.items)

        viewModel.onQueryChanged("")
        advanceUntilIdle()

        assertEquals(listOf("", "nut", ""), store.texts)
        assertEquals(4, viewModel.state.value.items.size)
        assertEquals(300L, currentTime)
    }

    @Test
    fun `the same text again after a detour is not queried twice`() = runTest {
        val store = CountingStore()
        val viewModel = viewModel(store)
        advanceUntilIdle()
        viewModel.onQueryChanged("bo")
        advanceUntilIdle()

        viewModel.onQueryChanged("bol")
        advanceTimeBy(100)
        viewModel.onQueryChanged("bo")
        advanceUntilIdle()

        assertEquals(listOf("", "bo"), store.texts)
        assertEquals(listOf(elbow, bolt), viewModel.state.value.items)
    }

    @Test
    fun `a slow query that is cancelled never reaches the state`() = runTest {
        val store = SlowStore(mapOf("bo" to 500L, "bolt" to 10L))
        val viewModel = viewModel(store)
        val states = mutableListOf<UiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }
        advanceUntilIdle()

        viewModel.onQueryChanged("bo")
        advanceTimeBy(301)
        assertEquals(listOf("", "bo"), store.texts)
        assertEquals(listOf(""), store.finished)

        viewModel.onQueryChanged("bolt")
        advanceUntilIdle()

        assertEquals(listOf("", "bolt"), store.finished)
        assertEquals(listOf(bolt), viewModel.state.value.items)
        val boResult = listOf(elbow, bolt)
        assertFalse(states.any { it.items == boResult })
        assertEquals(611L, currentTime)
    }
}
